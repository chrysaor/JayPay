# The trace picker trusted the clocks of two services

## What happened

`make smoke` failed on the Compose stack with `the traces dashboard lists 1 of 442 traces that a scheduler started`. The trace was a settlement run of payment-service. Its earliest span was a server span of banking-service, which started 21 ms before the scheduler span of payment-service at its root, and 122 ms before the client span of payment-service that called it.

## Cause

- [#338](https://github.com/chrysaor/JayPay/issues/338) made the picker list a trace when its earliest span is a server span, `argMin(SpanKind, Timestamp) = 'Server'`. That holds only while every service stamps its spans on the same clock.
- They do not. In two hours of the Compose stack, a server span of banking-service started before the client span of payment-service that called it in 219 of 9,806 calls, by up to 195.6 ms, and a span of event-flow-service started before the Kafka send of payment-service in 95 of 15,311, by up to 97.3 ms. The offsets came in bursts: 33 of 100 calls in the minute of 09:10 on the stack of `develop`, and in 4 of the first 7 minutes after new images started, with no offset in the minutes between. Where the offset comes from was not traced further.
- A settlement run calls banking-service many times, so a burst puts one of its server spans first.

## Why the checks missed it

The smoke test of #338 runs the query of the picker and fails when it lists a scheduler trace, and it passed on the runs of that PR. It catches the fault only when a burst of offset falls on a settlement run in the hour it reads.

## Fix

[#352](https://github.com/chrysaor/JayPay/issues/352): the picker reads the parent links instead of the timestamps. It lists a trace when every span whose parent is not in the trace is a server span. A request through the gateway starts with a server span whose parent, the gateway, sends no span, and a job or an Axon processor starts with an internal span that has no parent. On the hour of the stack after the fix, the new query lists the 1,151 requests that the old one listed, leaves out the scheduler trace it listed, and lists no other trace. A first version compared the arrays of span ids within each trace and ran out of the 384 MiB that ClickHouse allows a query on a settlement run. The query that shipped keeps the spans whose trace and parent are not a trace and span of the hour, and peaked at 9.7 MB.

## What changed so it is caught next time

The query of the picker no longer compares timestamps of two services, so an offset between their clocks cannot change what it lists. The smoke check of #338 stays and ran five times on the stack.
