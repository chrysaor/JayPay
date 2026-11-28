# The event flow reversed the steps of a flow when a clock stepped back

## What happened

On 2026-11-29, while checking [#255](https://github.com/chrysaor/JayPay/issues/255), `make smoke` failed once with "the remittance never showed every step as SUCCEEDED". The flow of that remittance listed `SENDER_DEBITED`, `RECEIVER_CREDITED`, `REMITTANCE_REQUESTED`, in that order, with `REMITTANCE_REQUESTED` as its last step, and it never changed. The event flow page of the admin console shows the same order to an operator. The bug is on `develop` and in 0.6.0, reported in [#263](https://github.com/chrysaor/JayPay/issues/263).

## Cause

event-flow-service ordered the steps of a flow by `occurredAt` (`Flow.IN_ORDER`), the wall clock of the service that reported each step, and took the start time, the last time, the last step and the first failed step from that order. A wall clock can step back. On the machine of the failure the guest agent of the Docker VM set the VM clock back by about 0.14 s every 10 s, and journald logged `Time jumped backwards`. The failed remittance crossed such a step: its row has `updated_at` 80 ms before `requested_at`, both written by the same database clock, so the debit was stamped before the request. In a deployment the steps of one flow come from services on different nodes, and NTP may step any of their clocks.

## Why the checks missed it

- `FlowTest.ordersStepsByTimeAndStepsOfTheSameInstantByTheirPlaceInTheFlow` pinned the order by time as the intended behaviour. Every other test of `Flow` and of `EventFlowKafkaTest` gave the steps times that run forward in the order of the flow, so no test recorded a flow whose times run backwards.
- [The retrospective of 2026-11-26](2026-11-26-tests-that-depend-on-timing.md) found that the steps of one flow can arrive on Kafka out of order and settled on the time of each step as the order, without asking whether those times come from one clock.
- The smoke test compares the order of the steps of every flow, but a flow only fails it when a clock step falls between two of its steps, about once in a few dozen runs on a loaded machine. The smoke test runs on a push to `develop` and to a release branch, not on a pull request.

## Fix

`Flow` orders the steps by their place in the flow type, the order `FlowStep` declares them, which is the order each flow moves through them. The last step and the first failed step follow that order. The start time is the earliest `occurredAt` and the last time the latest, so the start never comes after the last time and the hourly cleanup still reads the newest step. `occurredAt` is still what the timeline shows. Fixed in [#263](https://github.com/chrysaor/JayPay/issues/263).

## What changed so it is caught next time

- `FlowTest.keepsEachFlowInTheOrderItsServicesReportTheStepsWhileEveryClockRunsBackwards` records the steps of a top-up, a remittance, a payment and a settlement, including the failure, rollback and refund paths, with times that run backwards, so moving a step of `FlowStep` out of the order its flow moves through fails the build.
- `FlowTest.ordersTheStepsOfARemittanceByItsFlowWhenTheClockStepsBackBetweenThem` and `FlowTest.failsAtTheFirstFailedStepOfTheFlowWhenALaterStepCarriesAnEarlierTime` check the order, the last step, the failed step, the status and both times.
- `EventFlowKafkaTest.keepsTheStepsOfARemittanceInTheOrderOfItsFlowWhenTheClockStepsBackBetweenThem` sends the steps of the failed remittance through Kafka and reads the timeline and the flow list back.
- `docs/services.md` states that the order of the steps does not come from `occurredAt` and why.
