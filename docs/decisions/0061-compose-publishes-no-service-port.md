# 0061. Compose publishes no service port, and the services check no caller until the Rust version

## Release

0.8.0 (unreleased)

## Status

accepted

## Context

A service takes a request without the customer site mark as one from staff or from another service. Compose published every service port on `127.0.0.1`, so anyone on the machine could send such a request, internal endpoints included. The review of 0.7.0 found it ([#273](https://github.com/chrysaor/JayPay/issues/273)). The Kubernetes chart publishes no service port.

## Options

1. Stop publishing the service ports in Compose.
2. Have each service check its caller.

## Decision

The owner chose option 1 on 2026-11-30, and moved option 2 to the Rust version ([#325](https://github.com/chrysaor/JayPay/issues/325)), where the services are written again.

- `infra/docker/compose.yaml` publishes no port of the eight services. The sites reach them through the gateway as before.
- The smoke test sends its calls to banking-service and money-service, and its checks of every service port, from a short-lived `curlimages/curl` container on the Compose network, pinned by digest. The owner chose that over reusing an image of the stack that has curl, and over keeping the two ports. The Kubernetes smoke test keeps its port-forward.
- The smoke test checks that no host port from 8081 to 8087 or 8093 answers.
- The Vite dev servers forward `/api` to the site of the stack and no longer to a service.

## What we gave up

- A container in the Compose network still reaches every service without a mark.
- A dev server can no longer call a service without a token, and signing in from a dev server is not set up.

## When to decide again

When the Rust version designs the check of the caller.
