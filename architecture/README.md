# Architecture

This directory contains the architecture model for the Luxtronik Bridge project.

## Goals

- Provide context for developers.
- Provide context for GitHub Copilot and other AI-assisted development tools.
- Support Spec-Driven Development (SDD).
- Capture key architectural decisions.
- Serve as the architectural source of truth for the project.
- Keep architecture documentation close to the implementation.
- Enable future generation of architecture documentation and reports.

## Principles

- Document the current architecture accurately.
- Distinguish between current implementation and future architectural goals.
- Prefer lightweight architecture artifacts that are easy to maintain.
- Use Structurizr DSL as the architecture source of truth.
- Generate diagrams and documentation from the architecture model where practical.
- Prefer architecture-as-code over manually maintained diagrams.

## Current Architecture

The project currently consists of:

- A Spring Boot REST API exposing heat pump monitoring and control functionality.
- A protocol layer responsible for communication with the Luxtronik Controller.
- A Home Assistant adapter that publishes heat pump information via MQTT.
- An embedded Luxtronik Controller integrated into an Alpha Innotec heat pump.

The current implementation includes:

- `github.ijl.luxtronik2`
  - REST API
  - Protocol communication
  - Parameter conversion and mapping
  - Heat pump integration

- `github.ijl.haos`
  - Home Assistant integration
  - Polling services
  - MQTT publishing

See:

- `system-context.dsl`
- `container.dsl`

## Future Architecture Improvements

The following improvements have been identified during architecture review:

- Introduce a dedicated service layer.
- Move heat pump business logic from `HeatPumpController` into services.
- Reduce controller responsibilities to REST API concerns.
- Allow Home Assistant integrations to depend on services rather than controllers.
- Further separate protocol communication from application logic.
- Continue improving support for Spec-Driven Development.

These items represent target architecture objectives and may not yet be implemented.

## Decision Records

Architecture Decision Records (ADRs) are stored under:

```text
architecture/decisions/
```

and capture significant architectural changes together with their rationale.

## Terminology

- **Luxtronik Bridge** refers to this Spring Boot application.
- **Luxtronik Controller** refers to the embedded controller integrated into the Alpha Innotec heat pump.
- The project communicates with the Luxtronik Controller using its proprietary protocol.
- Historic references to "luxtronic" exist in package names and repository history and should be interpreted as "Luxtronik".