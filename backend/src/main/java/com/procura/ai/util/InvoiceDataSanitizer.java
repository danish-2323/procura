package com.procura.ai.util;

import java.util.regex.Pattern;

public final class InvoiceDataSanitizer {

    private static final Pattern BANK_ACCOUNT_PATTERN = Pattern.compile(
        "(?i)(?:a/c|account(?:\\s+no|\\s+number)?|iban)[\\s:]*([0-9A-Z](?:[0-9A-Z-]{6,26}[0-9A-Z]))",
        Pattern.CASE_INSENSITIVE
    );

    private static final Pattern ROUTING_IFSC_PATTERN = Pattern.compile(
        "(?i)(?:ifsc(?:\\s+code)?|routing|swift)[\\s:]*([A-Z0-9]{8,11})",
        Pattern.CASE_INSENSITIVE
    );

    private static final Pattern CREDIT_CARD_PATTERN = Pattern.compile(
        "\\b(?:4[0-9]{12}(?:[0-9]{3})?|5[1-5][0-9]{14}|3[47][0-9]{13}|6(?:011|5[0-9]{2})[0-9]{12})\\b"
    );

    private static final Pattern EMAIL_PATTERN = Pattern.compile(
        "(?i)\\b[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}\\b"
    );

    private InvoiceDataSanitizer() {}

    public static String sanitizePii(String rawText) {
        if (rawText == null || rawText.isBlank()) {
            return "";
        }
        String sanitized = BANK_ACCOUNT_PATTERN.matcher(rawText).replaceAll("A/C: [REDACTED_ACCOUNT]");
        sanitized = ROUTING_IFSC_PATTERN.matcher(sanitized).replaceAll("ROUTING/IFSC: [REDACTED_ROUTING]");
        sanitized = CREDIT_CARD_PATTERN.matcher(sanitized).replaceAll("[REDACTED_CARD]");
        sanitized = EMAIL_PATTERN.matcher(sanitized).replaceAll("[REDACTED_EMAIL]");
        return sanitized;
    }

    public static String escapeXml(String input) {
        if (input == null) {
            return "";
        }
        return input.replace("&", "&amp;")
                    .replace("<", "&lt;")
                    .replace(">", "&gt;")
                    .replace("\"", "&quot;")
                    .replace("'", "&apos;");
    }
}
