package com.org1129.dummycredit.authorization;

import com.org1129.dummycredit.requests.domain.CreditRequest;
import dev.openfga.sdk.api.client.OpenFgaClient;
import dev.openfga.sdk.api.client.model.ClientCheckRequest;
import dev.openfga.sdk.api.client.model.ClientReadRequest;
import dev.openfga.sdk.api.client.model.ClientRelationshipCondition;
import dev.openfga.sdk.api.client.model.ClientTupleKey;
import dev.openfga.sdk.api.client.model.ClientTupleKeyWithoutCondition;
import dev.openfga.sdk.api.client.model.ClientWriteRequest;
import dev.openfga.sdk.errors.FgaInvalidParameterException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutionException;

@Service
public class OpenFgaAuthorizationService {
    private static final Logger log = LoggerFactory.getLogger(OpenFgaAuthorizationService.class);
    private final OpenFgaClient client;

    public OpenFgaAuthorizationService(OpenFgaClient client) {
        this.client = client;
    }

    public void createRequestRelationships(CreditRequest request, String manager, String auditor, String fraudAnalyst) {
        var object = requestObject(request.id().toString());
        var tuples = List.of(
                tuple(userObject(request.creator()), "creator", object),
                tuple("team:" + request.teamId(), "team", object),
                conditionedTuple(userObject(manager), "manager", object, "amount_over_50000_usd"),
                conditionedTuple(userObject(auditor), "auditor", object, "request_is_disbursed"),
                conditionedTuple(userObject(fraudAnalyst), "fraud_analyst", object, "request_is_suspicious"));
        write(new ClientWriteRequest().writes(tuples), "write", "request_relationships");
    }

    public void assignRiskAnalyst(String analyst, String previousAnalyst, String requestId) {
        var writes = List.of(tuple(userObject(analyst), "assigned_risk_analyst", requestObject(requestId)));
        var request = new ClientWriteRequest().writes(writes);
        if (previousAnalyst != null && !previousAnalyst.equals(analyst)) {
            request.deletes(List.of(new ClientTupleKeyWithoutCondition()
                    .user(userObject(previousAnalyst))
                    .relation("assigned_risk_analyst")
                    ._object(requestObject(requestId))));
        }
        write(request, "write", "assigned_risk_analyst");
    }

    public void deleteRequestRelationships(CreditRequest request, String manager, String auditor, String fraudAnalyst) {
        var object = requestObject(request.id().toString());
        var deletes = List.of(
                tupleWithoutCondition(userObject(request.creator()), "creator", object),
                tupleWithoutCondition("team:" + request.teamId(), "team", object),
                tupleWithoutCondition(userObject(manager), "manager", object),
                tupleWithoutCondition(userObject(auditor), "auditor", object),
                tupleWithoutCondition(userObject(fraudAnalyst), "fraud_analyst", object));
        write(new ClientWriteRequest().deletes(deletes), "delete", "request_relationships");
    }

    public void ensureTeamRelationships(String teamId, List<String> advisors, String supervisor) {
        var object = "team:" + teamId;
        for (String advisor : advisors) {
            ensureTuple(tuple(userObject(advisor), "member", object));
        }
        ensureTuple(tuple(userObject(supervisor), "supervisor", object));
    }

    public boolean canView(String username, CreditRequest request) {
        return check(username, "can_view", request);
    }

    public boolean canEvaluate(String username, CreditRequest request) {
        return check(username, "can_evaluate", request);
    }

    public boolean canApprove(String username, CreditRequest request) {
        return check(username, "can_approve", request);
    }

    public boolean isCreator(String username, CreditRequest request) {
        return check(username, "creator", request);
    }

    private boolean check(String username, String relation, CreditRequest request) {
        long startedAt = System.nanoTime();
        var body = new ClientCheckRequest()
                .user(userObject(username))
                .relation(relation)
                ._object(requestObject(request.id().toString()))
                .context(Map.of(
                        "amount_cents", request.amountCents(),
                        "status", request.status().conditionValue(),
                        "is_suspicious", request.suspicious()));
        try {
            boolean allowed = Boolean.TRUE.equals(client.check(body).get().getAllowed());
            log.info("OpenFGA API operation=check relation={} outcome={} durationMs={}",
                    relation, allowed ? "allowed" : "denied", elapsedMs(startedAt));
            return allowed;
        } catch (FgaInvalidParameterException | InterruptedException | ExecutionException e) {
            if (e instanceof InterruptedException) {
                Thread.currentThread().interrupt();
            }
            log.warn("OpenFGA API operation=check relation={} outcome=error durationMs={} errorType={}",
                    relation, elapsedMs(startedAt), e.getClass().getSimpleName());
            throw new AuthorizationServiceUnavailableException("Could not check request access", e);
        }
    }

    private void ensureTuple(ClientTupleKey tuple) {
        try {
            var read = new ClientReadRequest().user(tuple.getUser()).relation(tuple.getRelation())._object(tuple.getObject());
            var tuples = client.read(read).get().getTuples();
            if (tuples == null || tuples.isEmpty()) {
                write(new ClientWriteRequest().writes(List.of(tuple)), "write", tuple.getRelation());
            }
        } catch (FgaInvalidParameterException | InterruptedException | ExecutionException e) {
            if (e instanceof InterruptedException) {
                Thread.currentThread().interrupt();
            }
            throw new AuthorizationServiceUnavailableException("Could not initialize team relationships", e);
        }
    }

    private void write(ClientWriteRequest request, String operation, String relation) {
        long startedAt = System.nanoTime();
        try {
            client.write(request).get();
            log.info("OpenFGA API operation={} relation={} outcome=success durationMs={}",
                    operation, relation, elapsedMs(startedAt));
        } catch (FgaInvalidParameterException | InterruptedException | ExecutionException e) {
            if (e instanceof InterruptedException) {
                Thread.currentThread().interrupt();
            }
            log.warn("OpenFGA API operation={} relation={} outcome=error durationMs={} errorType={}",
                    operation, relation, elapsedMs(startedAt), e.getClass().getSimpleName());
            throw new AuthorizationServiceUnavailableException("Could not write OpenFGA relationships", e);
        }
    }

    private ClientTupleKey tuple(String user, String relation, String object) {
        return new ClientTupleKey().user(user).relation(relation)._object(object);
    }

    private ClientTupleKey conditionedTuple(String user, String relation, String object, String condition) {
        return tuple(user, relation, object).condition(new ClientRelationshipCondition().name(condition).context(Map.of()));
    }

    private ClientTupleKeyWithoutCondition tupleWithoutCondition(String user, String relation, String object) {
        return new ClientTupleKeyWithoutCondition().user(user).relation(relation)._object(object);
    }

    private long elapsedMs(long startedAt) {
        return (System.nanoTime() - startedAt) / 1_000_000;
    }

    private String userObject(String username) {
        return "user:" + username;
    }

    private String requestObject(String requestId) {
        return "credit_request:" + requestId;
    }
}
