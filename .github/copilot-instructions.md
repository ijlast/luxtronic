# Copilot Instructions

## Technology

- Java 25 (LTS)
- Spring Boot 4.1
- Gradle 9.x
- Home Assistant
- MQTT
- OpenAPI / Swagger

## Architecture

The source of truth for architecture is:

```text
architecture/
```

Before making architectural changes review:

- architecture/model.dsl
- architecture/decisions.md
- architecture/README.md

## Development Rules

- Always use the Gradle wrapper.
- Preserve compatibility with Java 25.
- Prefer extending existing patterns over introducing new ones.
- Reuse existing FormatConverter implementations where possible.
- Add or update tests when modifying behaviour.
- Update architecture documentation when making architectural changes.

## Current Architecture Constraints

- HeatPumpController currently contains orchestration and protocol coordination logic.
- The project currently does not contain a dedicated service layer.
- Do not introduce Home Assistant specific behaviour into protocol components.

## Task-Specific Guidance

- For Luxtronik II protocol communication, v1.6.1 mappings, framing, or value conversion, use `.github/skills/luxtronik-ii-protocol/SKILL.md`.
- Keep device/protocol details in that skill; keep system boundaries and decisions in `architecture/`.

## Future Direction

The intended architecture is:

REST API → Service Layer → Protocol Layer

Avoid increasing controller responsibilities where practical.

## Terminology

- Luxtronik Bridge = this application
- Luxtronik Controller = controller embedded in the heat pump
- Historic references to "luxtronic" are legacy naming
