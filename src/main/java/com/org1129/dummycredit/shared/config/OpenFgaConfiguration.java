package com.org1129.dummycredit.shared.config;

import dev.openfga.sdk.api.client.OpenFgaClient;
import dev.openfga.sdk.api.configuration.ClientConfiguration;
import dev.openfga.sdk.errors.FgaInvalidParameterException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenFgaConfiguration {
    @Bean
    OpenFgaClient openFgaClient(
            @Value("${openfga.api-url}") String apiUrl,
            @Value("${openfga.store-id:}") String storeId,
            @Value("${openfga.authorization-model-id:}") String authorizationModelId) throws FgaInvalidParameterException {
        ClientConfiguration clientConfiguration = new ClientConfiguration().apiUrl(apiUrl);
        if (!storeId.isBlank()) {
            clientConfiguration.storeId(storeId);
        }
        if (!authorizationModelId.isBlank()) {
            clientConfiguration.authorizationModelId(authorizationModelId);
        }
        return new OpenFgaClient(clientConfiguration);
    }
}
