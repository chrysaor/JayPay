# The Compose gateway kept the address of a recreated container for minutes

## What happened

On 2026-11-29, while #274 was checked on the Compose stack, `docker compose up -d` recreated the three site containers. Afterwards `http://localhost:8091` served the partner test site and `http://localhost:8094` the admin console, and `make e2e` failed. The access log of the gateway shows the route `partner-site` sending to the old address of `frontend-partner`, which `frontend-admin` had taken, until 7 minutes and 45 seconds after the recreation, and to the new address from 7 minutes and 56 seconds. The route `admin-site` sent to the old address of `frontend-admin`, which `frontend-partner` had taken, for as long as requests came. Nobody acted before the gateway moved by itself.

## Cause

Every backend of the gateway is a `Backend` with a host name, which Envoy resolves itself. Envoy Gateway 1.10.0 gives each of these clusters `dns_refresh_rate: 30s` and `respect_dns_ttl: true`, read from the config dump of the running proxy. The DNS of Docker answers a container name with a lifetime of 600 seconds, so the proxy asked again only every ten minutes. A recreated container gets an address that Docker hands out again, here to another site that listens on the same port, so the gateway kept a working connection to the wrong container instead of failing.

## Why the checks missed it

In the smoke test every container behind the gateway keeps the address it had when the gateway started. Nothing in it replaced a container behind the gateway. The smoke test already recreates the `dynamodb` container, but money-query-service reaches DynamoDB directly, not through the gateway. `make verify` renders and validates the gateway configuration but does not run it.

## Fix

The gateway chart has a value `dns`, which renders a `BackendTrafficPolicy` on the Gateway, and every other `BackendTrafficPolicy` of the chart sets `mergeType: StrategicMerge` so that its routes keep the setting. The Compose values set `respectDnsTtl: false` and `dnsRefreshRate: 1s`, so the proxy asks Docker again every second. The cluster keeps the default, because its backends are Services whose addresses stay. A proxy started from the new configuration has one second and no lifetime on all 21 route clusters, and otherwise the same listeners, routes and clusters as the proxy of the stack. [#284](https://github.com/chrysaor/JayPay/issues/284).

A request sent in the second before the proxy asks again can still go to the old address. It waits for the connect timeout and answers 503 with the flag `UF`.

## What changed so it is caught next time

On Compose the smoke test starts a second container of each site, stops and removes the first, and requires each of the three ports to serve the page with the title of its own site within 10 seconds. Starting the new container before the old one stops gives it a new address every time, so the check does not depend on which address Docker hands out. It was tried in a separate Compose project with the three site images and the gateway image. With the configuration of `develop` it failed in each of four runs, because `http://localhost:8090/` still did not serve its page after 10 seconds. With the fix it passed in each of eight runs.

The first version of the check failed two of five runs with the fix in place. Its first request went out 93 milliseconds after the old container was removed, reached the old address and waited the 10 seconds of the default connect timeout of the route `web-site`, so the check had no time left to ask again. Each request of the check now gives up after 3 seconds and the check asks again, so it measures how soon the gateway follows and not how long one request waits. Five of the eight passing runs needed that second request.
