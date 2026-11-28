# Procura 2.0: Domain State Machines

## 1. Requisition State Machine
```
[DRAFT] --(submit)--> [SUBMITTED] --(generate chain)--> [PENDING_APPROVAL]
  |                         |                                |
  |                         |                                +--(all approved)--> [APPROVED]
  |                         |                                |
  |                         |                                +--(any reject)----> [REJECTED]
  |                         |                                |
  +-------------------------+--------------------------------+--(cancel)---------> [CANCELLED]

* Note: Rejected requisition can be cloned into a new DRAFT.
* Note: Edit permitted ONLY in DRAFT state (BR-02).
```

## 2. Approval Chain Step State Machine
```
[PENDING] --(approve)------------> [APPROVED]
  |
  +---------(reject, with comment)-> [REJECTED]
  |
  +---------(delegate)-----------> [DELEGATED]
  |
  +---------(escalate after 48h)-> [ESCALATED]
  |
  +---------(skip rule)----------> [SKIPPED]
```

## 3. RFQ & Quotation State Machines
```
RFQ:
[DRAFT] --(publish)--> [PUBLISHED] --(auto at deadline)--> [CLOSED] --(award)--> [AWARDED]
  |                         |                                 |
  +-------------------------+---------------------------------+--(cancel)-----> [CANCELLED]

Quotation:
[SUBMITTED] --(shortlist)--> [SHORTLISTED] --(award)--> [SELECTED]
  |                                |
  +--------------------------------+--(reject)--------> [REJECTED]
```

## 4. Purchase Order State Machine
```
[DRAFT] --(confirm)--> [CONFIRMED] --(partial receipt)--> [PARTIALLY_RECEIVED]
  |                        |                                     |
  |                        |                                     +--(full receipt)--> [FULLY_RECEIVED]
  |                        |                                                             |
  |                        +-------------------------------------------------------------+--(close)--> [CLOSED]
  |
  +--(cancel)--------> [CANCELLED]
```

## 5. Invoice & 3-Way Match State Machine
```
[UPLOADED] --(optional extract)--> [EXTRACTED] --(run match)--> [MATCHING]
                                                                   |
                 +-------------------------------------------------+
                 |                                                 |
                 v                                                 v
            [MATCHED]                                        [DISCREPANCY]
                 |                                                 |
                 |                                                 +--(finance override)
                 |                                                 |
                 +---------------------> [APPROVED] <--------------+
                                             |
                                             v
                                  [READY_FOR_PAYMENT]
                                             |
                       +---------------------+---------------------+
                       |                                           |
                       v                                           v
                [PARTIALLY_PAID]                                 [PAID]
                       |                                           ^
                       +-------(settle final balance)--------------+
```

## 6. Accounts Payable & Payment State Machine
```
Payment Instruction:
[DRAFT] --(submit)--> [PENDING_APPROVAL] --(approve)--> [APPROVED] --(schedule)--> [SCHEDULED]
  |                          |                              |                             |
  |                          +--(reject)--> [REJECTED]      +--(execute)------------------+
  |                          |                              |
  +--(cancel)----------------+--(cancel)--------------------+--> [PROCESSING]
                                                                    |
                                        +---------------------------+---------------------------+
                                        |                                                       |
                                        v                                                       v
                                     [PAID]                                                  [FAILED]
                                        |                                                       |
                             (generates remittance)                                    (authorized retry)
                                                                                                |
                                                                                                v
                                                                                           [APPROVED]
```

## 7. Payment Batch State Machine
```
[DRAFT] --(submit)--> [PENDING_APPROVAL] --(approve)--> [APPROVED] --(execute)--> [PROCESSING]
  |                          |                              |                           |
  +--(cancel)----------------+--(reject)--> [REJECTED]      +                           v
                                                                                +-------+-------+
                                                                                |               |
                                                                                v               v
                                                                           [COMPLETED]  [PARTIALLY_FAILED]
```

## 8. AI Invoice Document Extraction Pipeline (Phase 7)
```
[UPLOADED] (Validate magic byte signatures & 10MB limit)
    |
    v
 [QUEUED] (Persist job & document in DB outbox)
    |
    v
[OCR_PROCESSING] (Extract text blocks via DocumentOcrProvider)
    |
    v
[AI_EXTRACTION] (Extract structured metadata, prompt injection isolation)
    |
    v
[VALIDATING_EXTRACTED_DATA] (Deterministic BigDecimal balance/tax reconciliation)
    |
    +-----(discrepancy / confidence < 0.85)------+
    |                                            |
    v                                            v
[REVIEW_REQUIRED] <------------------------------+
    |
    +--(Reviewer corrections & confirmation)
    |
    v
[SUBMITTED]
    |
    +---> Handed off to Phase 5 authoritative InvoiceService.submitInvoice (BR-14 duplicate check, BR-28 3-way matching)
```
