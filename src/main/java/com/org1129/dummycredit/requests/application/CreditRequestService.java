package com.org1129.dummycredit.requests.application;

import com.org1129.dummycredit.audit.AuditEvent;
import com.org1129.dummycredit.audit.AuditEventRepository;
import com.org1129.dummycredit.authentication.DevUsersProperties;
import com.org1129.dummycredit.authorization.OpenFgaAuthorizationService;
import com.org1129.dummycredit.requests.domain.CreditRequest;
import com.org1129.dummycredit.requests.domain.CreditRequestRepository;
import com.org1129.dummycredit.requests.domain.CreditRequestStatus;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service
public class CreditRequestService {
    private static final long MANAGER_APPROVAL_THRESHOLD_CENTS = 5_000_000L;

    private final CreditRequestRepository requests;
    private final AuditEventRepository audit;
    private final OpenFgaAuthorizationService authorization;
    private final DevUsersProperties users;
    private final String teamId;

    public CreditRequestService(
            CreditRequestRepository requests,
            AuditEventRepository audit,
            OpenFgaAuthorizationService authorization,
            DevUsersProperties users,
            @Value("${openfga.team-id}") String teamId) {
        this.requests = requests;
        this.audit = audit;
        this.authorization = authorization;
        this.users = users;
        this.teamId = teamId;
    }

