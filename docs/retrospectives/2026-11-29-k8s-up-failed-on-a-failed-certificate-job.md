# make k8s-up failed when the certificate Job of Envoy Gateway failed at the start

## What happened

On 2026-11-29, while #269 was checked on the cluster, `make k8s-up` failed with `deployment "envoy-gateway" exceeded its progress deadline`. A second run failed the same way within seconds, and the third passed.

## Cause

The Envoy Gateway install has a Job `eg-gateway-helm-certgen` that writes the Secret `envoy-gateway`, which the controller mounts. Its backoff limit is 1. Right after the cluster started the Job failed twice within seconds, so the Secret did not exist and the controller pod stayed in `ContainerCreating`. `scripts/k8s.sh` only waited for the rollout of the Deployment.

The second run applied the install again, which created the Job again, and the Job completed. The run still failed, because `kubectl rollout status` fails at once on a Deployment that is already marked as past its progress deadline.

Why the Job failed is not known. Its pods were deleted before their log was read. In an earlier start the controller restarted once with a timeout on the address of the API server, and the machine was under load both times.

## Why the checks missed it

The Job had not failed in any earlier start, and nothing made it fail on purpose. `scripts/k8s.sh` had no test of its own.

## Fix

`scripts/k8s.sh` waits for the Secret. When the Job failed, it prints the last lines of the log of the Job, deletes it and applies the install again. When the Job is gone and left no Secret, it applies the install again. It then waits for the Deployments to become available, which does not fail on the old condition. [#293](https://github.com/chrysaor/JayPay/pull/293)

## What changed so it is caught next time

`scripts/test_k8s_certificates.py` runs the step against a `kubectl` that it fakes, with a Job that failed, a Job that is gone and a Secret that exists, in the `scripts` step of `make verify`. The next failure of the Job prints its log, which is what was missing to find the cause.
