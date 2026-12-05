-- Written in the same transaction as the payment. The relay publishes rows
-- with published_at null and stamps them once the broker has confirmed.
create table outbox_event (
    id           bigint generated always as identity primary key,
    event_id     uuid        not null unique,
    payment_id   uuid        not null,
    event_type   varchar(50) not null,
    payload      text        not null,
    created_at   timestamptz not null,
    published_at timestamptz
);

create index ix_outbox_event_unpublished on outbox_event (id) where published_at is null;
