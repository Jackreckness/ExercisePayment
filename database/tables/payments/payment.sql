create table payment (
    id                  uuid           primary key,
    idempotency_key     varchar(64)    not null,
    request_hash        varchar(64)    not null,
    source_account      varchar(20)    not null,
    destination_name    varchar(140)   not null,
    destination_account varchar(20)    not null,
    amount              numeric(19, 4) not null check (amount > 0),
    currency            varchar(3)     not null,
    reference           varchar(35)    not null,
    execution_date      date           not null,
    screening_status    varchar(20)    not null,
    fraud_decision      varchar(20),
    screened_at         timestamptz,
    created_at          timestamptz    not null,
    constraint uq_payment_idempotency_key unique (idempotency_key)
);
