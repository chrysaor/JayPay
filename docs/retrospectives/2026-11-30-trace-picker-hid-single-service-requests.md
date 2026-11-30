# The trace picker of Grafana hid a request that one service answered alone

## What happened

After logging-consumer was removed in [#340](https://github.com/chrysaor/JayPay/pull/340), the trace picker of the Grafana dashboard `traces` left out every request that one service answered alone. With the smoke test as traffic on the Compose stack it listed 285 of 566 traces before and 65 of 532 after. The PR measured it, wrote it down in its tradeoffs and in decision 0060, and left the fix to [#338](https://github.com/chrysaor/JayPay/issues/338) in the same release.

## Cause

- The picker lists the traces of its query `HAVING uniqExact(ServiceName) > 1`, which came with the first dashboards in [#54](https://github.com/chrysaor/JayPay/pull/54). Neither the commit, the PR nor [#38](https://github.com/chrysaor/JayPay/issues/38) gives a reason. The only one written down is the description of the query, `Recent traces that cross more than one service`.
- The count of services stood in for the question whether a trace is a request. Every controller call sent a record to logging-consumer, so every request had a second service and passed. Without logging-consumer the count answers a different question.
- It did not keep the jobs out either. In 23 minutes of the Compose stack after the new images started, with one smoke run, 68 of 441 traces passed the rule: 21 requests, 42 runs of the settlement job of payment-service, which calls banking-service, money-service and event-flow-service, and 5 batches of an Axon processor of money-service that send a flow step. The picker opens the newest trace it lists, so on a stack without traffic it opened a settlement run.

## Why the checks missed it

No check read the queries of a dashboard. No step of `make verify` runs them, and the smoke test checked that traces cross the services with its own query, not the one Grafana runs. The removal of logging-consumer changed what the rule meant without touching the dashboard, so no diff showed the dashboard either.

## Fix

[#338](https://github.com/chrysaor/JayPay/issues/338): the picker lists a trace when its earliest span is a server span, `argMin(SpanKind, Timestamp) = 'Server'`, which is a request to a service. A job or an Axon processor starts its trace with an internal span and a Kafka listener with a consumer span. In the same 23 minutes it lists 230 of 441 traces, every one a request, among them 209 that one service answered alone, and none of the 47 job and processor traces the old rule let in. The table of recent traces above the picker still lists every trace.

## What changed so it is caught next time

The smoke test reads the query of the picker from `traces.json` and runs it on ClickHouse. It fails when the picker does not list the trace of an admin member lookup, which membership-service answers alone, or lists a trace that a scheduler started. On the running stack both checks failed with the old query, 0 lookups and 101 of 474 scheduler traces listed, and passed with the new one.
