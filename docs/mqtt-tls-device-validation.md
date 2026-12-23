# Device validation: Android node-agent over MQTT/TLS (Phoenix issue #23)

This runbook validates the Android agent end to end on **physical devices**
against the **real Phoenix Core** and a **real Mosquitto broker** over TLS.
It covers the 14 scenarios of the test matrix (the same as the
[Linux agent's](https://github.com/Phoenix-Mesh/phoenix-linux-agent/blob/main/docs/mqtt-tls-validation.md))
and says what evidence to record for the PR.

The scenarios were rehearsed beforehand with the real Core, the shipped
broker configuration and the agent's own classes on a JVM, and the expected
lines below are taken from that run and from the Linux agent's validation.
The device runs are what count.

## Setup

Run every scenario on **each** device, an old one and a current one, and fill
one evidence table per device. The last results are under [Evidence](#evidence).
Each device's pass is one run in phoenix-research's record, with its own run
id and its own folder of evidence.

**Versions.** Core with the stale-task fix (phoenix #77 or later), so tasks
carry `coreInstanceId`, and this agent with its counterpart (#23 or later).
With an older Core the agent still works, but the lines in
[Also observed](#also-observed-not-in-the-matrix) differ.

**Control node** (laptop or server on the same LAN as the devices):

1. Mosquitto from Phoenix Core's `deploy/mosquitto` (TLS listener on 8883,
   loopback listener for Core on 1883, shipped ACL, `allow_anonymous false`,
   `persistent_client_expiration 1h`). Certificates must include the IP the
   devices use; see [mqtt-tls.md](mqtt-tls.md).
2. Phoenix Core (from `./gradlew installDist`) with MQTT, an enrollment token
   and the event log on, inside `script` so the console is recorded too:

   ```bash
   RUN=$(date +%F)-validation-01                # run id in phoenix-research's record;
                                                # use the next free number of the day
   EV=~/phoenix-runs/$RUN && mkdir -p "$EV"
   script -f "$EV/core-session.log"             # then, inside it:
   env JAVA_OPTS="-Dphoenix.advertiseAddress=192.168.1.39 \
     -Dphoenix.mqtt.url=tcp://127.0.0.1:1883 \
     -Dphoenix.mqtt.username=phoenix-core \
     -Dphoenix.mqtt.passwordFile=$HOME/.phoenix/core-broker-password \
     -Dphoenix.mqtt.enrollmentTokenFile=$HOME/.phoenix/enrollment-token \
     -Dphoenix.eventLog=$EV/events.jsonl \
     -Dphoenix.eventLog.heartbeatEvery=1" \
     ./build/install/phoenix/bin/phoenix
   ```

   `heartbeatEvery=1` records every heartbeat, which the screen-off
   measurement needs. Quit Core with `Q` at the end, so the event log ends
   with `log.closed`; then `exit` ends `script`. Start a **new run** (new
   `RUN`, new Core) for each device. The event log records every registration, node state
   change and attempt phase, with timestamps and attempt ids
   ([format](https://phoenix-mesh.github.io/reference/event-log/)).

**Device:** install this build, select **MQTT/TLS**, choose `ca.pem`, enter the
broker address, the device's broker password and the enrollment token
([mqtt-tls.md](mqtt-tls.md)). Keep **Validation hold** at `0` unless a step
says otherwise. On Android 17 and later the first connect asks for access to
nearby devices: allow it, or the broker is unreachable. With USB debugging on, `adb` records the device and its
screen:

```bash
adb devices -l                                  # one device attached
shot() { adb exec-out screencap -p > "$EV/$1.png"; }   # shot 03-registered
```

The app's **EVENTS** panel is the agent's log: take a `shot` after each
scenario, scrolled so the lines named below are visible.

The broker commands below run as Core's account. Put its options in the files
the Mosquitto clients read by default, once, so that the password is not on
any command line, where `ps` and `pgrep -af` show it:

```bash
(umask 077; mkdir -p ~/.config
 printf -- '-h 127.0.0.1\n-p 1883\n-u phoenix-core\n-P %s\n' \
   "$(cat ~/.phoenix/core-broker-password)" \
   | tee ~/.config/mosquitto_sub > ~/.config/mosquitto_pub)
```

Useful on the control node (replace the device id):

```bash
DEV=android-7fbacc0c-…                          # shown in the app
watch_device() { mosquitto_sub -t "phoenix/v1/nodes/$DEV/#" -v; }
watch_device | tee "$EV/broker-messages.log"
journalctl -u mosquitto -f -o short-iso | tee "$EV/broker.log"   # second terminal
```

`watch_device` shows every message to and from the device. Session tokens in
it must not go into the PR or the research record (see
[Collecting the evidence](#collecting-the-evidence)).

### Reading the event log

```bash
E=$EV/events.jsonl
jq -c 'select(.type=="node.registered") | {ts, node, name, reconnect}' $E
jq -c 'select(.type=="node.state") | {ts, node, from, to, cause, silentMs}' $E
jq -c 'select(.task=="task-003") | {seq, type, attempt, attemptId, node, outcome, reason}' $E
```

## Scenarios

Record the outcome of each step in the [evidence table](#evidence).

### 1. MQTT/TLS connection

Tap **Connect to Phoenix**.

- App: `Connecting to ssl://<ip>:8883 as android-… (TLS)...` then
  `Connected to the broker.`
- Broker log: `New client connected from <device ip>:<port> as android-… (p4, c0, k30, u'android-…').`
  (`c0`: persistent session; `u'…'`: the broker user is the device id.)

### 2. Authentication: an unauthorized connection is rejected

Run this **first, against a freshly started Core**, before the device has
ever registered with it: then "no node was created" is visible both in the
console and in the event log. Four separate rejections; before each, note the
time (`date -u +%T`), and after each take a `shot` of the app, then restore
the correct setting.

| Case | Prepare | In the app |
| --- | --- | --- |
| a. wrong broker password | — | Type any other password, **Connect to Phoenix** |
| b. a CA that did not sign the broker certificate | `openssl req -x509 -newkey rsa:2048 -nodes -days 1 -subj /CN=not-phoenix-ca -keyout /tmp/other-ca.key -out /tmp/other-ca.pem` then `adb push /tmp/other-ca.pem /sdcard/Download/other-ca.pem` | Choose `other-ca.pem` as the CA, **Connect to Phoenix** |
| c. an address not in the certificate | List the names in the broker certificate: `openssl s_client -connect 192.168.1.39:8883 -CAfile ~/.phoenix/ca.pem </dev/null 2>/dev/null \| openssl x509 -noout -ext subjectAltName`. If `127.0.0.1` is not listed, forward it over USB: `adb reverse tcp:8883 tcp:8883` | Broker address `127.0.0.1`, **Connect to Phoenix**. Afterwards `adb reverse --remove tcp:8883` |
| d. wrong enrollment token | `openssl rand -hex 24` | Paste that as the token, **Connect to Phoenix** |

Expected, per case:

| Case | App | Broker log (`broker.log`) | Core |
| --- | --- | --- | --- |
| a | `Could not connect to the broker: the broker refused this device's user name or password` | `Client android-… disconnected: not authorised.` | nothing |
| b | `… TLS failed: the broker certificate is not trusted (check the CA certificate)` | an OpenSSL error from the handshake; no `New client connected … android-…` | nothing |
| c | `… the broker certificate does not match the host name in ssl://127.0.0.1:8883` | a handshake error; no `New client connected … android-…` | nothing |
| d | `Phoenix Core refused the registration: enrollment_rejected` | `New client connected … as android-… (… u'android-…')`: the broker accepted the device, Core refused it | `[MQTT] Rejected registration from android-… refused: enrollment_rejected` |

Without USB, use any other name that reaches the control node and is not
listed: `<control node ip>.nip.io` resolves to that address through public DNS.
An address nothing listens on fails with `No route to host` instead, which
does not test the certificate.

After all four, show that Core created **no** node: the **NODES** panel has
no entry for the device (screenshot), and
`jq -c 'select(.type=="node.registered")' $E` prints nothing.

### 3. Registration: one stable Phoenix node is created

- App: `Registered with Phoenix.` and `Phoenix node id <nodeId> (device
  android-…, …)`; the device card shows both ids.
- Core: `[MQTT] Device registered: <manufacturer-model> nodeId=<nodeId> (ANDROID, android)`.
- Core console: exactly **one** entry for the device.

### 4. Telemetry reaches Phoenix

Core console node panel: the device with its real core count, memory and
available RAM; CPU shown as unknown (`-1`, Android does not expose it), energy
`6.0`, latency = the registration round trip. `watch_device` shows
`up/heartbeat` bodies every 5 s.

### 5. The node stays healthy while heartbeats arrive

Leave it connected for 2 minutes. Core keeps the node `ONLINE`, and no
`[NodeHealthMonitor]` line mentions it.

### 6, 7, 8. Task delivery, execution, correlation by taskId

Press **D** in the Core console three times.

- App, per task: `Received task task-00N, executing Monte-Carlo (samples=2000000, attempt 1, id …)...`
  then `Task task-00N done: Computed Monte-Carlo pi ~= 3.14… (…ms)`.
- Core: `[MQTT] Result received: task=task-00N status=SUCCESS from android-…`
  and `[TUI] task-00N -> SUCCESS on <device> | output=Computed Monte-Carlo pi ~= …`.
- `watch_device`: `down/task`, then `up/ack`, `up/started`, `up/result`, all with
  the same `taskId` and `attemptId`.

### 12, 13. Duplicate task, duplicate result

The claim: a task delivered twice runs **once**, and a result reported twice
completes the task **once**. Core's account may publish on every topic, so
both duplicates can be produced through the broker.

**12 and 13a: the same task delivered again.** Capture the next task as Core
sends it, let it complete, then deliver the captured copy again:

```bash
mosquitto_sub -t "phoenix/v1/nodes/$DEV/down/task" -C 1 -q 1 > /tmp/task.json &
# press D in the Core console, wait for SUCCESS, then:
jq -r '.taskId, .attemptId' /tmp/task.json      # note both
mosquitto_pub -t "phoenix/v1/nodes/$DEV/down/task" -q 1 -f /tmp/task.json
```

- App: `Duplicate delivery of task task-00N (attempt …): result sent again, not executed twice.`
  There is only **one** `Received task task-00N,` line (`shot 12-duplicate`).
- Core: `[MQTT] Dropping ack for task-00N: attempt … is not pending` and
  `[MQTT] Dropping result for task-00N: attempt … is not pending`. The task is
  completed once (one `[TUI] task-00N -> SUCCESS`).
- Core answers the duplicate ack with a cancellation,
  `[MQTT] Told android-… to drop attempt … of task-00N: Core is not waiting for it`,
  and the app logs
  `Phoenix Core cancelled task task-00N (attempt …, stale_attempt).` This is
  expected and harmless: the attempt is already done.

**13b: a result replayed on its own**, for example a late copy from the
network. Capture the next result as the app sends it, then publish it again:

```bash
mosquitto_sub -t "phoenix/v1/nodes/$DEV/up/result" -C 1 -q 1 > /tmp/result.json &
# press D and wait for SUCCESS, then:
mosquitto_pub -t "phoenix/v1/nodes/$DEV/up/result" -q 1 -f /tmp/result.json
```

Core: `[MQTT] Dropping result for task-00N: attempt … is not pending`. The
app logs nothing: the replay never reaches it.

Event log evidence for both, with the task id noted above:

```bash
T=task-00N
jq -c --arg t $T 'select(.task==$t) | {seq, type, attemptId, outcome}' $E
jq -s --arg t $T '[.[] | select(.task==$t) | .type] | group_by(.) | map({(.[0]): length}) | add' $E
```

Expected: `attempt.dispatched`, `attempt.acked`, `attempt.started`,
`attempt.finished` and `task.finished` **1 each**, all with the same
`attemptId`.

The files in `/tmp` hold a session token. Don't commit them.

### 9. Disconnect: the lifecycle follows the shared health policy

Do **a** (graceful), then repeat with **b** (realistic network loss).

- **a.** Tap **Disconnect**. App: `Agent stopped.`
- **b.** Turn on airplane mode while connected. App: `Broker connection lost: …; reconnecting...`

In both cases Core decides from heartbeats, not from the connection:

- `[NodeHealthMonitor] No heartbeat from <device> in ~2xs -> DEGRADED` (after 20 s)
- `[NodeHealthMonitor] No heartbeat from <device> in ~6xs -> OFFLINE` (after 60 s)
- `[MQTT] Device android-… disconnected from the broker` (from the status
  message or last will) is logged but changes **no** node state by itself.

### 10. Reconnect: the existing node identity is restored

The claim: after a disconnect or a network loss, the device comes back as
the **same** device and the **same** Phoenix node, and Core holds **one**
record for it. Note the device id and the **Phoenix node id** the app shows
after scenario 3 (`shot 10-before`).

| Variant | Do | App | Core console |
| --- | --- | --- | --- |
| a. after **9a** (Disconnect) | Wait until Core shows the node `OFFLINE` (just over 60 s), then **Connect to Phoenix** | `Registered with Phoenix.`, the **same** Phoenix node id | `[MQTT] Device android-… registered again as node <same nodeId>; new session`, then `[Registry] Node <nodeId> -> ONLINE` |
| b. after **9b** (airplane mode) | Wait until `OFFLINE`, then turn airplane mode off | `Reconnected to the broker.`; heartbeats resume, usually without a new registration | `[Registry] Node <nodeId> -> ONLINE` |
| c. after an app restart | Force-stop the app (Settings → Apps → Phoenix Agent → Force stop), open it, **Connect to Phoenix** | the **same** device id and Phoenix node id | `registered again as node <same nodeId>; new session` |

Take a `shot` after each, showing the device and node ids. Then:

```bash
# one registration in this Core run, however often the device came back:
jq -c 'select(.type=="node.registered") | {ts, node, name}' $E
# the same node id went OFFLINE and came back ONLINE because its heartbeats resumed:
jq -c 'select(.type=="node.state") | {ts, node, from, to, cause}' $E
```

Over MQTT, Core keeps the node of a device that registers again, so the event
log has exactly **one** `node.registered` for the device, and each return is a
`node.state` with `"to":"ONLINE","cause":"heartbeat-resumed"` for the same
`node`. The **NODES** panel shows one entry. Press **D**: the task's
`attempt.dispatched` names the same `node`.

### 11. Task interruption: the existing recovery path is invoked

1. Disconnect, set **Validation hold** to `30`, connect again. The app logs
   `Validation hold: every task waits 30 s before it runs.`
2. Press **D**. App: `Received task task-00N, …` then
   `Holding task task-00N for 30 s before executing (validation hold)...`
3. While it holds, **force-stop the app** (Settings → Apps → Phoenix Agent →
   Force stop). The task dies mid-execution, after `ack` and `started`.
4. Core, about 12 s after the start (`phoenix.taskTimeoutSeconds`):
   - `[Lifecycle] task-00N STARTED -> FAILED`
   - `[Recovery] Task task-00N failed on <device> reason=EXECUTION_TIMEOUT`
   - `[Recovery] Node <device> failed task task-00N -> DEGRADED`
   - with no other eligible node: `[Recovery] task-00N WAITING: no eligible alternative after 1 attempt(s)`
5. Within **60 s** of `WAITING`, open the app again (the hold is back at
   `0`) and connect. (After 60 s Core gives up:
   `[Recovery] task-00N gave up: no eligible node within 60s`, and
   `task.finished` has `"reason":"NO_ELIGIBLE_NODE"`.) Core re-places the
   pending task as **attempt 2**:
   - `[Lifecycle] task-00N ACCEPTED (attempt 2, …)` … `STARTED -> COMPLETED`
   - `[Recovery] task-00N recovered -> SUCCESS on <device>`
   - App: `Received task task-00N, … attempt 2 …` then `Task task-00N done: …`

   Right after connecting, the app may also log
   `Phoenix Core cancelled task task-00N (attempt …, execution_timeout).`: the
   cancellation of attempt 1, kept by the broker while the app was stopped.
   It is harmless.

The event log shows both attempts:

```bash
jq -c --arg t task-00N 'select(.task==$t) | {seq, type, attempt, attemptId, outcome, reason}' $E
```

With a second node registered (scenario 14), step 4 re-places the task on
that node instead. Either way the decision is Core's recovery manager, not
the device's.

Optional variant: keep the app open in step 3. At the timeout Core cancels the
attempt (`Phoenix Core cancelled task task-00N (…, execution_timeout).` then
`Task task-00N stopped: cancelled by Phoenix Core; no result sent.`). Set the
hold back to `0` before the retry reaches the device, or the retry times
out too.

### 14. Multi-node: Android and Linux together

Run the [Linux agent](https://github.com/Phoenix-Mesh/phoenix-linux-agent)
against the same Core (on the control node itself is fine), with the device
connected, then press **D** several times, one at a time.

- Core console: **two** nodes, `class=ANDROID` and `class=LINUX`, both
  `ONLINE`.
- Each task is placed by the same scheduler from both nodes' telemetry; the
  event log shows the choice:

  ```bash
  jq -c 'select(.type=="placement.decision") | {task, chosen, cost, candidates: [.candidates[] | {node, total: .cost.total}]}' $E
  ```

  Two candidates per decision, each with its cost; `chosen` is the cheaper.
  To see a task complete on each node, stop the Linux agent, wait until it is
  `OFFLINE`, dispatch one task, and start it again.
- Stopping one node takes only that node through `DEGRADED` and `OFFLINE`;
  the other stays `ONLINE`.

Take a `shot` of the app and a screenshot of Core's **NODES** panel with both
nodes.

## Also observed (not in the matrix)

Note these if they happen; none of them is a failure.

- **Core restarted:** `Phoenix Core is offline; waiting for it to return.`,
  then `Phoenix Core restarted; registering again.` and a new registration
  without touching the app. Core keeps its node registry in memory, so the
  restarted Core assigns a new node id.
- **Tasks from an earlier Core:** the broker keeps the device's session, so a
  task an earlier Core sent while the device was away can arrive when it
  connects. The app drops it:
  `Task task-00N (attempt …) was sent by an earlier Phoenix Core (instance …); dropped without running it.`
  A task that arrives before the registration answer waits for it:
  `Task task-00N (attempt …) arrived before the registration answer; it waits for it.`
  Neither is in the current Core's event log.
- **A timed-out retry goes to the same node:** with a single node, the next
  heartbeat clears the `DEGRADED` that the timeout set, so Core may place the
  retry on the same device instead of waiting. In scenario 11 this happens
  when the app is **not** force-stopped: every retry meets the 30 s hold again
  and the task ends `FAILED` after three attempts.

## Measuring the known limitations

Two limitations are worth measuring, not only stating, on each device.

### How long heartbeats continue with the screen off

The app keeps the screen on while it is connected; there is no background
service yet. Turn the screen off and see how long the device keeps sending
heartbeats. Core runs with `heartbeatEvery=1` (see [Setup](#setup)).

Do it twice: once **on the USB cable** (charging, adb available), once **on
battery** (cable unplugged). Android 6 and later save power more
aggressively on battery (Doze), so the two can differ; the Android 5.1 tablet
has no Doze.

1. Connected and `ONLINE`, idle, the app in front.
2. Record the time and turn the screen off. On the cable:

   ```bash
   date -u +%s%3N | tee "$EV/screen-off-ms.txt"; adb shell input keyevent KEYCODE_POWER
   ```

   On battery, unplug first, then run
   `date -u +%s%3N | tee "$EV/screen-off-ms.txt"` and press the power button
   at once.

3. Leave it for 10 minutes without touching it. Core will probably move the
   node to `DEGRADED` and `OFFLINE`.
4. Turn the screen on and unlock it, and note whether the app reconnects and
   the node returns to `ONLINE` by itself.

From the event log, with the device's node id:

```bash
N=<node id>; OFF=$(cat "$EV/screen-off-ms.txt")
jq -c --arg n $N 'select(.node==$n and (.type=="node.heartbeat" or .type=="node.state")) | {ts, type, to, cause}' $E
jq -s --arg n $N --argjson off $OFF \
  '[.[] | select(.type=="node.heartbeat" and .node==$n and .ts > $off)] |
   {heartbeats_after_screen_off: length, last_after_ms: ((map(.ts) | max) - $off)}' $E
```

Record `last_after_ms` (how long heartbeats continued), whether the node went
`DEGRADED` and `OFFLINE`, and whether the device returned to `ONLINE` with
the screen back on, for both variants. Save the first command's output as
`screen-off-cable.txt` or `screen-off-battery.txt` in `$EV`.

### Whether duplicate suppression survives an app restart

The app remembers handled attempt ids in memory only. To measure what that
means:

1. Capture a task and let it complete, as in [12, 13](#12-13-duplicate-task-duplicate-result).
2. Force-stop the app, open it, **Connect to Phoenix** (same node, new session).
3. Publish the captured `/tmp/task.json` again.

Expected with the current design: the app no longer knows the attempt, so it
acknowledges it and starts it again (a second `Received task task-00N,`
line). Core is not waiting for that attempt: it drops the ack
(`[MQTT] Dropping ack for task-00N: attempt … is not pending`) and answers
with a `stale_attempt` cancellation, so the app usually logs
`Phoenix Core cancelled task task-00N (attempt …, stale_attempt).` and
`Task task-00N stopped: cancelled by Phoenix Core; no result sent.` If the
run finished before the cancellation arrived, the app logs `Task task-00N done`
and Core drops the result instead. Either way the task completes **once** in
Core. Record which of the two happened; the event log still shows one
`attempt.finished` for that attempt id.

## Collecting the evidence

Put everything for one device's run in `$EV` and copy it into phoenix-research
as `data/raw/<run id>/`, with an entry in `record/record.md`. Before copying,
remove session tokens and passwords:

```bash
sed -i -E 's/"(sessionToken|password|enrollmentToken)":"[^"]*"/"\1":"<redacted>"/g' \
  "$EV"/*.log
grep -lE 'sessionToken":"[^<]|enrollmentToken":"[^<]' "$EV"/* || echo clean
```

The event log carries no secrets. Check each screenshot: the app does not show
the password or token once saved, but crop anything that does.

`core-session.log` records every redraw of Core's console and grows to
hundreds of megabytes in an hour; it compresses to well under 1 %. Copy the
compressed file, not the original:

```bash
xz -9 -T0 -k "$EV/core-session.log"                  # core-session.log.xz
```

To find Core's lines in it without the screen redraws, strip the terminal
codes first:

```bash
sed -E 's/\x1b\[[0-9;?]*[A-Za-z]//g' "$EV/core-session.log" \
  | grep -aoE '\[(MQTT|Recovery|Lifecycle|Registry|NodeHealthMonitor)\] [^│]{1,160}' | uniq
```

Device details and versions for the table header:

```bash
for p in ro.product.manufacturer ro.product.model ro.build.version.release \
         ro.build.version.sdk ro.product.cpu.abi; do echo "$p: $(adb shell getprop $p)"; done
adb shell dumpsys package com.phoenix.agent | grep -m1 versionName
git -C ~/Projects/phoenix describe --tags --always    # Core
mosquitto -h | head -1                                # broker
```

## Evidence

Validated on 23 December 2026 on both devices: all 14 scenarios `PASS` on each.
Raw data is in phoenix-research, `data/raw/<run id>/`. Times are IST. For a new
device or version, run the scenarios again and add a table in the same form;
every `FAIL` names the issue opened for it.

Common to both devices:

| | |
| --- | --- |
| Core | phoenix 0.3.0 (`3896962`), enrollment token on, event log on, `phoenix.taskTimeoutSeconds` 12 (default) |
| Broker | Mosquitto 2.1.2, TLS on :8883 (minimum TLS 1.2), shipped ACL, `persistent_client_expiration 1h` |
| Second node (14) | `arch`: Arch Linux, phoenix-linux-agent 0.3.0 |

### Samsung SM-T285M (tablet), Android 5.1.1

| | |
| --- | --- |
| Runs | `2026-12-23-validation-01` (scenarios 1–10), `2026-12-23-validation-03` (11), `2026-12-23-validation-04` (12–14) |
| Device | Samsung SM-T285M, Android 5.1.1 (API 22), armeabi-v7a, 4 cores, 1416 MB RAM |
| Device id | `android-eebb7cfd-9b8a-457e-ab36-a69b163c83ae` in every run |
| Phoenix node id | `bdd288c7` in run 01, unchanged across reconnects; `bb89c1e5` in run 03, `ab406fb1` in run 04 (Core assigns a new one when it restarts) |
| Agent | phoenix-android-agent 0.3.0, built from `main` after `ca35f84` |

| # | Scenario | Expected | Result | Evidence |
| --- | --- | --- | --- | --- |
| 1 | MQTT/TLS connection | Android connects | PASS | `broker.log` 12:25:04: `New client connected … (p4, c0, k30, u'android-eebb7cfd-…')`, TLS 1.2 `ECDHE-ECDSA-AES256-GCM-SHA384` |
| 2 | Authentication | Unauthorized connection rejected (password, CA, host name, enrollment) | PASS | `scenario-02a`–`02d-*.png`, against a fresh Core. Broker: (a) 12:06:48 `not authorised`, (b) 12:16:27 `tls alert certificate unknown`, (c) through `192.168.1.44.nip.io`, 12:20:41 closed by the app, (d) 12:23:13 connected, then Core `enrollment_rejected`. The event log held only `log.opened` after all four |
| 3 | Registration | One stable Phoenix node | PASS | One `node.registered` (seq 2, node `bdd288c7`, `reconnect:false`) in the whole run; `scenario-03-registration.png` |
| 4 | Telemetry | Resource state reaches Phoenix | PASS | 4 cores, 1416 MB; available RAM about 655 MB, CPU −1 (unknown), energy 6.0, latency 90.9 ms |
| 5 | Heartbeat | Node stays healthy | PASS | 47 heartbeats, 5.003 s apart on average, no `node.state`. Later 12:45:06 to 14:59 with none either, over 2 h |
| 6 | Task delivery | Task reaches Android | PASS | task-001 to 003: `attempt.dispatched` and `attempt.acked` for node `bdd288c7` |
| 7 | Execution | Monte-Carlo-Pi completes on the device | PASS | All three `COMPLETED`; task-001 π ≈ 3.141686 in 813 ms (2 000 000 samples) |
| 8 | Result | Correlated by taskId | PASS | Each task: one attempt, the same attemptId from dispatch to finish (`e0c1f428`, `27417e9b`, `adfb34c9`) |
| 9 | Disconnect | DEGRADED, then OFFLINE, by Core's health policy | PASS | (a) **Disconnect** 12:35:52: `DEGRADED` `silentMs` 22843, `OFFLINE` 62843 (seq 154, 155). (b) airplane mode: 21822 and 61822 (seq 163, 164) |
| 10 | Reconnect | Same node identity, one NodeRecord | PASS | (a) 12:40:21, (b) 12:45:06, both `OFFLINE` to `ONLINE`, `heartbeat-resumed` (seq 156, 165). (c) force-stop and reconnect: back `ONLINE` 14:59:59 (seq 1778). Same node `bdd288c7`, still one `node.registered` |
| 11 | Task interruption | EXECUTION_TIMEOUT, recovery, completed as attempt 2 | PASS | Run 03, task-001: force-stopped during the hold, attempt 1 `EXECUTION_TIMEOUT` (seq 25), `WAITING`; app reopened within 60 s, attempt 2 `COMPLETED` on the same node (seq 30–34) |
| 12 | Duplicate task | One execution | PASS | Run 04, task-001 (`1d1691fb`) delivered again: `result sent again, not executed twice.` (`scenario-12-duplicate-replay.png`); Core dropped the ack and the result (`not pending`) |
| 13 | Duplicate result | One completion | PASS | (a) as 12. (b) run 04, task-003 (`9905dd80`) result replayed: Core `Dropping result … is not pending`, one `task.finished` |
| 14 | Multi-node scheduling | Android and Linux nodes scheduled together | PASS | Run 04: task-004 had two candidates and went to `arch` (cost 1.132, tablet 21.840). Linux agent stopped: only `arch` went `DEGRADED`, `OFFLINE` (seq 171, 180); task-005 `COMPLETED` on the tablet. `arch` back `ONLINE` as the same node (seq 225) |

### Samsung Galaxy S23+ (phone), Android 17

| | |
| --- | --- |
| Run | `2026-12-23-validation-02` (all scenarios, one Core process) |
| Device | Samsung SM-S916B, Android 17 (API 37), arm64-v8a, 8 cores, 7072 MB RAM; app not exempt from battery optimization |
| Device id | `android-ad6c6d5f-dc6a-4fab-8bfa-c4467b38eb34` |
| Phoenix node id | `002499a0-5720-4282-af25-41c3a3b0f726`, unchanged across every reconnect |
| Agent | phoenix-android-agent 0.3.0, built from `main` after `ca35f84` with the Android 17 local network permission |

| # | Scenario | Expected | Result | Evidence |
| --- | --- | --- | --- | --- |
| 1 | MQTT/TLS connection | Android connects | PASS | Connected to `ssl://192.168.1.44:8883` and registered 16:56:16; `scenario-03-registered.png`, `broker.log` |
| 2 | Authentication | Unauthorized connection rejected (password, CA, host name, enrollment) | PASS | `scenario-02a`–`02d-*.png`, against a fresh Core. Broker: (a) 16:42:25 `not authorised`, (b) 16:45:39 `tls alert certificate unknown`, (c) through 192.168.1.45, a temporary second address of the control node, 16:52:04 closed by the app, (d) connected, then Core `enrollment_rejected`. The event log held only `log.opened` after all four |
| 3 | Registration | One stable Phoenix node | PASS | One `node.registered` for the phone (seq 2, node `002499a0`, `reconnect:false`) |
| 4 | Telemetry | Resource state reaches Phoenix | PASS | 8 cores, 7072 MB; available RAM about 1.6 to 2.0 GB, CPU −1 (unknown), energy 6.0, latency 10.5 ms |
| 5 | Heartbeat | Node stays healthy | PASS | 82 heartbeats from 16:56:16 to 17:03:02, 5.006 s apart on average, no `node.state` |
| 6 | Task delivery | Task reaches Android | PASS | task-001 to 003: `attempt.dispatched` and `attempt.acked` for node `002499a0` |
| 7 | Execution | Monte-Carlo-Pi completes on the device | PASS | All three `COMPLETED`; task-001 π ≈ 3.141094 (2 000 000 samples); `scenario-08-three-dispatches.png` |
| 8 | Result | Correlated by taskId | PASS | One each of `attempt.dispatched`, `acked`, `started`, `finished` and `task.finished` per task (seq 119–146) |
| 9 | Disconnect | DEGRADED, then OFFLINE, by Core's health policy | PASS | Wi-Fi off: `DEGRADED` `silentMs` 24852, `OFFLINE` 64852 (seq 230, 231). (b) airplane mode: 24674 and 64674 (seq 262, 263). **Disconnect** (a) was tapped only during an earlier Wi-Fi loss and reconnected before `OFFLINE`; its full course is on the tablet |
| 10 | Reconnect | Same node identity, one NodeRecord | PASS | After **Disconnect** 17:09:45 (seq 175), after Wi-Fi 17:15:19 (seq 232), (b) 17:18:42 (seq 264), (c) after a force-stop, from `OFFLINE`, 17:22:35 (seq 290). Same node `002499a0` each time |
| 11 | Task interruption | EXECUTION_TIMEOUT, recovery, completed as attempt 2 | PASS | task-004: force-stopped during the hold, attempt 1 (`4d58f8b7`) `EXECUTION_TIMEOUT` (seq 427), `WAITING`; app reopened, attempt 2 `SUCCESS`, Core `task-004 recovered -> SUCCESS` |
| 12 | Duplicate task | One execution | PASS | task-005 (`a279b7e0`) delivered again: `result sent again, not executed twice.`, then the expected `stale_attempt` cancellation (`scenario-12-duplicate-replay.png`); Core dropped the ack and the result (`not pending`) |
| 13 | Duplicate result | One completion | PASS | (a) as 12. (b) task-006 (`f4b1a945`) result replayed: Core `Dropping result … is not pending`; one each of `attempt.*` and `task.finished` (seq 542–548) |
| 14 | Multi-node scheduling | Android and Linux nodes scheduled together | PASS | task-007 placed on `arch` and `SUCCESS` (seq 599–605). Linux agent stopped: only `arch` went `OFFLINE`; task-008 `SUCCESS` on the phone (seq 643–650) |

`2026-12-23-validation-05` is a side run of scenario 11 on the tablet with a
90 s task timeout. It is in the record but not cited above.

Known limitations:

- CPU usage is reported as unknown (-1): Android does not expose it to apps.
- Network latency is the registration round trip; energy is the fixed
  Android heuristic (6.0).
- The agent runs while the app is in the foreground (screen kept on); there
  is no background service yet. How long heartbeats continue with the screen
  off was not measured in these runs.
- Handled attempt ids are remembered in memory only, so duplicate suppression
  does not survive an app restart; Core still completes the task once. This
  follows from the design and was not measured in these runs.
