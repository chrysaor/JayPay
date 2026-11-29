# 0059. The endpoint contract records the fields of every request and response, read from the Java sources

## Release

0.8.0 (unreleased)

## Status

accepted

## Context

`docs/api-contract.md` listed the service, method and path of each endpoint, so a field of a request or a response could be removed, renamed or given another type and the `contract` step still passed. After 0.9.0 the backend is written again in another language, and this file is the specification of the new services ([#325](https://github.com/chrysaor/JayPay/issues/325)). The issue asks the contract to record the fields of each request and response with their types, the `contract` step to fail when one changes without `make contract`, and the diff of the file in a PR to show the change a caller sees ([#321](https://github.com/chrysaor/JayPay/issues/321)). A consumer driven contract tool such as Pact or Spring Cloud Contract is not approved, and the brief of this PR asked for no new library.

## Options

- `scripts/extract-endpoints.py`, which already read the paths from the controllers, also reads the request and response types from the Java sources and follows them to their fields, the way Jackson names them. The `contract` step stays a Python diff without a build.
- springdoc, which every service already has for the Swagger page of the local profile, writes an OpenAPI document. It needs a running application context, which needs PostgreSQL, so the `contract` step would need Gradle and Docker, and the OpenAPI document is JSON that would have to be turned into something a person reads.

## Decision

The first option. For every endpoint, the file has its query parameters with their types and whether they are required, and its request and response bodies with every field as a path, such as `members[].name`, and a type from a short list that the file explains: `string`, `boolean`, `int32`, `int64`, `decimal`, `instant`, `one of A, B`, `object` and `list of T`. Fields are sorted by name, so moving a field in the code changes nothing.

The script follows records, Lombok classes with `@Getter`, `@Data` or `@Value`, public getters, enums, nested types and the types of `libs/common`, and names a Lombok `boolean isX` field `x`, the way Jackson writes it. It stops with an error instead of guessing when it meets a type it cannot resolve, a parameter that is not a path variable, a header, a query parameter or the body, an interface, a generic type, a class that extends another, or a name that starts with two capitals.

## What we gave up

- The file does not say which fields may be missing or null, what a missing primitive field defaults to, the status codes, the error bodies, or the headers, such as the ones the gateway sets.
- The script reads the source, not the running application, so a Jackson setting or annotation it does not know about would make the file wrong without an error. Today no request or response type carries a Jackson annotation.

## When to decide again

When a request or response type needs a Jackson annotation, a custom serializer or a shape the script stops on, or when the new backend needs the status codes and error bodies in the contract.

## Links

- Issues [#321](https://github.com/chrysaor/JayPay/issues/321), [#325](https://github.com/chrysaor/JayPay/issues/325)
