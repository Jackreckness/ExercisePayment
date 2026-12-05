# Payment Event Relay

![Component diagram](images/component-diagram.png)

**Stack:** Java 25, Spring Boot 4.1, PostgreSQL 16, RabbitMQ 3.13, Gradle, Docker.

## Local run

```bash
# Requires Docker. After a table change, reset with: docker compose down -v
docker compose up --build
```

| Services | Usage |
|---|---|
| API | http://localhost:8080 |
| RabbitMQ console | http://localhost:15672 (test / 123) |
| PostgreSQL | localhost:5433 (test / 123) |

### Assumptions

- NZ account numbers: the format is checked, not the checksum.
- NZD, AUD and USD are supported, and the list is configured.
- Current solution ties to PostgreSQL, uses feature like 'FOR UPDATE SKIP LOCKED', 'ON CONFLICT DO NOTHING' and 'timestamptz' for simplification.
- Only the 'decision' is taken from the simulated fraud screening API; other fields such as the risk score and reasons are ignored in this exercise.
- Fraud screening does not block the ledger, so a payment is posted to the ledger whatever the screening outcome.

## Key design decisions

### 1. Focus: data consistency

A deliberately simplified solution focused on data consistency.  Retries, serivce outages, and provider failures are expected. However, every accepted payment reaches every consumer at least once, and a duplicate never creates a second payment, notification or debit. The rest is kept simple: simulated consumers, no authentication, and other production concerns listed under **Future improvements**.

### 2. Idempotent API

POST /payments requires an Idempotency-Key, stored unique with a SHA-256 hash of the request body. Concurrent payments are also settled by the unique constraint.

| Request | Response |
|---|---|
| Payment with new key | 201 Created with Location |
| Same key, same payment | 200 OK with the original payment; nothing published again |
| Same key, different payment | 409 Conflict, key reused issue |



### 3. Transactional outbox

The payment and an outbox_event row are written in **one transaction**; a scheduled relay job publishes the event afterwards.

- **Support multiple replicas:** Using 'FOR UPDATE SKIP LOCKED' stops  replicas sending the same row.
- **Confirmed before marked sent:** Messages in the outbox are marked sent only after a RabbitMQ publisher confirm, no message will be lost.
- **Broker outages:** Payments are still accepted and go out once the broker is back since their requests are persisted in the outbox.

### 4. Idempotency inbox pattern

Each consumer persists incoming messages in an inbox_event table with deduplication, and the table works as a queue that a scheduled worker processes.

**Compared to retry queues and a DLQ:** the broker stays one exchange and plain queues, and retry state is visible and fixable in SQL instead of spread across broker queues.

**Trade-off:** a database write per event and up to one poll interval (currently set to 1 second) of extra latency.

### 5. Duplicates prevention

| Duplicate scenario | Guard |
|---|---|
| Client resends a payment | Idempotency key: the original payment is returned, no new event |
| Same event delivered twice | Inbox primary key on the event id: the repeat is ignored |
| Two different events for one payment | Ledger unique (payment_id, type): one debit only |


### 6. Money

- **Type:** a custom data type (amount: BigDecimal, curreny: Currency), amount is stored as NUMERIC(19,4) in database.
- **Scale:** amounts are normalised to the currency's own scale (e.g. NZD 2 digits). This keeps the  hash and responses stable: Input 125.5 and 125.50 become the same.
- **Response:** money outputs into a JSON `{"value": "1250.00", "currency": "NZD"}`, with the value as a string so clients will not accidentally parse it as a float.

### 7. Fraud screening provider

- **Timeouts and rate limits:** a slow or silent provider is expected. A timeout, HTTP 408 or 429 is retried; any other 4xx fails at once.
- **Errors on HTTP 200:** the body is always parsed. An error in the body is treated as a failure, even with HTTP 200, and a decision returned with a 500 is not used.
- **Defensive XML:** JAXB maps only the elements this service reads, so new vendor fields are ignored. DTDs and external entities (XXE) are disabled.
- **Stub and config:** locally, the vendor is simulated in-process by a RestClient interceptor, not a separate HTTP server. Deployed environments call the real provider: the Kubernetes ConfigMap sets FRAUD_FAKE_ENABLED=false and the provider URL, and the API key comes from a Secret.

