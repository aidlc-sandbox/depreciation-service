# depreciation-service

A Quarkus microservice of Northwind Lending, created from the Devkit's service template
(TEC-006). Keep the structure, plugins and configuration of the template; record any deviation
here, with its reason.

## Build

```sh
./mvnw verify
```

One command on a clean checkout, with a container runtime and nothing else (DEL-004). It needs
the Devkit libraries `error-model` and `event-envelope` in the local Maven repository: install
them from the Reference repository with `./mvnw install` in each library's folder.

`verify` runs, in order:

1. the formatter check (COD-001); `./mvnw spotless:apply` fixes the code;
2. the unit tests (`*Test`) and the integration tests (`*IT`, `@QuarkusTest`), with PostgreSQL
   and Kafka started by Quarkus Dev Services (TEC-012, DEL-006);
3. among them, `LayerArchitectureTest`, the layer rules of COD-002 (ArchUnit), and
   `OpenApiContractIT`, which checks that every operation `/q/openapi` offers is an operation of
   `src/main/contracts/openapi.yaml`, with the same path, method, `operationId` and response
   codes (INT-001). An operation of the Contract that no story has implemented yet is not
   served, and that is not a failure;
4. JaCoCo: line coverage of the whole module of at least 80 %, or the build fails (DEL-007).

## Layout

| Path | Holds |
| --- | --- |
| `src/main/java/.../domain` | aggregates, value objects, domain events, repository interfaces; the JDK only |
| `src/main/java/.../application` | one use case per command or query, and the ports to other systems |
| `src/main/java/.../adapters` | `rest`, `messaging`, `persistence` and `client`, implementing the ports |
| `src/main/contracts/` | the approved Contract: `openapi.yaml` and `asyncapi.yaml` |
| `src/main/resources/db/migration/` | Flyway migrations (TEC-008) |
| `deploy/` | the kustomize base and the `dev`, `test` and `prod` overlays (DEL-010) |

The `Example` classes, their table, topic and operations show each layer at work. Replace them
with the service's own and keep their tests' patterns: an error is a `DomainException` with a
stable code, answered through `error-model` (a `NotFoundException` as 404, an
`InvalidValueException` as 400 naming its field); an event is sent in the envelope of
`event-envelope`, keyed by its aggregate's identifier.

A service created by provisioning starts without the `Example` classes, tests, migration, topic
and Contract (`rename.ts --without-example`), with its own approved Contract in
`src/main/contracts/`. The example stays in the Devkit as the pattern to follow.

## Additions to the template

No deviation from the template's structure, plugins or configuration. The service adds Quarkus
extensions that the Standards ask for: `quarkus-smallrye-jwt` (SEC-001 to SEC-003),
`quarkus-hibernate-validator` (SEC-007), `quarkus-rest-client-jackson` and
`quarkus-smallrye-fault-tolerance` (INT-008, TEC-005), and `quarkus-scheduler`, which runs the
relay that publishes the outbox table to Kafka (DEP-AD-006).

Configuration read from the environment (DEL-012): `JWT_ISSUER` and `JWT_PUBLIC_KEY_LOCATION`
(required in production), `FISCAL_CALENDAR_URL`, `ASSET_REGISTER_URL`, `LEDGER_POSTINGS_URL`, and the secrets
`DEPRECIATION_FISCAL_CALENDAR_TOKEN`, `DEPRECIATION_ASSET_REGISTER_TOKEN` and `DEPRECIATION_LEDGER_POSTINGS_TOKEN`.

## Not in this build (sandbox)

Static analysis (DEL-008), dependency vulnerability scanning (SEC-012), the container image
(DEL-009) and coverage of changed code only (DEL-007) are not part of the build. See the
Devkit's description in the Reference repository.
