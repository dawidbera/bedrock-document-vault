package com.vault.backend;

import com.vault.backend.config.AwsProperties;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;

/**
 * Entrypoint for the Bedrock Document Vault Spring Boot REST API.
 */
@SpringBootApplication
@EnableConfigurationProperties(AwsProperties.class)
public class DocumentVaultApplication {

    public static void main(String[] args) {
        SpringApplication.run(DocumentVaultApplication.class, args);
    }
}