### 8. Database

One PostgreSQL server holds **a database per app** in this exercise. Each app reads and writes only its own database. In production the setup could differ, for example a separate server per app, while the ownership rule stays the same.

![Database schema](images/db-schema.png)


## Testing

### Unit and integration tests

- **Unit tests:** validation, money, the vendor XML parser, the HTTP clients and the inbox processor are tested on their own, without Spring.
- **Integration tests:** each app runs end to end against real PostgreSQL and RabbitMQ in Testcontainers, with failures such as a broker outage reproduced rather than mocked.

```bash
./gradlew test                      # every module; Docker must be running
./gradlew :payment-service:test     # one module
```

The edge cases they cover:

| ID | Scenario | Behaviour | Test Coverage |
|---|---|---|---|
| S1 | Client retries a request | 200 with the original payment; one event | PaymentApiTest |
| S2 | 8 identical requests at the same instant | One payment, one event | PaymentApiTest (concurrent retries) |
| S3 | Key reused with a different body | 409 Conflict | PaymentApiTest |
| S4 | Broker down | Payment accepted with 201, published when the broker returns | BrokerOutageTest (stops the real broker) |
| S5 | Consumer down | The others carry on; it catches up from its queue on restart | Manual: stop the consumer, e.g. `docker compose stop ledger` |
| S6 | Crash after the broker confirm, before commit | Duplicate delivery, absorbed by the inbox and the ledger constraint | LedgerTest, NotificationTest |
| S7 | Same payment, two different events | One debit | LedgerTest |
| S8 | Vendor error with HTTP 200 / 500 / 408 / 429, or a timeout | 5 attempts, 10s apart, without blocking other events, then FAILED | FraudScreeningClientTest, FraudScreeningTest |
| S9 | Vendor says Retryable=false, or an unknown decision | Fails at once, no retries | ScreeningResponseParserTest, FraudScreeningTest |
| S10 | payment-service down during the call-back | Retried with the stored decision; provider not called again | FraudScreeningTest |
| S11 | Second fraud decision for a payment | Ignored; the first is final | PaymentApiTest |
| S12 | Unreadable message in consumer | FAILED immediately, no retry, logged in DB | InboxProcessorTest |
| S13 | One event keeps failing | The other events are still processed; the failing one gets 5 attempts, then FAILED | InboxProcessorTest, FraudScreeningTest |
| S14 | Provider returns HTTP 500 with a decision | Decision not used; retried as a provider error | FraudScreeningClientTest |
| S15 | Provider adds new fields | Ignored; only the decision is read | ScreeningResponseParserTest |
| S16 | Provider renames or drops the decision field, or sends a DTD (XXE) | Treated as a provider error: retried, then FAILED for a person to check | ScreeningResponseParserTest |
| S17 | Duplicate reaches the inbox after the effect was applied, before DONE | Not applied again: notification and debit keyed on payment_id, stored fraud decision reused | NotificationTest, LedgerTest, FraudScreeningTest |

### Load test

A k6 script sends 3,000 payments at 50/s for 60s + 300 duplicated requests. An SQL script then checks that every payment reached every consumer exactly once.

```bash
FRAUD_DELAY_RATE=0 docker compose up -d --build
docker run --rm -i -v "$PWD/load-test:/scripts" grafana/k6 run /scripts/payments.js
docker compose exec -T postgres psql -U test -d payments -f - < load-test/verify.sql
```

