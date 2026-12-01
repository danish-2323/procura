package com.procura.ai.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.procura.ai.extraction.DevMockInvoiceExtractionProvider;
import com.procura.ai.extraction.GroqInvoiceExtractionProvider;
import com.procura.ai.extraction.InvoiceExtractionProvider;
import com.procura.ai.extraction.ManualReviewInvoiceExtractionProvider;
import com.procura.ai.validation.JsonSchemaValidator;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import static org.assertj.core.api.Assertions.assertThat;

class AiExtractionConfigurationTest {

    @Configuration
    static class TestBeansConfig {
        @Bean
        public ObjectMapper objectMapper() {
            return new ObjectMapper();
        }
        @Bean
        public JsonSchemaValidator jsonSchemaValidator(ObjectMapper mapper) {
            return new JsonSchemaValidator(mapper);
        }
    }

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
        .withConfiguration(AutoConfigurations.of(AiExtractionConfiguration.class, TestBeansConfig.class));

    @Test
    @DisplayName("Default configuration loads DevMockInvoiceExtractionProvider")
    void shouldLoadMockByDefaultInNonProd() {
        contextRunner.run(context -> {
            assertThat(context).hasSingleBean(InvoiceExtractionProvider.class);
            assertThat(context).hasSingleBean(DevMockInvoiceExtractionProvider.class);
        });
    }

    @Test
    @DisplayName("Manual extraction configuration loads ManualReviewInvoiceExtractionProvider")
    void shouldLoadManualProvider() {
        contextRunner
            .withPropertyValues("app.ai.extraction-provider=manual")
            .run(context -> {
                assertThat(context).hasSingleBean(InvoiceExtractionProvider.class);
                assertThat(context).hasSingleBean(ManualReviewInvoiceExtractionProvider.class);
            });
    }

    @Test
    @DisplayName("Groq configuration loads GroqInvoiceExtractionProvider when API key is present")
    void shouldLoadGroqProviderWhenKeyPresent() {
        contextRunner
            .withPropertyValues(
                "app.ai.extraction-provider=groq",
                "app.ai.groq.api-key=gsk_test1234567890"
            )
            .run(context -> {
                assertThat(context).hasSingleBean(InvoiceExtractionProvider.class);
                assertThat(context).hasSingleBean(GroqInvoiceExtractionProvider.class);
            });
    }

    @Test
    @DisplayName("Groq configuration fails fast when API key is missing")
    void shouldFailFastWhenGroqKeyMissing() {
        contextRunner
            .withPropertyValues("app.ai.extraction-provider=groq")
            .run(context -> {
                assertThat(context).hasFailed();
                assertThat(context.getStartupFailure())
                    .hasRootCauseInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("CRITICAL CONFIGURATION ERROR");
            });
    }

    @Test
    @DisplayName("Production profile with manual extraction loads cleanly without API key")
    void shouldAllowManualInProd() {
        contextRunner
            .withPropertyValues("spring.profiles.active=prod", "app.ai.extraction-provider=manual")
            .run(context -> {
                assertThat(context).hasSingleBean(InvoiceExtractionProvider.class);
                assertThat(context).hasSingleBean(ManualReviewInvoiceExtractionProvider.class);
            });
    }

    @Test
    @DisplayName("Production profile rejects mock provider activation")
    void shouldRejectMockInProd() {
        contextRunner
            .withPropertyValues("spring.profiles.active=prod", "app.ai.extraction-provider=mock")
            .run(context -> {
                assertThat(context).hasFailed();
                assertThat(context.getStartupFailure())
                    .hasRootCauseInstanceOf(IllegalStateException.class);
                assertThat(context.getStartupFailure().getCause())
                    .hasMessageContaining("FATAL PRODUCTION ERROR: Mock invoice extraction cannot be activated in production");
            });
    }
}
