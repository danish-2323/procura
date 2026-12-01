package com.procura.ai;

import com.procura.ai.extraction.DevMockInvoiceExtractionProvider;
import com.procura.ai.extraction.InvoiceExtractionProvider;
import com.procura.ai.ocr.DevMockDocumentOcrProvider;
import com.procura.ai.ocr.DocumentOcrProvider;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;
import org.springframework.stereotype.Component;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit verification test proving DevMock OCR and AI providers are strictly profile-gated
 * with @Profile("!prod") and cannot be loaded in production or combined profiles.
 */
class ProviderProfileIsolationTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
        .withConfiguration(org.springframework.boot.autoconfigure.AutoConfigurations.of(
            com.procura.ai.config.AiExtractionConfiguration.class
        ))
        .withUserConfiguration(DevMockDocumentOcrProvider.class);

    @Test
    @DisplayName("P7-6: Dev profile permits DevMock OCR and AI providers")
    void testDevProfileLoadsDevMockProviders() {
        contextRunner
            .withPropertyValues("spring.profiles.active=dev")
            .run(context -> {
                assertThat(context).hasSingleBean(DevMockDocumentOcrProvider.class);
                assertThat(context).hasSingleBean(DevMockInvoiceExtractionProvider.class);
                assertThat(context.getBean(DocumentOcrProvider.class).getProviderName()).isEqualTo("DEV_MOCK_OCR");
                assertThat(context.getBean(InvoiceExtractionProvider.class).getProviderName()).isEqualTo("DEV_MOCK_AI");
            });
    }

    @Test
    @DisplayName("P7-7: Test profile permits DevMock OCR and AI providers")
    void testTestProfileLoadsDevMockProviders() {
        contextRunner
            .withPropertyValues("spring.profiles.active=test")
            .run(context -> {
                assertThat(context).hasSingleBean(DevMockDocumentOcrProvider.class);
                assertThat(context).hasSingleBean(DevMockInvoiceExtractionProvider.class);
            });
    }

    @Test
    @DisplayName("P7-8: Production profile must not load DevMock OCR and AI providers")
    void testProductionProfileExcludesDevMockProviders() {
        contextRunner
            .withPropertyValues("spring.profiles.active=prod")
            .run(context -> {
                assertThat(context).doesNotHaveBean(DevMockDocumentOcrProvider.class);
                assertThat(context).doesNotHaveBean(DevMockInvoiceExtractionProvider.class);
                assertThat(context).doesNotHaveBean(DocumentOcrProvider.class);
                assertThat(context).doesNotHaveBean(InvoiceExtractionProvider.class);
            });
    }

    @Test
    @DisplayName("P7-9: Combined prod+dev profile strictly excludes DevMock OCR and AI providers")
    void testCombinedProdDevProfileExcludesDevMockProviders() {
        contextRunner
            .withPropertyValues("spring.profiles.active=prod,dev")
            .run(context -> {
                assertThat(context).doesNotHaveBean(DevMockDocumentOcrProvider.class);
                assertThat(context).doesNotHaveBean(DevMockInvoiceExtractionProvider.class);
            });
    }

    @Test
    @DisplayName("P7-10: Combined prod+test profile strictly excludes DevMock OCR and AI providers")
    void testCombinedProdTestProfileExcludesDevMockProviders() {
        contextRunner
            .withPropertyValues("spring.profiles.active=prod,test")
            .run(context -> {
                assertThat(context).doesNotHaveBean(DevMockDocumentOcrProvider.class);
                assertThat(context).doesNotHaveBean(DevMockInvoiceExtractionProvider.class);
            });
    }

    @Component
    static class ProductionPipelineConsumer {
        private final DocumentOcrProvider ocrProvider;
        private final InvoiceExtractionProvider extractionProvider;

        @Autowired
        public ProductionPipelineConsumer(DocumentOcrProvider ocrProvider, InvoiceExtractionProvider extractionProvider) {
            this.ocrProvider = ocrProvider;
            this.extractionProvider = extractionProvider;
        }
    }

    @Test
    @DisplayName("P7-11: Production application context fails clearly when real OCR/AI providers are missing")
    void testProductionContextFailsFastWithoutRealProviders() {
        new ApplicationContextRunner()
            .withPropertyValues("spring.profiles.active=prod")
            .withUserConfiguration(
                DevMockDocumentOcrProvider.class,
                DevMockInvoiceExtractionProvider.class,
                ProductionPipelineConsumer.class
            )
            .run(context -> {
                assertThat(context).hasFailed();
                assertThat(context.getStartupFailure())
                    .hasMessageContaining("No qualifying bean of type 'com.procura.ai.ocr.DocumentOcrProvider' available");
            });
    }
}