| API | Result |
|---|---|
| Requests | 3,300 = 3,000 payments + 300 concurrent duplicates (55 req/s) |
| Payments created | 3,000 |
| Duplicate pairs answered 200 with the same payment | 300 / 300 |
| Errors / failed checks | 0% / 0% |
| Latency p50 / p95 / p99 | 5 ms / 11 ms / 34 ms |
| Events left unpublished in the outbox | 0 |
| Notifications recorded (distinct payments) | 3,000 (3,000) |
| Ledger debits (distinct payments) | 3,000 (3,000) |
| Fraud screening DONE / FAILED | 2,989 / 11 |

*The 11 FAILED events hit the fake provider's 30% error rate on all 5 attempts, close to the expected 0.3^5 × 3,000 ≈ 7.*

| Event processing | p50 | p95 | p99 |
|---|---|---|---|
| Event stored in each consumer's inbox | 0.53 s | 0.97 s | 1.01 s |
| Ledger debit written | 1.03 s | 1.70 s | 1.92 s |
| Fraud decision saved on the payment | 1.4 s | 22.3 s | 33.2 s |

*The delay comes mainly from the 1s poll intervals and, for fraud, the simulated provider failures retried after 10s.*


## Deployment and CI/CD

**Image:** one multi-stage Dockerfile builds any module. The runtime is a JRE running as a non-root user, with the NZ time zone, and sized from the container's memory limit.

**Kubernetes:** Using Kustomize, one base folder per app and an overlay per environment. 
``` bash
# validation
kubectl apply --dry-run=server -k k8s/overlays/prod # pass
kubectl apply --dry-run=server -k k8s/overlays/test # pass
```

**Pipeline (Jenkinsfile):**

```
Build → Test → Static analysis* → Dependency scan* → Build image → Image scan* → Push image
→ Deploy to test → [manual approval] → Deploy to prod
(* placeholder)
```

- **Images:** one image per app, tagged with the commit SHA. Each is built once, and the same images are promoted from test to prod.
- **Deploys:** each deploy waits for `kubectl rollout status` on every app.
- **Branches:** stages from Build image onwards run on main only.

## Project structure

```
solution/
├── payment-service/          the service under test: REST API, validation, outbox relay
├── consumers/
│   ├── notification/         the notification service
│   ├── fraud-screening/      the fraud service, which calls the fraud provider, reports the decision back
│   └── ledger/               the ledger service, posts exactly one debit per payment
├── common/                   shared library: event, queue topology, inbox, test helpers
├── database/                 SQL scripts that create each database and its tables
├── k8s/                      Kustomize base (one folder per app) + test/prod overlays
├── postman/                  postman request collection
├── load-test/                k6 load test and the SQL that checks its results
├── images/                   README diagrams
├── Dockerfile                one multi-stage image for any module (--build-arg MODULE=…)
├── docker-compose.yml        all four apps + PostgreSQL + RabbitMQ
└── Jenkinsfile               CI/CD pipeline
```

Each app is organised in layers (`controller`, `service`, `listener`, `repository`, `entity`, …), using only the ones it needs. A shared common library holds the inbox and the 'EventHandler' interface used by all three consumers.

## Future improvements

1. **Observability:** collect logs and add queue metric monitoring.
2. **Security:** authentication and account permission checking. The screening endpoint gets a service-to-service auth.
3. **Schema migrations:** Flyway, run by the pipeline.
4. **Pipeline:** implement the static analysis, dependency scan and image scan stages, add an end-to-end test over docker compose, and roll back automatically when a rollout fails.
5. **Availability:** two or more replicas of each app across zones, PostgreSQL with automatic failover, and a three-node RabbitMQ cluster with quorum queues.
6. **Scaling:** autoscale payment-service on CPU or request rate, and the consumers on inbox backlog (PENDING rows).
7. **Reconciliation:** add a reconcile job, or a clean-up SQL run by operations, that finds issues not covered.
8. **Unstorable messages:** a failed inbox insert puts the message back on the queue, which is good for a database outage, but a message that can never be stored loops forever. Add a delivery limit with a dead-letter queue.
