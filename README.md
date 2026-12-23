<p align="center">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="https://phoenix-mesh.github.io/brand/mark-for-dark.svg">
    <img src="https://phoenix-mesh.github.io/brand/mark-for-light.svg" alt="Phoenix" width="64">
  </picture>
</p>

<h1 align="center">Phoenix Android Agent</h1>

<p align="center">
  Turns an Android phone or tablet, old or new, into a node of a <a href="https://github.com/Phoenix-Mesh/phoenix">Phoenix</a> edge cluster.
</p>

<p align="center">
  <a href="https://github.com/Phoenix-Mesh/phoenix-android-agent/actions/workflows/ci.yml"><img src="https://github.com/Phoenix-Mesh/phoenix-android-agent/actions/workflows/ci.yml/badge.svg" alt="CI"></a>
  <a href="https://github.com/Phoenix-Mesh/phoenix-android-agent/releases/latest"><img src="https://img.shields.io/github/v/release/Phoenix-Mesh/phoenix-android-agent" alt="Latest release"></a>
  <img src="https://img.shields.io/badge/Android-5.0%2B%20(API%2021)-3ddc84" alt="Android 5.0+">
  <a href="LICENSE"><img src="https://img.shields.io/badge/license-Apache--2.0-blue" alt="License: Apache-2.0"></a>
  <a href="https://phoenix-mesh.github.io/guides/android-agent/"><img src="https://img.shields.io/badge/docs-phoenix--mesh.github.io-e8581f" alt="Documentation"></a>
</p>

---

The app registers the device with Phoenix Core, reports its resources every five seconds, and
runs the tasks Core sends it. Placement, health, timeouts and retries are decided by Core; the
agent reports and executes.

- **Runs on Android 5.0 (API 21) and later**, validated on an Android 5.1 tablet and an
  Android 17 phone. Dependency updates are held back where they would raise the minimum.
- **MQTT/TLS** (recommended): one outbound TLS connection to the broker, host-name verification
  against a CA you pick in the app, and a broker account per device. It works behind NAT.
- **HTTP pull (v0.2)**: the original transport, for trusted networks.
- **Secrets stay private**: the broker password and enrollment token live in app-private storage
  and are excluded from backups and device transfers.

**Documentation: [Connect an Android device](https://phoenix-mesh.github.io/guides/android-agent/)**
· [See it running](https://phoenix-mesh.github.io/start/see-it-running/)
· [Error messages](https://phoenix-mesh.github.io/troubleshooting/error-messages/#android-and-linux-agents)

## Quick start

With USB debugging on and the device connected:

```bash
git clone https://github.com/Phoenix-Mesh/phoenix-android-agent.git
cd phoenix-android-agent
./gradlew installDebug
```

Or open the project in Android Studio and press **Run**. Then, in the app:

1. Select **MQTT/TLS** and note the **device id**. It is also the device's broker user name.
2. On the control node, create its broker account with Core's
   [`add-device.sh`](https://github.com/Phoenix-Mesh/phoenix/tree/main/deploy/mosquitto).
3. Enter the broker address (`ssl://<control node>:8883`), the broker password and the
   enrollment token, and choose the broker's `ca.pem`.
4. Tap **Connect to Phoenix**. The app shows **READY FOR TASKS**.

The [full guide](https://phoenix-mesh.github.io/guides/android-agent/) covers every step, the
fields of the app and what to do when the control node's address changes.

## Compatibility

| Agent | Phoenix Core | Transports |
| --- | --- | --- |
| v0.3.0 | v0.3.x | MQTT/TLS (protocol v1), HTTP pull |
| v0.3.0 | v0.2.0, v0.2.1 | HTTP pull |
| v0.2.1 | v0.2.0, v0.2.1 | HTTP pull |

## Validating a device

[docs/mqtt-tls-device-validation.md](docs/mqtt-tls-device-validation.md) is the runbook for
validating a device over MQTT/TLS: 14 scenarios, the commands to run, the events to expect, and
the evidence from the last validation.

## Building and contributing

The build provides its own JDK 25 and needs the Android SDK (compile SDK 37).

```bash
./gradlew testDebugUnitTest assembleDebug    # unit tests, then the debug APK
```

See [CONTRIBUTING.md](CONTRIBUTING.md) and the [CHANGELOG](CHANGELOG.md).

## Related repositories

- [Phoenix Core](https://github.com/Phoenix-Mesh/phoenix): the orchestrator.
- [Phoenix Linux Agent](https://github.com/Phoenix-Mesh/phoenix-linux-agent): the Linux node agent.
- [Documentation site](https://github.com/Phoenix-Mesh/phoenix-mesh.github.io).

## License

This project is licensed under the [Apache License, Version 2.0](LICENSE).
