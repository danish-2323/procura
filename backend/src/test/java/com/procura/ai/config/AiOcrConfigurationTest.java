package com.procura.ai.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.procura.ai.extraction.GroqInvoiceExtractionProvider;
import com.procura.ai.extraction.InvoiceExtractionProvider;
import com.procura.ai.extraction.ManualReviewInvoiceExtractionProvider;
import com.procura.ai.ocr.DevMockDocumentOcrProvider;
import com.procura.ai.ocr.DocumentOcrProvider;
import com.procura.ai.validation.JsonSchemaValidator;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.stereotype.Component;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

class AiOcrConfigurationTest {

    @Configuration
    static class SupportBeans {
        @Bean
        public ObjectMapper objectMapper() {
            return new ObjectMapper();
        }

        @Bean
        public JsonSchemaValidator jsonSchemaValidator(ObjectMapper mapper) {
            return new JsonSchemaValidator(mapper);
        }
    }

    @Component
    static class PipelineConsumer {
        final Optional<DocumentOcrProvider> ocrProvider;
        final InvoiceExtractionProvider extractionProvider;

        @Autowired
        PipelineConsumer(Optional<DocumentOcrProvider> ocrProvider, InvoiceExtractionProvider extractionProvider) {
            this.ocrProvider = ocrProvider;
            this.extractionProvider = extractionProvider;
        }
    }

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
        .withConfiguration(AutoConfigurations.of(
            AiExtractionConfiguration.class,
            AiOcrConfiguration.class,
            SupportBeans.class
        ))
        .withUserConfiguration(DevMockDocumentOcrProvider.class, PipelineConsumer.class);

    @Test
    @DisplayName("Production manual-review mode starts cleanly without OCR provider or Groq credentials")
    void shouldStartManualModeInProdWithoutOcrOrGroqKey() {
        contextRunner
            .withPropertyValues(
                "spring.profiles.active=prod",
                "app.ai.ocr-provider=none",
                "app.ai.extraction-provider=manual"
            )
            .run(context -> {
                assertThat(context).hasNotFailed();
                assertThat(context).doesNotHaveBean(DocumentOcrProvider.class);
                assertThat(context).hasSingleBean(ManualReviewInvoiceExtractionProvider.class);
                PipelineConsumer consumer = context.getBean(PipelineConsumer.class);
                assertThat(consumer.ocrProvider).isEmpty();
                assertThat(consumer.extractionProvider.getProviderName()).isEqualTo("MANUAL_REVIEW");
            });
    }

    @Test
    @DisplayName("Production rejects mock OCR configuration")
    void shouldRejectMockOcrInProd() {
        contextRunner
            .withPropertyValues(
                "spring.profiles.active=prod",
                "app.ai.ocr-provider=mock",
                "app.ai.extraction-provider=manual"
            )
            .run(context -> {
                assertThat(context).hasFailed();
                assertThat(context.getStartupFailure())
                    .hasRootCauseInstanceOf(IllegalStateException.class);
                assertThat(context.getStartupFailure().getCause())
                    .hasMessageContaining("Mock OCR provider cannot be activated in production");
            });
    }

    @Test
    @DisplayName("Groq mode fails fast at startup when no active OCR provider is configured")
    void shouldFailFastWhenGroqActiveWithoutOcrProvider() {
        contextRunner
            .withPropertyValues(
                "spring.profiles.active=prod",
                "app.ai.ocr-provider=none",
                "app.ai.extraction-provider=groq",
                "app.ai.groq.api-key=gsk_test123"
            )
            .run(context -> {
                assertThat(context).hasFailed();
                assertThat(context.getStartupFailure())
                    .hasMessageContaining("requires an available DocumentOcrProvider");
            });
    }

    @Test
    @DisplayName("Production Groq mode rejects localhost base URL")
    void shouldRejectLocalhostGroqUrlInProd() {
        DocumentOcrProvider dummyRealOcr = new DocumentOcrProvider() {
            @Override public String getProviderName() { return "REAL_OCR"; }
            @Override public boolean isAvailable() { return true; }
            @Override public com.procura.ai.ocr.OcrResult processDocument(byte[] b, String c) { return null; }
        };

        new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(
                AiExtractionConfiguration.class,
                AiOcrConfiguration.class,
                SupportBeans.class
            ))
            .withBean(DocumentOcrProvider.class, () -> dummyRealOcr)
            .withPropertyValues(
                "spring.profiles.active=prod",
                "app.ai.ocr-provider=tesseract",
                "app.ai.extraction-provider=groq",
                "app.ai.groq.api-key=gsk_test123",
                "app.ai.groq.base-url=http://localhost:8089/openai/v1"
            )
            .run(context -> {
                assertThat(context).hasFailed();
                assertThat(context.getStartupFailure())
                    .hasRootCauseInstanceOf(SecurityException.class);
            });
    }

    @Test
    @DisplayName("Dev profile with Groq and mock OCR starts cleanly")
    void shouldStartDevProfileWithGroqAndMockOcr() {
        contextRunner
            .withPropertyValues(
                "spring.profiles.active=dev",
                "app.ai.ocr-provider=mock",
                "app.ai.extraction-provider=groq",
                "app.ai.groq.api-key=gsk_test123",
                "app.ai.groq.base-url=http://localhost:8089/openai/v1"
            )
            .run(context -> {
                assertThat(context).hasNotFailed();
                assertThat(context).hasSingleBean(DevMockDocumentOcrProvider.class);
                assertThat(context).hasSingleBean(GroqInvoiceExtractionProvider.class);
            });
    }
}
