package com.org1129.dummycredit.authorization;

import com.org1129.dummycredit.authentication.DevUsersProperties;
import dev.openfga.sdk.api.client.OpenFgaClient;
import dev.openfga.sdk.api.client.model.ClientWriteRequest;
import dev.openfga.sdk.api.client.model.ClientTupleKey;
import dev.openfga.sdk.api.configuration.ClientConfiguration;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
public class OpenFgaInitialization implements ApplicationRunner {
    private static final Logger log = LoggerFactory.getLogger(OpenFgaInitialization.class);
    private static final ObjectMapper MAPPER = new ObjectMapper();
    private final String apiUrl;
    private final String storeId;
    private final String modelId;
    private final String storeName;
    private final String teamId;
    private final OpenFgaClient client;
    private final DevUsersProperties users;

    public OpenFgaInitialization(@Value("${openfga.api-url}") String apiUrl,
                            @Value("${openfga.store-id:}") String storeId,
                            @Value("${openfga.authorization-model-id:}") String modelId,
                            @Value("${openfga.store-name}") String storeName,
                            @Value("${openfga.team-id}") String teamId,
                            OpenFgaClient client, DevUsersProperties users) {
        this.apiUrl = apiUrl; this.storeId = storeId; this.modelId = modelId;
        this.storeName = storeName; this.teamId = teamId; this.client = client; this.users = users;
    }

    @Override
    public void run(ApplicationArguments args) throws Exception {
        var activeStoreId = storeId;
        if (!activeStoreId.isBlank()) {
            try {
                client.setConfiguration(new ClientConfiguration().apiUrl(apiUrl).storeId(activeStoreId));
                client.getStore().get();
            } catch (Exception staleStore) {
                log.warn("Configured OpenFGA store is not available; resolving store by configured name");
                activeStoreId = "";
            }
        }
        if (activeStoreId.isBlank()) {
            var found = client.listStores().get().getStores().stream().filter(s -> storeName.equals(s.getName())).findFirst();
            activeStoreId = found.map(s -> s.getId()).orElseGet(() -> {
                try { return client.createStore(new dev.openfga.sdk.api.model.CreateStoreRequest().name(storeName)).get().getId(); }
                catch (Exception e) { throw new IllegalStateException("Could not create OpenFGA store", e); }
            });
        }
        client.setConfiguration(new ClientConfiguration().apiUrl(apiUrl).storeId(activeStoreId));
        var json = MAPPER.readTree(new ClassPathResource("openfga/authorization-model.json").getInputStream());
        var desiredModel = MAPPER.treeToValue(json, dev.openfga.sdk.api.model.WriteAuthorizationModelRequest.class);
        var models = client.readAuthorizationModels().get().getAuthorizationModels();
        var requestedModelId = storeId.equals(activeStoreId) ? modelId : "";
        boolean configuredModelFound = requestedModelId.isBlank() || (models != null && models.stream().anyMatch(m -> requestedModelId.equals(m.getId())));
        if (!configuredModelFound) throw new IllegalStateException("Configured OPENFGA_AUTHORIZATION_MODEL_ID was not found in the selected store");
        String activeModelId = requestedModelId;
        var latest = models == null || models.isEmpty() ? null : models.get(0);
        boolean modelMatches = false;
        if (latest != null) {
            var expected = MAPPER.createObjectNode();
            expected.put("schemaVersion", desiredModel.getSchemaVersion());
            expected.set("typeDefinitions", MAPPER.valueToTree(desiredModel.getTypeDefinitions()));
            expected.set("conditions", MAPPER.valueToTree(desiredModel.getConditions()));
            var current = MAPPER.createObjectNode();
            current.put("schemaVersion", latest.getSchemaVersion());
            current.set("typeDefinitions", MAPPER.valueToTree(latest.getTypeDefinitions()));
            current.set("conditions", MAPPER.valueToTree(latest.getConditions()));
            modelMatches = expected.equals(current);
        }
        if (!modelMatches) {
            activeModelId = client.writeAuthorizationModel(desiredModel).get().getAuthorizationModelId();
        } else {
            activeModelId = latest.getId();
        }
        client.setConfiguration(new ClientConfiguration().apiUrl(apiUrl).storeId(activeStoreId).authorizationModelId(activeModelId));
        var model = client.readAuthorizationModel().get().getAuthorizationModel();
        if (model == null || model.getId() == null || !model.getId().equals(activeModelId)) {
            throw new IllegalStateException("OpenFGA authorization model is unavailable after initialization");
        }
        var advisors = List.of("advisor1", "advisor2", "advisor3").stream().map(k -> users.account(k).username()).toList();
        var team = "team:" + teamId;
        var tuples = new java.util.ArrayList<ClientTupleKey>();
        advisors.forEach(u -> tuples.add(new ClientTupleKey().user("user:" + u).relation("member")._object(team)));
        tuples.add(new ClientTupleKey().user("user:" + users.account("supervisor").username()).relation("supervisor")._object(team));
        var existing = client.read(new dev.openfga.sdk.api.client.model.ClientReadRequest()._object(team)).get().getTuples();
        var existingKeys = existing == null ? java.util.Set.<String>of() : existing.stream()
                .map(t -> t.getKey().getUser() + "|" + t.getKey().getRelation()).collect(java.util.stream.Collectors.toSet());
        var missing = tuples.stream().filter(t -> !existingKeys.contains(t.getUser() + "|" + t.getRelation())).toList();
        if (!missing.isEmpty()) client.write(new ClientWriteRequest().writes(missing)).get();
        log.info("OpenFGA initialization completed storeId={} modelId={} teamId={} advisors={}", activeStoreId, activeModelId, teamId, advisors.size());
    }
}
