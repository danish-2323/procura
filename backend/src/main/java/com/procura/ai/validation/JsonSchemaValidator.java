package com.procura.ai.validation;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.procura.ai.exception.TerminalExtractionException;
import org.springframework.stereotype.Component;

import java.util.Iterator;
import java.util.List;
import java.util.Set;

@Component
public class JsonSchemaValidator {

    private final ObjectMapper objectMapper;

    private static final List<String> ROOT_REQUIRED = List.of(
        "invoiceNumber", "invoiceDate", "dueDate", "supplierName", "supplierGstin",
        "supplierAddress", "poReference", "currency", "paymentTerms", "billingAddress",
        "shippingAddress", "extractedBankAccount", "notes", "subtotal", "totalTax",
        "grandTotal", "lineItems"
    );

    private static final Set<String> ROOT_SCALAR_FIELDS = Set.of(
        "invoiceNumber", "invoiceDate", "dueDate", "supplierName", "supplierGstin",
        "supplierAddress", "poReference", "currency", "paymentTerms", "billingAddress",
        "shippingAddress", "extractedBankAccount", "notes", "subtotal", "totalTax",
        "grandTotal"
    );

    private static final List<String> LINE_ITEM_REQUIRED = List.of(
        "description", "itemCode", "hsnSac", "quantity", "unitOfMeasure",
        "unitPrice", "discount", "taxableAmount", "taxRate", "cgstAmount",
        "sgstAmount", "igstAmount", "lineTotal"
    );

    public JsonSchemaValidator(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public void validate(String jsonString) {
        if (jsonString == null || jsonString.isBlank()) {
            throw new TerminalExtractionException("JSON string is empty or null");
        }

        JsonNode root;
        try {
            root = objectMapper.readTree(jsonString);
        } catch (Exception ex) {
            throw new TerminalExtractionException("Malformed JSON payload: " + ex.getMessage(), ex);
        }

        if (root == null || !root.isObject()) {
            throw new TerminalExtractionException("Root JSON payload must be an object");
        }

        // 1. Verify required root fields exist
        for (String req : ROOT_REQUIRED) {
            if (!root.has(req)) {
                throw new TerminalExtractionException("Missing required root property in schema: " + req);
            }
        }

        // 2. Disallow unexpected root properties
        Iterator<String> fieldNames = root.fieldNames();
        while (fieldNames.hasNext()) {
            String field = fieldNames.next();
            if (!ROOT_REQUIRED.contains(field)) {
                throw new TerminalExtractionException("Unexpected root property violating schema: " + field);
            }
        }

        // 3. Enforce strict scalar types (string or null only)
        for (String scalarField : ROOT_SCALAR_FIELDS) {
            validateNullableStringNode(root.get(scalarField), scalarField);
        }

        // 4. Verify lineItems is a non-null array of strict line-item objects
        JsonNode lineItems = root.get("lineItems");
        if (lineItems == null || lineItems.isNull() || !lineItems.isArray()) {
            throw new TerminalExtractionException("lineItems property must be a non-null array");
        }

        for (int i = 0; i < lineItems.size(); i++) {
            JsonNode item = lineItems.get(i);
            if (item == null || !item.isObject()) {
                throw new TerminalExtractionException("Line item at index " + i + " must be an object");
            }
            for (String req : LINE_ITEM_REQUIRED) {
                if (!item.has(req)) {
                    throw new TerminalExtractionException("Missing required line item property: " + req + " at index " + i);
                }
                validateNullableStringNode(item.get(req), "lineItems[" + i + "]." + req);
            }
            Iterator<String> itemFields = item.fieldNames();
            while (itemFields.hasNext()) {
                String itemField = itemFields.next();
                if (!LINE_ITEM_REQUIRED.contains(itemField)) {
                    throw new TerminalExtractionException("Unexpected property in line item " + i + ": " + itemField);
                }
            }
        }
    }

    private void validateNullableStringNode(JsonNode node, String fieldPath) {
        if (node == null || (!node.isNull() && !node.isTextual())) {
            String actualType = node != null ? node.getNodeType().name() : "MISSING";
            throw new TerminalExtractionException(
                "Invalid JSON type for '" + fieldPath + "': expected STRING or NULL, got " + actualType
            );
        }
    }
}
