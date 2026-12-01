package com.procura.ai.validation;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.procura.ai.exception.TerminalExtractionException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JsonSchemaValidatorTest {

    private JsonSchemaValidator validator;
    private final ObjectMapper objectMapper = new ObjectMapper();

    @BeforeEach
    void setUp() {
        validator = new JsonSchemaValidator(objectMapper);
    }

    private String baseJson(String lineItemsValue, String extraRootEntry, String grandTotalValue) {
        String extra = extraRootEntry != null ? ", " + extraRootEntry : "";
        return """
            {
              "invoiceNumber": "INV-2026-001",
              "invoiceDate": "2026-03-31",
              "dueDate": null,
              "supplierName": "Acme Tools",
              "supplierGstin": null,
              "supplierAddress": null,
              "poReference": null,
              "currency": "INR",
              "paymentTerms": null,
              "billingAddress": null,
              "shippingAddress": null,
              "extractedBankAccount": null,
              "notes": null,
              "subtotal": "100.00",
              "totalTax": "18.00",
              "grandTotal": %s,
              "lineItems": %s
              %s
            }
            """.formatted(grandTotalValue, lineItemsValue, extra);
    }

    @Test
    @DisplayName("Should accept valid JSON conforming to strict schema")
    void shouldAcceptValidSchema() {
        String validItems = """
            [
              {
                "description": "Item 1",
                "itemCode": null,
                "hsnSac": null,
                "quantity": "1",
                "unitOfMeasure": null,
                "unitPrice": "100.00",
                "discount": null,
                "taxableAmount": "100.00",
                "taxRate": "18.00",
                "cgstAmount": "9.00",
                "sgstAmount": "9.00",
                "igstAmount": "0.00",
                "lineTotal": "118.00"
              }
            ]
            """;

        assertThatCode(() -> validator.validate(baseJson(validItems, null, "\"118.00\""))).doesNotThrowAnyException();
    }

    @Test
    @DisplayName("Should reject JSON missing required root property")
    void shouldRejectMissingRootProperty() {
        String missingFieldJson = """
            {
              "invoiceNumber": "INV-2026-001"
            }
            """;

        assertThatThrownBy(() -> validator.validate(missingFieldJson))
            .isInstanceOf(TerminalExtractionException.class)
            .hasMessageContaining("Missing required root property in schema");
    }

    @Test
    @DisplayName("Should reject JSON with unexpected property")
    void shouldRejectUnexpectedProperty() {
        String unexpectedJson = baseJson("[]", "\"unauthorizedInjectedField\": \"malicious\"", "null");

        assertThatThrownBy(() -> validator.validate(unexpectedJson))
            .isInstanceOf(TerminalExtractionException.class)
            .hasMessageContaining("Unexpected root property violating schema");
    }

    @Test
    @DisplayName("Should reject null lineItems since schema requires array")
    void shouldRejectNullLineItems() {
        String nullItemsJson = baseJson("null", null, "\"118.00\"");

        assertThatThrownBy(() -> validator.validate(nullItemsJson))
            .isInstanceOf(TerminalExtractionException.class)
            .hasMessageContaining("lineItems property must be a non-null array");
    }

    @Test
    @DisplayName("Should reject non-string types (number, boolean, object, array) for scalar root fields")
    void shouldRejectInvalidScalarRootTypes() {
        assertThatThrownBy(() -> validator.validate(baseJson("[]", null, "118.00")))
            .isInstanceOf(TerminalExtractionException.class)
            .hasMessageContaining("Invalid JSON type for 'grandTotal'");

        assertThatThrownBy(() -> validator.validate(baseJson("[]", null, "true")))
            .isInstanceOf(TerminalExtractionException.class)
            .hasMessageContaining("Invalid JSON type for 'grandTotal'");

        assertThatThrownBy(() -> validator.validate(baseJson("[]", null, "{\"amount\": \"118\"}")))
            .isInstanceOf(TerminalExtractionException.class)
            .hasMessageContaining("Invalid JSON type for 'grandTotal'");

        assertThatThrownBy(() -> validator.validate(baseJson("[]", null, "[\"118\"]")))
            .isInstanceOf(TerminalExtractionException.class)
            .hasMessageContaining("Invalid JSON type for 'grandTotal'");
    }

    @Test
    @DisplayName("Should reject non-string types inside line items")
    void shouldRejectInvalidLineItemFieldTypes() {
        String numericQtyItems = """
            [
              {
                "description": "Item 1",
                "itemCode": null,
                "hsnSac": null,
                "quantity": 1,
                "unitOfMeasure": null,
                "unitPrice": "100.00",
                "discount": null,
                "taxableAmount": "100.00",
                "taxRate": "18.00",
                "cgstAmount": "9.00",
                "sgstAmount": "9.00",
                "igstAmount": "0.00",
                "lineTotal": "118.00"
              }
            ]
            """;

        assertThatThrownBy(() -> validator.validate(baseJson(numericQtyItems, null, "\"118.00\"")))
            .isInstanceOf(TerminalExtractionException.class)
            .hasMessageContaining("lineItems[0].quantity");
    }
}
