package com.procura.ai.config;

import com.procura.ai.ocr.DocumentOcrProvider;
import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;

import java.util.Arrays;

/**
 * Validates OCR provider configuration independently from AI extraction provider selection.
 * Ensures production never activates mock OCR, allows manual-review mode to start without OCR,
 * and requires an active OCR provider whenever Groq AI extraction is selected.
 */
@Slf4j
@Configuration
public class AiOcrConfiguration implements SmartInitializingSingleton {

    private final Environment environment;
    private final ObjectProvider<DocumentOcrProvider> ocrProvider;

    public AiOcrConfiguration(Environment environment, ObjectProvider<DocumentOcrProvider> ocrProvider) {
        this.environment = environment;
        this.ocrProvider = ocrProvider;
    }

    @PostConstruct
    public void validateOcrPropertySafety() {
        boolean isProd = Arrays.asList(environment.getActiveProfiles()).contains("prod");
        String configuredOcr = environment.getProperty("app.ai.ocr-provider", "");

        if (isProd && "mock".equalsIgnoreCase(configuredOcr.trim())) {
            throw new IllegalStateException(
                "FATAL PRODUCTION ERROR: Mock OCR provider cannot be activated in production. " +
                "Configure a real DocumentOcrProvider or set 'app.ai.ocr-provider=none' with manual review."
            );
        }
    }

    @Override
    public void afterSingletonsInstantiated() {
        String extractionProvider = environment.getProperty("app.ai.extraction-provider", "");
        if ("groq".equalsIgnoreCase(extractionProvider.trim())) {
            DocumentOcrProvider activeOcr = ocrProvider.getIfAvailable();
            if (activeOcr == null || !activeOcr.isAvailable()) {
                throw new IllegalStateException(
                    "CRITICAL CONFIGURATION ERROR: 'app.ai.extraction-provider=groq' requires an available " +
                    "DocumentOcrProvider to supply invoice text, but no active OCR provider is configured."
                );
            }
            log.info("Validated OCR provider '{}' for Groq extraction pipeline.", activeOcr.getProviderName());
        } else {
            DocumentOcrProvider activeOcr = ocrProvider.getIfAvailable();
            if (activeOcr == null) {
                log.info("No DocumentOcrProvider active; manual-review mode will route uploaded documents directly for human inspection.");
            }
        }
    }
}