    @Transactional
    public CreditRequest create(String actor, BigDecimal amountUsd) {
        long cents;
        try {
            cents = amountUsd.movePointRight(2).longValueExact();
        } catch (ArithmeticException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "amountUsd supports at most two decimal places", e);
        }
        var now = Instant.now();
        var request = new CreditRequest(
                UUID.randomUUID(), actor, teamId, null, cents, CreditRequestStatus.CREATED, false, now, now);
        requests.insert(request);
        deferUntilCommit(() -> authorization.createRequestRelationships(
                request,
                users.account("creditManager").username(),
                users.account("auditor").username(),
                users.account("fraudAnalyst").username()));
        record(actor, request, "REQUEST_CREATED", null, request.status(), "amountCents=" + cents);
        return request;
    }

    @Transactional(readOnly = true)
    public List<CreditRequest> listVisible(String actor) {
        return requests.findAll().stream().filter(request -> authorization.canView(actor, request)).toList();
    }

    @Transactional(readOnly = true)
    public CreditRequest getVisible(String actor, UUID id) {
        var request = find(id);
        requireAllowed(authorization.canView(actor, request), "No tienes permiso para consultar esta solicitud");
        return request;
    }

    @Transactional
    public CreditRequest submitDocuments(String actor, UUID id) {
        var request = lock(id);
        requireAllowed(authorization.isCreator(actor, request), "Solo el asesor creador puede enviar los documentos de esta solicitud");
        requireStatus(request, CreditRequestStatus.CREATED);
        return transition(actor, request, CreditRequestStatus.DOCUMENT_VALIDATION, "DOCUMENTS_SUBMITTED", "");
    }

    @Transactional
    public CreditRequest assignRiskAnalyst(String actor, UUID id, String analystUsername) {
        if (!users.hasRole(analystUsername, "RISK_ANALYST")) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Username is not configured as a risk analyst");
        }
        var request = lock(id);
        requireStatus(request, CreditRequestStatus.DOCUMENT_VALIDATION);
        var updated = copy(request, analystUsername, request.status(), request.suspicious());
        requests.update(updated);
        if (!analystUsername.equals(request.assignedRiskAnalyst())) {
            deferUntilCommit(() -> authorization.assignRiskAnalyst(analystUsername, request.assignedRiskAnalyst(), id.toString()));
        }
        record(actor, updated, "RISK_ANALYST_ASSIGNED", request.status(), updated.status(), "analyst=" + analystUsername);
        return updated;
    }

    @Transactional
    public CreditRequest validateDocuments(String actor, UUID id, boolean accepted) {
        var request = lock(id);
        requireStatus(request, CreditRequestStatus.DOCUMENT_VALIDATION);
        if (accepted && request.assignedRiskAnalyst() == null) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Assign a risk analyst before validating documents");
        }
        var next = accepted ? CreditRequestStatus.RISK_ANALYSIS : CreditRequestStatus.REJECTED;
        return transition(actor, request, next, accepted ? "DOCUMENTS_VALIDATED" : "DOCUMENTS_REJECTED", "accepted=" + accepted);
    }

    @Transactional
    public CreditRequest assessRisk(String actor, UUID id, RiskDecision decision, boolean suspicious) {
        var request = lock(id);
        requireStatus(request, CreditRequestStatus.RISK_ANALYSIS);
        requireAllowed(authorization.canEvaluate(actor, request), "No tienes permiso para evaluar el riesgo de esta solicitud");
        CreditRequestStatus next;
        if (decision == RiskDecision.REJECT) {
            next = CreditRequestStatus.REJECTED;
        } else if (request.amountCents() > MANAGER_APPROVAL_THRESHOLD_CENTS) {
            next = CreditRequestStatus.APPROVAL;
        } else {
            // Requests at or below USD 50,000 are approved after a positive risk assessment.
            next = CreditRequestStatus.APPROVED;
        }
        var updated = copy(request, request.assignedRiskAnalyst(), next, request.suspicious() || suspicious);
        requests.update(updated);
        record(actor, updated, "RISK_ASSESSED", request.status(), next,
                "decision=" + decision + ";suspicious=" + updated.suspicious());
        return updated;
    }

    @Transactional
    public CreditRequest approve(String actor, UUID id) {
        var request = lock(id);
        requireStatus(request, CreditRequestStatus.APPROVAL);
        if (request.amountCents() <= MANAGER_APPROVAL_THRESHOLD_CENTS) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Manager approval is only used above USD 50,000");
        }
        requireAllowed(authorization.canApprove(actor, request), "No tienes permiso para aprobar esta solicitud; se requiere el gerente asignado para montos mayores a USD 50.000");
        return transition(actor, request, CreditRequestStatus.APPROVED, "MANAGER_APPROVED", "");
    }

    @Transactional
    public CreditRequest disburse(String actor, UUID id) {
        var request = lock(id);
        requireStatus(request, CreditRequestStatus.APPROVED);
        return transition(actor, request, CreditRequestStatus.DISBURSED, "DISBURSED", "");
    }

    @Transactional(readOnly = true)
    public List<AuditEvent> auditTrail(String actor, UUID id) {
        var request = find(id);
        requireAllowed(authorization.canView(actor, request), "No tienes permiso para consultar la trazabilidad de esta solicitud");
        return audit.findByRequestId(id);
    }

    private CreditRequest find(UUID id) {
        return requests.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Credit request not found"));
    }

    private CreditRequest lock(UUID id) {
        return requests.findByIdForUpdate(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Credit request not found"));
    }

    private CreditRequest transition(String actor, CreditRequest request, CreditRequestStatus next, String action, String details) {
        var updated = copy(request, request.assignedRiskAnalyst(), next, request.suspicious());
        requests.update(updated);
        record(actor, updated, action, request.status(), next, details);
        return updated;
    }

    private CreditRequest copy(CreditRequest request, String analyst, CreditRequestStatus status, boolean suspicious) {
        return new CreditRequest(request.id(), request.creator(), request.teamId(), analyst,
                request.amountCents(), status, suspicious, request.createdAt(), Instant.now());
    }

    private void record(String actor, CreditRequest request, String action, CreditRequestStatus previous,
                        CreditRequestStatus next, String details) {
        audit.append(new AuditEvent(UUID.randomUUID(), request.id(), actor, action,
                previous == null ? null : previous.name(), next == null ? null : next.name(), details, Instant.now()));
    }

    private void requireStatus(CreditRequest request, CreditRequestStatus expected) {
        if (request.status() != expected) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Request must be in " + expected.conditionValue() + " status; current status is " + request.status().conditionValue());
        }
    }

    private void requireAllowed(boolean allowed, String message) {
        if (!allowed) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, message);
        }
    }

    private void deferUntilCommit(Runnable action) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            action.run();
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() { action.run(); }
        });
    }
}
