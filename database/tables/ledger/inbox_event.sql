-- Every event received from the broker. The listener only inserts; a scheduled job
-- does the work and keeps the retry state here.
-- status: PENDING (waiting or retrying), DONE, FAILED (given up, needs a person).
create table inbox_event (
    event_id        uuid        primary key,
    payload         text        not null,
    status          varchar(10) not null default 'PENDING',
    attempts        integer     not null default 0,
    next_attempt_at timestamptz not null default now(),
    last_error      text,
    received_at     timestamptz not null default now()
);

create index ix_inbox_event_due on inbox_event (next_attempt_at) where status = 'PENDING';
