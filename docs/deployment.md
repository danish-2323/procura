# Procura 2.0 Deployment & Operations Guide

## 1. Overview
Procura 2.0 is designed for containerized deployment with Spring Boot (Java 21 LTS) and React (Vite/Nginx) backed by PostgreSQL 16 (with pgvector support) and MinIO object storage.

---

## 2. Environments

### 2.1 Development (Local)
- **Database**: PostgreSQL (Docker container `procura-postgres` or local H2 in-memory for unit/integration tests).
- **Storage**: MinIO local container or local folder `target/document-storage`.
- **AI / OCR Providers**: `DevMockDocumentOcrProvider` and `DevMockInvoiceExtractionProvider`.
- **Payment Provider**: `SandboxPaymentProvider`.
- **KMS**: `DefaultKeyManagementService` (AES-256-GCM with environment-injected master secret).

### 2.2 Production
- **Database**: Managed PostgreSQL 16 cluster with automated backups and connection pooling.
- **Storage**: Amazon S3 / Google Cloud Storage / Azure Blob Storage or private MinIO cluster.
- **AI / OCR Providers**: Dedicated Cloud Document Intelligence (Azure AI Document Intelligence, AWS Textract, or Google Cloud Document AI) configured via profile-specific Spring beans.
- **Payment Provider**: Dedicated banking/clearing gateway adapter with real mTLS credentials.
- **KMS**: AWS KMS / HashiCorp Vault / Azure Key Vault managed master encryption keys.

---

## 3. Environment Variables Configuration

Create a `.env` file based on `.env.example`:

| Variable | Description | Default / Example |
|---|---|---|
| `SERVER_PORT` | Backend application port | `8080` |
| `SPRING_PROFILES_ACTIVE` | Active Spring profile | `prod` (or `dev`) |
| `DB_HOST` | PostgreSQL host | `postgres` (or `localhost`) |
| `DB_PORT` | PostgreSQL port | `5432` |
| `DB_NAME` | Database name | `procura` |
| `DB_USER` | Database user | `procura_app` |
| `DB_PASSWORD` | Database password | *(Must be set securely)* |
| `JWT_SECRET` | Secret key for HS512 JWT tokens (256+ bit) | *(Must be 64 hex characters)* |
| `JWT_EXPIRATION_MINUTES` | Token validity | `15` |
| `JWT_REFRESH_EXPIRATION_DAYS` | Refresh token duration | `7` |
| `STORAGE_ENDPOINT` | MinIO / S3 endpoint | `http://minio:9000` |
| `STORAGE_ACCESS_KEY` | Storage Access Key | `minioadmin` |
| `STORAGE_SECRET_KEY` | Storage Secret Key | *(Must be set securely)* |
| `STORAGE_BUCKET` | Storage bucket name | `procura-files` |
| `AI_ENABLED` | Enable AI extraction worker | `true` |

---

## 4. Docker Compose Deployment

```bash
# 1. Setup environment file
cp .env.example .env
# Edit .env with secure passwords

# 2. Start the stack
docker compose up -d --build

# 3. Check container status
docker compose ps

# 4. View application logs
docker compose logs -f backend
```

---

## 5. Database Migrations (Flyway V1–V9)

Migrations run automatically on backend startup (`spring.flyway.enabled=true`).
- `V1`: Baseline schema & core tables.
- `V2`: Phase 1 identity, authentication, lockout & audit logs.
- `V3`: Phase 2 requisitions, budget controls & approval chains.
- `V4`: Phase 3 RFQ, supplier onboarding & quotation scoring.
- `V5`: Phase 4 purchase orders, goods receipt & inventory segregation.
- `V6`: Phase 5 invoice lifecycle & 3-way matching.
- `V7`: Phase 6 accounts payable, payment processing & remittance.
- `V8`: Phase 6.1 payment hardening, transactional outbox & bank encryption.
- `V9`: Phase 7 AI invoice extraction, OCR jobs & human review.

To verify migrations:
```bash
cd backend
mvn test -Dtest=MigrationVerificationTest
```

---

## 6. Health & Actuator Endpoints

- Health check: `GET http://localhost:8080/actuator/health`
- Detailed health: `GET http://localhost:8080/actuator/health/readiness`
- Metrics: `GET http://localhost:8080/actuator/metrics`
- Swagger UI: `GET http://localhost:8080/swagger-ui/index.html`

---

## 7. Backup and Recovery

### PostgreSQL Backup
```bash
docker exec -t procura-postgres pg_dump -U procura_app -F c -b -v -f /tmp/procura_backup.dump procura
docker cp procura-postgres:/tmp/procura_backup.dump ./procura_backup.dump
```

### PostgreSQL Restore
```bash
docker cp ./procura_backup.dump procura-postgres:/tmp/procura_backup.dump
docker exec -t procura-postgres pg_restore -U procura_app -d procura -v /tmp/procura_backup.dump
```

---

## 8. Operational Diagnosing & Worker Recovery

### Payment Outbox Stuck Processing:
If an application server crashes during an in-flight payment attempt:
- `PaymentOutboxProcessor` automatically queries pending and stale records older than 2 minutes.
- Stale claims are re-assigned to healthy workers.

### Document Extraction Stuck Jobs:
- `DocumentProcessingPipelineService` detects jobs in `OCR_PROCESSING` or `AI_EXTRACTION` with claim timestamps older than 2 minutes.
- Jobs are re-queued up to `max_retries = 3` before being placed in `FAILED` status with audit trail notes.
