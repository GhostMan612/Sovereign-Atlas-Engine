# Issue #9 — Physical BLE + USB radio verification (laptop spec)

- Repo: GhostMan612/Sovereign-Atlas-Engine, main `ec1b005`
- Issue: [#9 — fix(mesh): implement genuine Meshtastic ToRadio/FromRadio envelopes for BLE and USB](https://github.com/GhostMan612/Sovereign-Atlas-Engine/issues/9) — OPEN
- Status: code landed in `ea9f03d` (14 Nov 2026, genuine Meshtastic v2.8.2 ToRadio/FromRadio envelopes for BLE and USB). What remains is PHYSICAL verification — it cannot be done from the VM. This spec is the work order for Glenn / a local model with hardware.
- Constraint: issue #16 (Meshtastic protobuf licensing) is LEGAL — note it only, never touch it as part of this verification. This spec changes no licensing position.

## What the issue says (verbatim substance)

Both hardware adapters used to forward `MeshPacket.payload` as if it were a complete Meshtastic radio message. USB `transmitPacket` wrapped only payload bytes with `MeshtasticFrameCodec.encodeFrame`; BLE `transmitPacket` wrote only payload to the `ToRadio` characteristic. On receive, each adapter constructed a packet with `from` derived from **local** device/Bluetooth identity, `to=0xFFFFFFFFL`, and `portNum=PORTNUM_ATAK_PLUGIN` regardless of actual wire content. Radio hardware metadata was guessed as `915 MHz US`, firmware `2.3.x`, and a hash/device ID rather than read from radio status. Actual hardware malfunction was **not yet demonstrated** — these are observable implementation gaps.

## Complete implementation work order (from the issue)

1. Specify and implement the correct Meshtastic protobuf `ToRadio` / `FromRadio` and MeshPacket envelope contract against pinned official protocol artifacts, not inferred field names.
2. Encode/decode source, destination, app port, packet IDs, ACK flags and payload, preserving identity and message type across USB and BLE.
3. Obtain actual device `MyNodeInfo` / hardware information from radio responses; expose unknown data as unknown, not invented values.
4. Introduce a pure testable wire adapter shared by BLE and USB. Keep Android GATT and USB I/O in platform packages. Add BLE lifecycle, notification/MTU and USB partial-read tests.
5. Require explicit connection readiness after protocol handshake; distinguish `queued` from `radio accepted` and `peer delivered`.
6. Write an ADR for transport versioning, compatibility and modem failure behavior before any breaking protocol change.

Steps 1–6 are CODE — they landed (or are to be verified as landed) in `ea9f03d`. What this spec covers is the ACCEPTANCE half that needs hardware.

## Acceptance (from the issue)

- Simulated official ToRadio/FromRadio test vectors roundtrip IDs, port, destination and source on both transports (JVM-testable — verify in CI / host gate; no synthetic sender/firmware/frequency appears as measured fact).
- **Physical radios verify handshake and message delivery in a separate hardware matrix** ← this spec.
- Existing EMCON fail-closed policy remains intact.

## Source files (from the issue)

`AndroidBleRadioClient.kt`, `AndroidUsbSerialRadioClient.kt`, `MeshTransportSupervisor.kt`, `MeshtasticFrameCodec.kt` (under `apps/atlas-android/app/src/main/java/com/sovereignatlas/atlas/` — confirm exact paths with grep before working).

## Hardware matrix — the actual verification

Run on Glenn's laptop + Moto G (2025) with at least one physical Meshtastic radio (BLE-capable) and a USB-serial connection. Record device model, firmware version (read from the radio, not guessed), and radio for each run.

### BLE leg
1. Pair/connect to the radio over BLE; confirm the protocol handshake completes and connection readiness is explicit (not assumed).
2. Send a message via BLE: confirm the radio accepts it (`radio accepted`, distinct from `queued`) and a peer device receives it (`peer delivered`).
3. Receive a message over BLE: confirm `from` / `to` / `portNum` / packet ID match the sender's actual values — NOT local Bluetooth identity, NOT `to=0xFFFFFFFFL`, NOT `PORTNUM_ATAK_PLUGIN`.
4. Confirm `MyNodeInfo` / hardware info (frequency, firmware, device ID) is read from radio responses; anything unknown is shown as unknown, never invented.
5. Exercise BLE lifecycle + notification/MTU edge cases (disconnect/reconnect mid-transfer, MTU negotiation).

### USB leg
1. Connect over USB serial; confirm the protocol handshake completes and connection readiness is explicit.
2. Send a message via USB: confirm `radio accepted` vs `queued` vs `peer delivered` states.
3. Receive over USB: confirm source/destination/port/packet-ID fidelity as in the BLE leg.
4. Exercise partial reads (fragmented USB frames reassemble correctly; no truncated packet is treated as complete).

### Negative / policy checks
- EMCON fail-closed policy still intact (no transmission while EMCON is engaged).
- No synthetic sender, firmware version, or frequency appears anywhere as measured fact.

## Host gate (laptop)

No Java/Android SDK on the VM — the unit suites run on Glenn's laptop. Per `~/workspace/custom-skills/android_gradle_host_gate/SKILL.md`: set `JAVA_HOME` and `ANDROID_HOME` in every new PowerShell terminal (verify `JAVA_HOME` points at a path that exists on the laptop first), then run `.\gradlew.bat` from the project folder. The exact gate command mirrors CI (unit suites + distribution-gate test); confirm Glenn's actual SDK/JDK paths on the machine — none are invented here. Run the gate before and after any code change this verification forces; report pass counts per suite.

## What "done" looks like

- [ ] Simulated ToRadio/FromRadio vectors roundtrip IDs/port/destination/source on BOTH transports (CI green).
- [ ] BLE leg: handshake + send + receive verified on physical radio, with real `from`/`to`/`portNum`/packet-ID fidelity and real `MyNodeInfo`.
- [ ] USB leg: same, including partial-read reassembly.
- [ ] EMCON fail-closed verified intact.
- [ ] Results recorded in the issue (#9) as a comment with hardware model/firmware/date; issue closed only when the matrix passes.
- [ ] Any code defect the matrix finds is filed as a follow-up fix PR (draft), not silently patched in the verification run.

## Blocked on

- Physical Meshtastic radio hardware + Moto G + laptop. Nothing in this spec can run on the VM.
- Issue #16 (licensing) is independent — it blocks DISTRIBUTION, not this verification.
