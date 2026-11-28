package com.procura.ai.dto;

import java.util.List;

public record ReviewExtractionRequest(
    String correctedJson,
    String reviewAction, // DRAFT_SAVED, CONFIRMED, REJECTED, REPROCESS_REQUESTED, SUBMITTED
    String reviewerNotes
) {}
