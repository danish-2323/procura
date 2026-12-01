package com.procura.ai.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.procura.ai.extraction.DevMockInvoiceExtractionProvider;
import com.procura.ai.extraction.GroqInvoiceExtractionProvider;
import com.procura.ai.extraction.InvoiceExtractionProvider;
import com.procura.ai.extraction.ManualReviewInvoiceExtractionProvider;
import com.procura.ai.validation.JsonSchemaValidator;
import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.core.env.Environment;

import java.util.Arrays;

@Slf4j
@Configuration
public class AiExtractionConfiguration {

    private final Environment environment;

    public AiExtractionConfiguration(Environment environment) {
        this.environment = environment;
    }

    @Bean
    @ConditionalOnProperty(name = "app.ai.extraction-provider", havingValue = "mock", matchIfMissing = true)
    @Profile("!prod")
    public InvoiceExtractionProvider devMockInvoiceExtractionProvider() {
        log.info("Registered DevMockInvoiceExtractionProvider (Non-Production)");
        return new DevMockInvoiceExtractionProvider();
    }

    @Bean
    @ConditionalOnProperty(name = "app.ai.extraction-provider", havingValue = "manual")
    public InvoiceExtractionProvider manualReviewInvoiceExtractionProvider() {
        log.info("Registered ManualReviewInvoiceExtractionProvider (Zero-Cost Human-in-the-Loop)");
        return new ManualReviewInvoiceExtractionProvider();
    }

    @Bean
    @ConditionalOnProperty(name = "app.ai.extraction-provider", havingValue = "groq")
    public InvoiceExtractionProvider groqInvoiceExtractionProvider(
        @Value("${app.ai.groq.api-key:}") String apiKey,
        @Value("${app.ai.groq.base-url:https://api.groq.com/openai/v1}") String baseUrl,
        @Value("${app.ai.groq.model:openai/gpt-oss-20b}") String model,
        @Value("${app.ai.groq.timeout-seconds:15}") int timeoutSeconds,
        ObjectMapper objectMapper,
        JsonSchemaValidator schemaValidator
    ) {
        if (apiKey == null || apiKey.trim().isBlank()) {
            throw new IllegalStateException(
                "CRITICAL CONFIGURATION ERROR: 'app.ai.extraction-provider=groq' is active, " +
                "but 'app.ai.groq.api-key' (or GROQ_API_KEY) is missing or blank. " +
                "Startup aborted to prevent silent extraction failures."
            );
        }
        boolean isProd = Arrays.asList(environment.getActiveProfiles()).contains("prod");
        boolean allowLocalhostInDevOrTest = !isProd && Arrays.stream(environment.getActiveProfiles())
            .anyMatch(profile -> "dev".equalsIgnoreCase(profile) || "test".equalsIgnoreCase(profile));

        log.info("Registered GroqInvoiceExtractionProvider with model: {}", model);
        return new GroqInvoiceExtractionProvider(
            baseUrl,
            apiKey,
            model,
            timeoutSeconds,
            objectMapper,
            schemaValidator,
            allowLocalhostInDevOrTest
        );
    }

    @PostConstruct
    public void validateConfiguration() {
        boolean isProd = Arrays.asList(environment.getActiveProfiles()).contains("prod");
        String provider = environment.getProperty("app.ai.extraction-provider");

        if (isProd && "mock".equalsIgnoreCase(provider)) {
            throw new IllegalStateException(
                "FATAL PRODUCTION ERROR: Mock invoice extraction cannot be activated in production. " +
                "Configure 'app.ai.extraction-provider=manual' or 'app.ai.extraction-provider=groq'."
            );
        }
    }
}
