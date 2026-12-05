-- One notification per payment. The key turns a repeat into a no-op.
create table notification (
    payment_id uuid        primary key,
    message    text        not null,
    sent_at    timestamptz not null default now()
);
