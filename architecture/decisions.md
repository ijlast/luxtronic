# Architecture Decisions

This document captures architectural decisions made during the evolution of the Luxtronik Bridge project.

---

# ADR-0001: Architecture as Code

**Status:** Accepted

## Decision

Use Structurizr DSL as the primary architecture modelling language.

## Rationale

- Architecture can be version controlled alongside source code.
- Diagrams can be generated from the model.
- Supports System Context, Container and future Deployment views.
- Provides machine-readable context for GitHub Copilot and future Spec-Driven Development (SDD) workflows.

## Consequences

- Structurizr DSL becomes the architecture source of truth.
- Diagrams should be generated from the model rather than manually maintained.
- Architecture documentation should remain close to the implementation.

---

# ADR-0002: API-First Architecture

**Status:** Accepted

## Decision

The Luxtronik Bridge exposes REST APIs as its primary external contract.

## Rationale

- Swagger/OpenAPI provides discoverability and testing capabilities.
- REST APIs can be used by Postman, future UIs and automation platforms.
- The API remains useful independently of Home Assistant.
- Direct access to the application is valuable for diagnostics and administration.

## Consequences

- New integrations should consider the REST API as the primary integration boundary.
- Direct protocol communication remains internal to the Bridge.
- API compatibility should be treated as an architectural concern.

---

# ADR-0003: Platform-Independent Core

**Status:** Accepted

## Decision

The Luxtronik Bridge remains independent of any specific home automation platform.

## Rationale

- The project originally integrated with Fibaro HC2.
- The project now integrates with Home Assistant.
- Future integrations should remain possible without modifying core protocol functionality.

## Consequences

- Home automation functionality should be implemented as adapters.
- Platform-specific concepts should be isolated where practical.
- The Luxtronik protocol implementation should remain reusable.

---

# ADR-0004: Aggregated Status Responses

**Status:** Accepted

## Decision

The system returns aggregated JSON responses containing heat pump status information.

## Rationale

- Minimises communication with the Luxtronik Controller.
- Reduces protocol traffic and response latency.
- Provides both machine-readable and human-readable values.
- Simplifies consumption by integrations and monitoring systems.

## Consequences

- Clients should prefer aggregate endpoints such as `/calculations`.
- Fine-grained polling should be avoided where possible.
- Response payloads should remain stable and well documented.

---

# ADR-0005: Introduce Service Layer

**Status:** Proposed

## Decision

Introduce a dedicated service layer between REST controllers and protocol communication.

## Current Architecture

```text
HAOS Adapter
      |
      v
HeatPumpController
      |
      v
Protocol Layer
```

## Target Architecture

```text
HAOS Adapter
      |
      v
Service Layer
      ^
      |
REST API
      |
      v
Protocol Layer
```

## Rationale

- Reduce controller responsibilities.
- Improve separation of concerns.
- Allow Home Assistant integrations to depend on services rather than controllers.
- Create clearer boundaries for future development and testing.
- Better align the implementation with the intended architecture.

## Consequences

- Business logic will move from controllers into services.
- Controllers will become thin API adapters.
- HAOS components should eventually depend upon services rather than controller implementations.

## Status

Future architecture objective. Not yet implemented.