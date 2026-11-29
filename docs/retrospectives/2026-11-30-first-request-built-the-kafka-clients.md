# The first request after a start built the Kafka clients and timed out at the gateway

## What happened

On 2026-11-29 `make smoke` failed once with `remittance returned HTTP 504: upstream request timeout`, right after the stack had rebuilt nine images and restarted two containers. The next run passed. The log of remittance-service showed the first request since its start creating a Kafka admin client, closing it 24 seconds later, and creating the Kafka producer, all on the request thread, while the gateway gives up after 15 seconds. [#327](https://github.com/chrysaor/JayPay/issues/327).

## Cause

- Every controller call sends a record to `jaypay.logging.out.stdout` through `LoggingAspect` before the controller runs. `spring.kafka.template.observation-enabled` makes `KafkaTemplate` tag each send with the Kafka cluster ID, and it reads the ID on the first send through `KafkaAdmin.clusterId()`, which creates an admin client and waits for `describeCluster`. Nothing created a Kafka client before that send, so the first request of every service but logging-consumer built the admin client and then the producer. The logs of the running stack show it in remittance-service, payment-service, banking-service and money-service.
- On a broker that answers at once this costs about 0.3 seconds. The wait has no bound below a minute: `KafkaAdmin` waits 30 seconds for the cluster ID, and `Admin.close()` then waits for the call to end at the admin client default of 60 seconds. `max.block.ms`, 2 seconds, bounds only the producer.
- Reproduced in a test of remittance-service with its own Kafka container. With the broker held to 2% of one CPU, the admin client lived 20.1 seconds and the first request took 22.1 seconds, the second 0.13. With the broker paused, the first request took 62.4 seconds, with no broker 62.1. With the broker answering, 0.8 seconds.
- The log of the incident is gone with its containers, so what slowed the broker that time is not measured. The request also spent 10 seconds before it created the admin client, work with no network call that takes 60 ms on an idle stack, so the whole machine was likely short of CPU during the rebuild.

## Why the checks missed it

No test timed the first request of a service. The service tests send their first request through MockMvc to a context whose Kafka answers at once, so the 0.3 seconds never showed. `make smoke` runs after `make up` has waited for the health checks, which passed before any Kafka client existed, and on an idle machine the first request stays far under the gateway timeout.

## Fix

[#327](https://github.com/chrysaor/JayPay/issues/327): `KafkaWarmUp` in `backend/libs/common` reads the cluster ID and the partitions of both topics after the beans are created and before the ports open, so the health checks pass only once the clients exist. The admin client gives up after 5 seconds instead of 60, so a start while Kafka does not answer takes at most 9 seconds more, and a later read of the cluster ID on a request thread, at most once every 5 minutes, waits no longer than that. With the fix, the first request took 10 ms with the broker answering, 8 ms with the broker paused after the start, and 2 seconds with the broker held to 2% of a CPU from the start, which is the `max.block.ms` of the test profile for each of its two sends.

## What changed so it is caught next time

`FirstRequestTest` in remittance-service starts the service on a broker of its own, pauses the broker, and fails when the first request takes 3 seconds or more. It failed at 62 seconds before the fix and passed 6 of 6 runs after it.
