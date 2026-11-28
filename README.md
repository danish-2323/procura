# Procura 2.0

> Enterprise-Grade, AI-Assisted, Event-Driven Procure-to-Pay & Accounts Payable Platform for Mid-Size and Large Enterprises.

[![CI Pipeline](https://github.com/procura/procura/actions/workflows/ci.yml/badge.svg)](https://github.com/procura/procura/actions)
[![License: MIT](https://img.shields.io/badge/License-MIT-blue.svg)](LICENSE)
[![Java 21](https://img.shields.io/badge/Java-21%20LTS-orange.svg)](https://adoptium.net/)
[![Spring Boot 3.4](https://img.shields.io/badge/Spring%20Boot-3.4.2-brightgreen.svg)](https://spring.io/projects/spring-boot)
[![Vite + React](https://img.shields.io/badge/Frontend-React%2018%20%2B%20Vite-blue.svg)](https://react.dev/)

---

## 1. Overview & Problem Statement

Modern enterprise procurement frequently suffers from fragmented communication, disconnected spreadsheets, paper-based invoice handling, and uncoordinated payment approvals. This results in rogue spending, invoice discrepancies, duplicate disbursements, and security vulnerabilities.

**Procura 2.0** solves this with an end-to-end, modular, auditable procure-to-pay architecture enforcing strict mathematical financial invariants, segregation of duties, automated 3-way matching, bank account encryption, durable payment outbox processing, and AI-powered document extraction with human validation.

---

## 2. Key Modules & Functional Architecture

1. **Identity & Security (Phase 1)**: RBAC (Roles: Buyer, Approver, Procurement Officer, Finance Manager, Finance Director, CFO, Supplier Admin), BCrypt password hashing, JWT authentication, and append-only audit logging.
2. **Requisitions & Budget Controls (Phase 2)**: Requisition approval hierarchy with automated budget reservations (`RESERVE`), commitment (`COMMIT`), and release (`RELEASE`).
3. **Supplier Management & RFQ Sourcing (Phase 3)**: Supplier onboarding, document expiry monitoring (`RESTRICTED` status trigger), RFQ issuance, and deadline-enforced quotation scoring.
4. **Purchase Orders & Goods Receipt (Phase 4)**: PO lifecycle, tolerance checks, receiving inspections with inventory quarantine segregation for damaged items.
5. **Invoice Lifecycle & 3-Way Matching (Phase 5)**: Cumulative 3-way matching across PO lines and Goods Receipts with tolerance enforcement and authorized discrepancy overrides.
6. **Accounts Payable & Payment Processing (Phase 6, 6.1, 6.2)**: Multi-level payment approval, self-approval prevention, AES-256-GCM bank account encryption, durable payment outbox, and automatic remittance generation.
7. **AI Document Extraction & OCR (Phase 7)**: File magic byte verification, prompt injection defense, OCR abstraction, mathematical balance validation, and human review before Phase 5 submission.

---

## 3. Technology Stack

- **Backend**: Java 21 LTS, Spring Boot 3.4.2, Spring Modulith, Spring Security, Spring Data JPA, Flyway V1–V9, PostgreSQL Dialect.
- **Frontend**: React 18, TypeScript, Vite, Tailwind CSS, TanStack Query, Lucide React.
- **Data & Storage**: PostgreSQL 16 (pgvector), MinIO / S3-compatible Object Storage.
- **Testing**: JUnit 5, AssertJ, Mockito, Vitest.
- **CI/CD & DevOps**: GitHub Actions, Docker, Docker Compose, Nginx.

---

## 4. Quickstart (Local Docker Compose)

```bash
# 1. Copy sample environment file
cp .env.example .env

# 2. Start PostgreSQL, MinIO, Backend, and Frontend
docker compose up -d --build

# 3. View status
docker compose ps
```

- **Frontend Application**: [http://localhost:5173](http://localhost:5173)
- **Backend API & Health**: [http://localhost:8080/actuator/health](http://localhost:8080/actuator/health)
- **OpenAPI / Swagger UI**: [http://localhost:8080/swagger-ui/index.html](http://localhost:8080/swagger-ui/index.html)
- **MinIO Storage Console**: [http://localhost:9001](http://localhost:9001)

---

## 5. Local Development Setup

### Backend (Java 21 + Maven)
```bash
cd backend
mvn clean compile
mvn test
mvn spring-boot:run
```

### Frontend (Node 24 + pnpm)
```bash
cd frontend
pnpm install
pnpm exec tsc --noEmit
pnpm run test -- --run
pnpm run dev
```

---

## 6. Security Architecture & Invariants

- **Zero Duplicate Budget Spend**: Payment execution does not alter procurement budgets; budget SPEND occurs exclusively on invoice approval.
- **Segregation of Duties**: Payment creators cannot approve their own payment instructions; multi-tiered approval enforced by financial amount thresholds.
- **Bank Account Encryption**: Supplier bank account numbers are encrypted at rest using AES-256-GCM with cryptographically random 96-bit nonces.
- **Untrusted AI Document Input**: OCR and AI outputs are treated as untrusted data. AI extraction can never directly approve an invoice or disburse funds.
- **Magic Byte Verification**: Strict file signature checks ensure PDF, PNG, and JPEG integrity, rejecting masqueraded files.

---

## 7. Known Production Dependencies & Limitations

| Capability | Development Status | Production Deployment Requirement |
|---|---|---|
| **AI Document Extraction** | Dev Mock Provider active | Requires AWS Textract, Azure Document Intelligence, or GCP Document AI credentials. |
| **Payment Gateway** | Sandbox Payment Provider | Requires live banking API / clearing house credentials with mTLS. |
| **Master Key Management** | Default KMS (Environment-driven) | Requires AWS KMS, Azure Key Vault, or HashiCorp Vault integration. |
| **Document Storage** | Local FS / MinIO container | Requires production S3 bucket with IAM access policies. |

---

## 8. Documentation Index

- [Architecture Guide](docs/architecture.md)
- [Business Rules Matrix (BR-01 to BR-46)](docs/business-rules.md)
- [Domain State Machines](docs/state-machines.md)
- [Deployment & Operations Guide](docs/deployment.md)
- [Testing & Quality Assurance Guide](docs/testing.md)
- [API Examples](docs/api-examples.md)
- [ER Diagram](docs/er-diagram.md)
