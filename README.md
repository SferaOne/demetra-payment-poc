# Demetra 2.0 — Payment Policy PoC (Java 21)

## Scope
Four independently deployed Spring Boot 3.5 applications using PostgreSQL and Flyway. Each service owns its PostgreSQL schema. No Redis dependency. No NATS integration is implemented: `intake.outbox` provides a durable event staging point, but **is not yet a JetStream publisher or Temporal signal bridge**.

| Service | Port | Capability |
|---|---:|---|
| settlement-obligations | 8081 | Obligation storage and allocations (PoC helper) |
| payment-gateway | 8082 | Payment link creation (stub; URL intentionally invalid) |
| payment-intake | 8083 | Simulated inbound payment, allocation, outbox |
| refund-stub | 8084 | Initiate refund request (no real payout) |

### Run
Requires Docker Compose. `docker compose up --build`. Alternatively start PostgreSQL and use `gradle :settlement-obligations:bootRun` etc. Root build targets Java 21; Gradle 8.14+ is required. No Gradle wrapper is included.

### Swagger / OpenAPI
Each service exposes interactive API docs via springdoc-openapi:
- Swagger UI: `http://localhost:808X/swagger-ui.html` (8081 obligations, 8082 gateway, 8083 intake, 8084 refunds)
- OpenAPI JSON: `http://localhost:808X/v3/api-docs`

### Test flow
```bash
# Create obligation
curl -s -X POST localhost:8081/api/obligations -H 'Content-Type: application/json' \
 -d '{"policyId":"00000000-0000-0000-0000-000000000001","amount":1000.00,"currency":"RUB"}'
# Use returned id as OBLIGATION_ID
curl -s -X POST localhost:8082/api/payment-links -H 'Content-Type: application/json' \
 -d '{"obligationId":"OBLIGATION_ID","amount":1000.00,"currency":"RUB"}'
curl -s -X POST localhost:8083/api/payments -H 'Content-Type: application/json' \
 -d '{"obligationId":"OBLIGATION_ID","amount":400.00,"currency":"RUB","externalPaymentId":"pay-001"}'
curl -s localhost:8083/api/payments/events/pending
# Another payment of 600 => SETTLED. 700 => overpayment 100; initiate refund explicitly.
```

### Temporal subflow boundaries
`CreatePolicyWorkflow` launches `PaymentPolicyWorkflow` child with policyId, obligationId and timeout. The child calls Obligations and Gateway as activities, waits for a `payment_received` / `payment_rejected` signal or timeout, checks accumulated allocated amount, and starts refund activity for overpayment. The **Temporal Java worker, event consumer, and signal bridge are NOT included**. The supplied YAML is a design draft, not executable Temporal DSL.

### Business rules / open decisions
- PARTIAL payments accumulate against the same obligation; remaining amount can be exposed via a new payment link. Do **not** create a second obligation automatically, to avoid double debt until a business decision is approved.
- Overpayment is recorded separately. Refund request is not automatic; the workflow should decide when to invoke refund stub.
- Timeout and rejection are owned by Temporal; these services do not advance policy lifecycle.
- Inbound payment `externalPaymentId` is deterministic idempotency key (demo only). Real deployment needs scoped source-system identity, unique DB constraint, transactional inbox/outbox, event retries, and authorization.
- The payment intake write + obligations allocation + outbox insert is **not atomic across services**; a failed allocation is marked `ALLOCATION_PENDING` and needs reconciliation. Current retry with same key only returns the existing record. This is a known PoC limitation, not production-safe behavior.
- `GET /api/payments/events/pending` is an inspection endpoint, not a consumer protocol.
- No real acquiring, payouts, payment link delivery, authentication, NATS, or Redis are implemented.
