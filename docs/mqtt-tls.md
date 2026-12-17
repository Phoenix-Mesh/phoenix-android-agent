# Connecting the Android agent over MQTT/TLS

This guide now lives on the Phoenix documentation site, where it is kept up to date with the
broker setup, the IP-change procedure and troubleshooting:

- **[Connect an Android device](https://phoenix-mesh.github.io/guides/android-agent/)**: the
  step-by-step setup.
- [Android app reference](https://phoenix-mesh.github.io/reference/android-app/): every field
  and state of the app.
- [My IP address changed](https://phoenix-mesh.github.io/guides/ip-change/): only the broker
  address changes on the device.
- [Error messages](https://phoenix-mesh.github.io/troubleshooting/error-messages/#android-and-linux-agents):
  what each event in the app means.

In short: select **MQTT/TLS**, create a broker account named after the device id shown in the
app, enter `ssl://<control node>:8883`, the broker password and the enrollment token, choose
the broker's `ca.pem`, and tap **Connect to Phoenix**.
