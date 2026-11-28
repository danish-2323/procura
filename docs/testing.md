# Procura 2.0 Testing & Quality Assurance Guide

## 1. Test Overview

Procura 2.0 enforces comprehensive verification across backend Spring Boot Modulith architecture, frontend React/TypeScript, Flyway database migrations, security rules, and financial invariants.

---

## 2. Test Execution Commands

### 2.1 Backend Tests
Execute complete test suite across all 32 test classes:
```bash
cd backend
mvn clean test
```

Execute specific phase tests:
```bash
# Phase 7 AI Document Extraction & OCR
mvn test -Dtest=Phase7AiInvoiceExtractionTest

# Phase 6 / 6.1 / 6.2 Accounts Payable & Payment Security
mvn test -Dtest=PaymentProcessingTest,Phase6AcceptanceAuditTest,Phase6ProductionHardeningTest,Phase6FinalSecurityAndReliabilityTest

# Database Migrations (V1 to V9)
mvn test -Dtest=MigrationVerificationTest

# Spring Modulith Architecture Boundaries
mvn test -Dtest=ModulithArchitectureTest
```

### 2.2 Frontend Quality Checks
```bash
cd frontend

# TypeScript Verification (Zero Errors)
pnpm exec tsc --noEmit

# Unit & Component Tests (Vitest)
pnpm run test -- --run

# Production Build (Vite)
pnpm run build
```

---

## 3. Core Test Categories & Verification Scope

| Category | Key Test Classes | Verification Details |
|---|---|---|
| **Identity & Security** | `AuthLockoutTest`, `RefreshTokenTest`, `AuditSecurityTest`, `DepartmentScopeTest` | BCrypt hashing, JWT expiration, 5 failed attempts lockout (BR-20), department isolation (BR-19), append-only audit trail (BR-17). |
| **Requisitions & Budgets** | `RequisitionApprovalTest`, `RequisitionLifecycleTest`, `BudgetLedgerTest`, `ApprovalChainTest` | Creator cannot approve (BR-01), sequential steps (BR-04), RESERVE/COMMIT/RELEASE budget state transitions (BR-22–24), ledger idempotency (BR-26). |
| **Sourcing & SCM** | `RfqServiceTest`, `QuotationSubmissionTest`, `SupplierScopeTest`, `SupplierDocumentExpiryTest` | Only verified suppliers invited (BR-09), deadline enforced (BR-10), supplier data isolation (BR-11), expired document restriction (BR-31). |
| **Purchase Orders & Receipts**| `PurchaseOrderServiceTest`, `PurchaseOrderValidationTest`, `GoodsReceiptTest`, `InventoryMovementTest` | Tolerance checks (BR-12), over-receiving prevention (BR-13), quarantine & inventory segregation (BR-29). |
| **Invoices & 3-Way Match** | `InvoiceDuplicateTest`, `ThreeWayMatchingTest`, `InvoiceApprovalTest`, `Phase5AcceptanceAuditTest` | Duplicate 30-day prevention (BR-14), cumulative 3-way line matching (BR-28), discrepancy override control (BR-15), budget SPEND posting (BR-25). |
| **AP & Payments** | `PaymentProcessingTest`, `Phase6AcceptanceAuditTest`, `Phase6ProductionHardeningTest`, `Phase6FinalSecurityAndReliabilityTest` | Overpayment rejection (BR-33), self-approval blocked (BR-35), outbox recovery, AES-256-GCM bank account encryption, remittance generation (BR-41). |
| **AI Extraction & OCR** | `Phase7AiInvoiceExtractionTest` | Magic byte signature verification, prompt injection defense, mathematical balance check, human review requirement, Phase 5 invoice linkage. |

---

## 4. Test Results Summary
- **Backend Test Count**: 96 tests run, 0 failures, 0 errors, 0 skipped (BUILD SUCCESS).
- **Frontend Unit Tests**: 2 tests run, 0 failures (Vitest).
- **Frontend Type Check**: 0 TypeScript compilation errors.
- **Frontend Build**: Vite production bundle compiled in ~8s with 0 warnings/errors.
