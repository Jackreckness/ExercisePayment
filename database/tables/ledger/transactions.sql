-- One debit per payment, enforced by the database rather than by the consumer.
create table transactions (
    id         uuid           primary key default gen_random_uuid(),
    payment_id uuid           not null,
    type       varchar(10)    not null,
    account    varchar(20)    not null,
    amount     numeric(19, 4) not null,
    currency   varchar(3)     not null,
    created_at timestamptz    not null default now(),
    constraint uq_transactions_payment_type unique (payment_id, type)
);
