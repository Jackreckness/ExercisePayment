package com.jack.payment.entity;

import com.jack.payment.enums.FraudDecision;
import com.jack.payment.enums.ScreeningStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "payment")
public class Payment {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "idempotency_key", nullable = false, updatable = false, length = 64)
    private String idempotencyKey;

    @Column(name = "request_hash", nullable = false, updatable = false, length = 64)
    private String requestHash;

    @Column(name = "source_account", nullable = false, updatable = false, length = 20)
    private String sourceAccount;

    @Column(name = "destination_name", nullable = false, updatable = false, length = 140)
    private String destinationName;

    @Column(name = "destination_account", nullable = false, updatable = false, length = 20)
    private String destinationAccount;

    @Embedded
    private Money amount;

    @Column(name = "reference", nullable = false, updatable = false, length = 35)
    private String reference;

    @Column(name = "execution_date", nullable = false, updatable = false)
    private LocalDate executionDate;

    @Enumerated(EnumType.STRING)
    @Column(name = "screening_status", nullable = false, length = 20)
    private ScreeningStatus screeningStatus = ScreeningStatus.PENDING;

    @Enumerated(EnumType.STRING)
    @Column(name = "fraud_decision", length = 20)
    private FraudDecision fraudDecision;

    @Column(name = "screened_at")
    private Instant screenedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected Payment() {
        // for JPA
    }

    public Payment(String idempotencyKey, String requestHash, String sourceAccount, String destinationName,
                   String destinationAccount, Money amount, String reference, LocalDate executionDate,
                   Instant createdAt) {
        this.idempotencyKey = idempotencyKey;
        this.requestHash = requestHash;
        this.sourceAccount = sourceAccount;
        this.destinationName = destinationName;
        this.destinationAccount = destinationAccount;
        this.amount = amount;
        this.reference = reference;
        this.executionDate = executionDate;
        this.createdAt = createdAt;
    }

    /** A decision is final: once one is recorded, a repeated or late call changes nothing. */
    public void completeScreening(FraudDecision decision, Instant screenedAt) {
        if (screeningStatus == ScreeningStatus.COMPLETED) {
            return;
        }
        this.screeningStatus = ScreeningStatus.COMPLETED;
        this.fraudDecision = decision;
        this.screenedAt = screenedAt;
    }

    public void failScreening() {
        if (screeningStatus == ScreeningStatus.PENDING) {
            this.screeningStatus = ScreeningStatus.FAILED;
        }
    }

    public UUID getId() {
        return id;
    }

    public String getIdempotencyKey() {
        return idempotencyKey;
    }

    public String getRequestHash() {
        return requestHash;
    }

    public String getSourceAccount() {
        return sourceAccount;
    }

    public String getDestinationName() {
        return destinationName;
    }

    public String getDestinationAccount() {
        return destinationAccount;
    }

    public Money getAmount() {
        return amount;
    }

    public String getReference() {
        return reference;
    }

    public LocalDate getExecutionDate() {
        return executionDate;
    }

    public ScreeningStatus getScreeningStatus() {
        return screeningStatus;
    }

    public FraudDecision getFraudDecision() {
        return fraudDecision;
    }

    public Instant getScreenedAt() {
        return screenedAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
