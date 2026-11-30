# 0064. Memory requests follow measured use, and the JVMs start smaller

## Release

0.9.0 (unreleased)

## Status

accepted

## Context

[#324](https://github.com/chrysaor/JayPay/issues/324) runs three environments on the local cluster, and decision [0063](0063-observability-in-a-platform-namespace.md) moved the tools that observe them into one namespace. Each environment still requested about 7.6 GiB, because every memory request equalled its limit, while the Compose stack used about 4.7 GiB for the same containers after `make smoke`. The owner asked on 2026-11-30 to shrink the JVM settings, to lower the requests to measured use, to lower the heap of Kafka to 256 MiB and to try Keycloak at 512 MiB.

## Options

- Requests equal to the limits, as before, and a larger node.
- Requests near measured use, limits unchanged, and the JVMs started smaller.

## Decision

The owner chose the second on 2026-11-30, as part of option A of decision 0063.

- `backend/Dockerfile` starts every service with `-XX:+UseSerialGC -Xss512k -XX:ReservedCodeCacheSize=48m -XX:TieredStopAtLevel=1`. After `make smoke` on the Compose stack the eight services used 303 to 368 MiB, against 380 to 470 MiB before.
- Kafka runs with a 256 MiB heap and a 512 MiB limit, and used 374 MiB after three smoke runs.
- Keycloak keeps its 768 MiB limit. At 512 MiB it used 500 MiB after three smoke runs, too close to the limit to keep.
- The requests of one environment add up to about 5.3 GiB: 384 MiB for each service, 448 MiB for Kafka, 704 MiB for Axon Server, 576 MiB for Keycloak, 192 MiB for PostgreSQL, 128 MiB for DynamoDB Local and 64 MiB for Vault. The namespace `platform` requests about 1 GiB.

## What we gave up

- A pod can be scheduled on a node that does not hold its limit, so a node that runs every pod near its limit can run out of memory. The node reports the memory of the whole VM as allocatable, which was already true.
- The C1 compiler alone runs hot code slower than C2. The serial collector stops the application for each collection.

## When to decide again

When a cloud environment exists, where production gets its own requests and limits.
