package com.org1129.dummycredit.requests.api;

import com.org1129.dummycredit.audit.AuditEvent;
import com.org1129.dummycredit.requests.application.CreditRequestService;
import com.org1129.dummycredit.requests.application.RiskDecision;
import com.org1129.dummycredit.requests.domain.CreditRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.net.URI;
import java.security.Principal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/requests")
public class CreditRequestController {
    private final CreditRequestService service;

    public CreditRequestController(CreditRequestService service) {
        this.service = service;
    }

    @PostMapping
    public ResponseEntity<CreditRequestResponse> create(@Valid @RequestBody CreateCreditRequest body, Principal principal) {
        var request = service.create(principal.getName(), body.amountUsd());
        return ResponseEntity.created(URI.create("/api/v1/requests/" + request.id())).body(CreditRequestResponse.from(request));
    }

    @GetMapping
    public List<CreditRequestResponse> list(Principal principal) {
        return service.listVisible(principal.getName()).stream().map(CreditRequestResponse::from).toList();
    }

    @GetMapping("/{id}")
    public CreditRequestResponse get(@PathVariable UUID id, Principal principal) {
        return CreditRequestResponse.from(service.getVisible(principal.getName(), id));
    }

    @PostMapping("/{id}/documents")
    public CreditRequestResponse submitDocuments(@PathVariable UUID id, Principal principal) {
        return CreditRequestResponse.from(service.submitDocuments(principal.getName(), id));
    }

    @PostMapping("/{id}/documents/validation")
    public CreditRequestResponse validateDocuments(@PathVariable UUID id, @Valid @RequestBody DocumentValidation body, Principal principal) {
        return CreditRequestResponse.from(service.validateDocuments(principal.getName(), id, body.accepted()));
    }

    @PostMapping("/{id}/risk-assessment")
    public CreditRequestResponse assessRisk(@PathVariable UUID id, @Valid @RequestBody RiskAssessment body, Principal principal) {
        return CreditRequestResponse.from(service.assessRisk(principal.getName(), id, body.decision(), body.suspicious()));
    }

    @PostMapping("/{id}/approval")
    public CreditRequestResponse approve(@PathVariable UUID id, Principal principal) {
        return CreditRequestResponse.from(service.approve(principal.getName(), id));
    }

    @PostMapping("/{id}/disbursement")
    public CreditRequestResponse disburse(@PathVariable UUID id, Principal principal) {
        return CreditRequestResponse.from(service.disburse(principal.getName(), id));
    }

    @GetMapping("/{id}/audit")
    public List<AuditEvent> audit(@PathVariable UUID id, Principal principal) {
        return service.auditTrail(principal.getName(), id);
    }

    public record CreateCreditRequest(@NotNull @DecimalMin("0.01") @Digits(integer = 12, fraction = 2) BigDecimal amountUsd) { }
    public record DocumentValidation(boolean accepted) { }
    public record RiskAssessment(@NotNull RiskDecision decision, boolean suspicious) { }
    public record CreditRequestResponse(UUID id, String creator, String teamId, String assignedRiskAnalyst,
                                        BigDecimal amountUsd, String currency, String status, boolean suspicious,
                                        Instant createdAt, Instant updatedAt) {
        static CreditRequestResponse from(CreditRequest request) {
            return new CreditRequestResponse(request.id(), request.creator(), request.teamId(), request.assignedRiskAnalyst(),
                    request.amountUsd(), "USD", request.status().conditionValue(), request.suspicious(), request.createdAt(), request.updatedAt());
        }
    }
}
