---
name: luxtronik-ii-protocol
description: Use when working on Luxtronik II protocol communication, the v1.6.1 calculation or parameter mappings, wire framing, or protocol value conversion in this repository.
---

# Luxtronik II Protocol

Use this skill for protocol-specific work in the Luxtronik Bridge. Keep this
device and protocol knowledge separate from the repository's general
architecture and development rules in `.github/copilot-instructions.md`.

## Supported scope

- The repository's mappings under `config/v161` target the Luxtronik II legacy
  Java Webinterface protocol for v1.6.1 firmware. Do not assume the mappings
  cover every Luxtronik firmware, controller, heat pump, or installed option.
- The legacy protocol is still used by later controller software, but
  compatibility of individual indices and their meanings can vary.
- The README's protocol section provides user-facing compatibility notes.
  The protocol reference documents are the authoritative sources for protocol
  behavior and mappings; repository code is derived from those sources and
  implements them. Use the code to understand current behavior, not to
  override or redefine what the documents specify.

## Implementation map

- `HeatPumpSocketWrapper` owns the TCP socket and reads/writes big-endian
  32-bit integers. It serializes requests, enables TCP keepalive, applies
  connect/read timeouts, validates response framing and closes/reconnects on
  transport or integrity failures.
- `HeatPumpController` coordinates protocol requests, maps returned indices,
  and exposes the REST endpoints. It currently performs both API orchestration
  and protocol coordination; follow architecture guidance before changing
  boundaries.
- `config/v161/Calculations` and `config/v161/Parameters` define known indices
  and select a converter for each value.
- `config/v161/EnumIndex` and `EnumConstantsMap` provide index-to-enum lookup.
- `format/FormatConverter` and its implementations convert between protocol
  integers and application-facing values. Reuse these converters and patterns.
- `ServiceProperties` and `src/main/resources/application.yml` define the
  controller address, port, and writable temperature bounds.

## Current wire behavior

- The configured TCP port defaults to `8888`. The README notes `8889` as usual
  and `8888` for older Luxtronik 2 modules with software below 1.76. Do not
  change the default or infer a device's port without checking the target
  controller and existing configuration.
- Reading parameters sends command `3003` with a zero argument. Reading
  calculations sends command `3004` with a zero argument. The response includes
  the command and item count; calculation reads also include a status integer.
- The `3004` status integer is read, but the available protocol reference does
  not define a success value. Do not assign semantics to it without a
  supporting reference.
- The controller skips the first ten integer slots when mapping calculations;
  the first declared calculation is index `10`. Parameter indices are defined
  in the `Parameters` enum.
- Writing a parameter sends command `3002`, the parameter index, and the
  converted value; the current controller then reads two response integers.
- Temperature converters represent values in tenths of a degree: output is
  divided by ten and writable Celsius input is multiplied by ten. Writable
  bounds come from `ServiceProperties`.
- Unknown indices are retained under their numeric index and use
  `OneToOneConverter`; do not assign meaning to undocumented values.
- Calculation responses must include the complete current mapping through its
  highest index and a non-empty printable-ASCII software-version string from
  indices 81–90. Parameter responses must include all currently mapped
  parameter indices.
- A `3002` write is followed by a `3003` read of the written parameter. The
  bridge retries read-back verification three times before returning an
  explicit failure.

Use the reference documents to establish protocol behavior when changing
mappings or protocol handling, then update the implementation to match. If
code and a reference appear to disagree, verify the relevant document, firmware
scope, and implementation before changing anything; do not silently treat the
existing code as authoritative.

Connection recovery retries failed transactions with exponential backoff,
starting at one second and capped at five minutes. If communication cannot be
restored within one hour, the process exits so the container supervisor can
restart it. Do not retry only a partial read; reconnect and replay the complete
request.

## References

- [LoxWiki: Java Webinterface protocol](https://loxwiki.atlassian.net/wiki/spaces/LOX/pages/1533935933/Java+Webinterface)
  is the primary protocol reference for the legacy protocol, including command
  numbers, framing, calculation indices, and value conversions.
- [coolchip/luxtronik2](https://github.com/coolchip/luxtronik2) is a useful
  comparison for Luxtronik 2.0, but is not the primary source for this
  repository's v1.6.1 mappings.
- [Alpha-Innotec controller documentation (PDF)](https://www.alpha-innotec.cz/wp-content/uploads/2019/03/controller.pdf)
- [AIT Group documentation (PDF)](https://mw.ait-group.net/files/docs/EN/A0220/83055400.pdf)

Use the applicable reference documents as the golden sources for mappings and
protocol semantics. The code is the derived implementation; keep it aligned
with the documented protocol and record unresolved ambiguities rather than
guessing.

## Change guidance

- Keep hardware protocol behavior in protocol-related code, not in Home
  Assistant or MQTT adapters.
- Extend version-specific mappings under `config/v{version}` only when there is
  evidence for the target protocol/firmware. Avoid treating a different
  Luxtronik generation's mappings as interchangeable.
- Add or update focused tests for changed parsing, indexing, framing, or
  conversions, and run them with the Gradle wrapper.
- Keep user-facing compatibility notes in `README.md`; keep application
  boundaries and architectural decisions in `architecture/`.
