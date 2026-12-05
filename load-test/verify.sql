-- Checks that every payment made by the load test reached every consumer exactly once.
-- docker compose exec -T postgres psql -U test -d payments -f - < load-test/verify.sql

\echo '== payments'
select count(*) as payments,
       min(created_at) as since
from payment where reference = 'load-test' \gset
select :payments as payments;
select count(*) as unpublished_events from outbox_event where published_at is null;
select screening_status, count(*) from payment where reference = 'load-test' group by 1 order by 1;

\echo '== notification inbox'
\c notification
select status, count(*) from inbox_event where payload like '%"reference":"load-test"%' group by 1 order by 1;

\echo '== fraud-screening inbox'
\c fraud
select status, count(*) from inbox_event where payload like '%"reference":"load-test"%' group by 1 order by 1;

\echo '== ledger inbox and debits'
\c ledger
select status, count(*) from inbox_event where payload like '%"reference":"load-test"%' group by 1 order by 1;
select count(*) as debits, count(distinct payment_id) as payments_debited
from transactions where created_at >= :'since';

\echo '== latency from payment created (ms): p50, p95, p99'
select 'event stored in the ledger inbox' as step,
       percentile_cont(array[0.5, 0.95, 0.99]) within group (order by ms) as p50_p95_p99
from (select extract(epoch from received_at - (payload::json ->> 'occurredAt')::timestamptz) * 1000 as ms
      from inbox_event where payload like '%"reference":"load-test"%') x;

select 'ledger debit written' as step,
       percentile_cont(array[0.5, 0.95, 0.99]) within group (order by ms) as p50_p95_p99
from (select extract(epoch from t.created_at - (i.payload::json ->> 'occurredAt')::timestamptz) * 1000 as ms
      from transactions t
      join inbox_event i on (i.payload::json ->> 'paymentId')::uuid = t.payment_id
      where i.payload like '%"reference":"load-test"%') x;

\c payments
select 'fraud decision saved' as step,
       percentile_cont(array[0.5, 0.95, 0.99]) within group (order by ms) as p50_p95_p99
from (select extract(epoch from screened_at - created_at) * 1000 as ms
      from payment where reference = 'load-test' and screening_status = 'COMPLETED') x;
