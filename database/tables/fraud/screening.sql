-- The provider's decision, kept before it is sent to the payment service so a failed
-- send never means asking the provider again.
create table screening (
    payment_id  uuid        primary key,
    decision    varchar(20) not null,
    screened_at timestamptz not null default now()
);
