# Changelog

All notable changes to the Phoenix Android Agent. Versions follow [Semantic Versioning](https://semver.org/);
while the major version is 0, minor versions may change the node-agent protocol.
Automated dependency updates are not listed.

## [Unreleased]

### Fixed

- The agent can connect on Android 17 (API 37) and later. Android now blocks local network
  traffic until the user allows it, which showed up as "Broker not reachable". The app declares
  `ACCESS_LOCAL_NETWORK` and asks for it on the first connect, over HTTP and MQTT/TLS. Android 5.0
  to 16 behave as before, without a prompt.
- A task the broker kept for this device while it was away, sent by an earlier Phoenix Core
  process, is no longer acknowledged or run when the agent reconnects. Tasks carry the sending
  Core's `coreInstanceId` ([Phoenix Core #76](https://github.com/Phoenix-Mesh/phoenix/issues/76)); the agent drops a task from another
  Core process and remembers its attempt as cancelled, so a redelivery is dropped too. A task
  that arrives before a registration answer is now held until the answer says which Core the
  agent registered with. Tasks without the field (older Core) run as before.

### Changed

- The README is a fuller overview with a quick start and a compatibility table. The MQTT/TLS
  setup guide moved to the documentation site, https://phoenix-mesh.github.io/guides/android-agent/;
  `docs/mqtt-tls.md` now points there.
- `docs/mqtt-tls-device-validation.md`: step-by-step procedures, with the evidence each one
  leaves, for the four authentication rejections, identity on reconnect (also across an app
  restart), a duplicate task and a replayed result, and multi-node scheduling with the Linux
  agent (scenario 14); Core's event log as evidence; how to measure heartbeats with the screen
  off and duplicate suppression across an app restart; what the stale-task fix logs; the 60 s
  recovery window; Core's broker password kept off the command line.

### Validated

- All 14 scenarios of `docs/mqtt-tls-device-validation.md` on a Samsung SM-T285M tablet
  (Android 5.1.1) and a Samsung Galaxy S23+ (Android 17), against Phoenix Core 0.3.0 and
  Mosquitto 2.1.2 over TLS, with a Linux node as the second node. The evidence tables, one per
  device, are in the runbook; raw data in phoenix-research (runs `2026-12-23-validation-01` to
  `-04`).

## [0.3.0] - 2026-10-28

MQTT/TLS node-agent transport ([Phoenix Core #17](https://github.com/Phoenix-Mesh/phoenix/issues/17)).
The HTTP pull transport is unchanged.

### Validated

- Over MQTT/TLS on two physical devices, a legacy tablet (Android 5.1) and a current
  phone, with the real Core and broker
  ([Phoenix Core #23](https://github.com/Phoenix-Mesh/phoenix/issues/23)).

### Added

- MQTT/TLS transport on Eclipse Paho 1.2.5 (#3), implementing the Phoenix MQTT node-agent
  protocol, version 1: registration, a heartbeat every 5 s, task acknowledgement, results
  that echo the attempt id, re-registration when Core asks, and automatic reconnection.
- TLS 1.2+ with host name verification against a CA chosen in the app or the platform
  store. Plain TCP is refused unless the broker is on the phone itself.
- Broker password and Core enrollment token kept in app-private storage and excluded from
  backups and device transfers.
- Connection events that name the cause: refused credentials, untrusted broker
  certificate, certificate host name mismatch, rejected enrollment, unreachable broker.
- Documentation: [connecting over MQTT/TLS](docs/mqtt-tls.md) and the
  [device validation runbook](docs/mqtt-tls-device-validation.md).

### Changed

- App version 0.3.0 (version code 4).

## [0.2.1] - 2026-10-20

### Added

- Attempt-id fencing: the agent announces the `attempt-id` feature and echoes the attempt
  id in its results.

### Fixed

- Recovers when Phoenix Core restarts, and reports an execution failure to Core instead of
  leaving Core to wait out the execution timeout (#2).

### Changed

- App version aligned with the release tags.

## [0.2.0] - 2026-10-10

First release: the Android node agent over the HTTP pull transport. It registers the
device with Phoenix Core, sends heartbeats with device telemetry, polls for work, runs
`Monte-Carlo-Pi` tasks and reports the results.

[Unreleased]: https://github.com/Phoenix-Mesh/phoenix-android-agent/compare/v0.3.0...HEAD
[0.3.0]: https://github.com/Phoenix-Mesh/phoenix-android-agent/compare/v0.2.1...v0.3.0
[0.2.1]: https://github.com/Phoenix-Mesh/phoenix-android-agent/compare/v0.2.0...v0.2.1
[0.2.0]: https://github.com/Phoenix-Mesh/phoenix-android-agent/releases/tag/v0.2.0
