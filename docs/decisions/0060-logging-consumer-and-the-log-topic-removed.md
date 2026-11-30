# 0060. logging-consumer, the log topic and the aspect that wrote it are removed

## Release

0.8.0 (unreleased)

## Status

accepted

## Context

logging-consumer was 26 lines that wrote each record of `jaypay.logging.out.stdout` to its own log, and logs already reach ClickHouse through the Collector ([#135](https://github.com/chrysaor/JayPay/issues/135), finding 7). The owner chose option B of #135 on 2026-11-26, which removes the workload in 0.8.0. Kafka stays in every option of #135. [#165](https://github.com/chrysaor/JayPay/issues/165) asks to decide whether `LoggingAspect` and the topic go with the workload. The negative Kafka counter of [#154](https://github.com/chrysaor/JayPay/issues/154) came from the consumer of logging-consumer, and #165 closes its cause for this service only.

What the code showed before the change:

- Only logging-consumer read the topic. No other listener, no Collector receiver, no dashboard and no smoke step read it.
- `LoggingAspect` sent `Before executing method: <name>` before every method of a bean in a web adapter package, with neither the service nor the arguments. logging-consumer logged it, so the line reached `otel.otel_logs` under the service name `logging-consumer`, with the trace id of the request.
- Each of those calls is already an HTTP server span in `otel.otel_traces`, with the service, the route, the status and the trace id.
- `make verify` fails when a Kafka topic has no reader, so the topic could not stay without a consumer.

## Options

- Remove the workload and keep the aspect and the topic. The services keep writing records that nobody reads.
- Remove the workload, `LoggingAspect`, `LoggingProducer`, the key `logging.topic` and the topic.

## Decision

The second option. The services write only `jaypay.flow.events`, and event-flow-service is the only Kafka consumer. `KafkaWarmUp` reads the cluster ID and the partitions of the flow topic before a service opens its ports, so a service that starts while Kafka does not answer starts at most 7 seconds later instead of 9. The common library no longer depends on `spring-boot-starter-aspectj`, which it had only for the aspect. `FirstRequestTest` now sends a flow step on the first request, because a request no longer sends to Kafka by itself.

The smoke checks the Kafka boundary with the trace of a saga top-up that reaches event-flow-service, and checks the logs of a trace on the saga trace only, whose steps write `INFO` lines.

## What we gave up

- The Java method name of a controller call is in no store. The route of its HTTP span names the endpoint instead.
- A request whose code writes no log line has no row in `otel.otel_logs`, so the traces dashboard shows no logs for it.
- The trace picker of the traces dashboard listed only traces with more than one service, and logging-consumer had been the second service of every request, so a request that one service answered alone dropped out of it. [#338](https://github.com/chrysaor/JayPay/issues/338) lists every trace that starts with a request to a service instead.
- A broker that already holds the topic keeps it, with its records until the retention of the broker removes them. Nothing deletes the topic.

## When to decide again

When an operator needs a log line for each request.

## Links

- Issues [#165](https://github.com/chrysaor/JayPay/issues/165), [#135](https://github.com/chrysaor/JayPay/issues/135), [#154](https://github.com/chrysaor/JayPay/issues/154), [#327](https://github.com/chrysaor/JayPay/issues/327)
- Decision [0051](0051-merchant-model-in-payment-service.md), which records option B
