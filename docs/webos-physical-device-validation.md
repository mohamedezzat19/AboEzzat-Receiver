# webOS physical-device validation plan

## Purpose and safety boundary

This plan validates the existing, time-bounded network capability probe on real LG TVs. It does **not** authorize a permanent receiver listener, TLS endpoint, Cast pairing, or media playback implementation.

The current probe is expected to run for at most 12 seconds, use an ephemeral TCP port, test UDP/multicast on probe port `37021`, and close its sockets on completion or cancellation. The production AboEzzat Cast discovery port `37020` must remain untouched.

Do not weaken TLS certificate pinning, pairing, HMAC authentication, timestamp checks, nonce replay protection, or media TLS checks during these tests. Do not add an automatic, indefinite ActivityManager keep-alive.

## Minimum device coverage

Test at least:

| Coverage group | Required physical TV |
|---|---|
| Oldest supported generation | One 2020/2021 TV running webOS 5.x or 6.x |
| Newer generation | One TV running webOS 22 or later |
| Newest protected-key generation (separate observation) | If available, one webOS 24–26 TV for Keymanager3-only investigation |

Record the exact model number, webOS version, firmware/software version, region, and test date. A simulator or emulator result does not replace a physical-TV result.

## Test environment record

For every run, record:

- TV model and exact webOS/firmware versions.
- Network type: Wi-Fi or Ethernet; router/AP model if known.
- TV LAN IPv4 address and subnet.
- Client device and OS used to test TCP and multicast.
- Whether the TV app was foregrounded, backgrounded, exited, or the TV was in standby.
- Probe result, elapsed time, and any visible service/app error.
- Whether the client actually received a packet. A local multicast loopback on the TV is **not** evidence of LAN multicast delivery.

Never record private keys, pairing secrets, HMAC keys, or other credentials in the test report.

## Required test matrix

| ID | Scenario | Procedure | Evidence required | Pass condition |
|---|---|---|---|---|
| NET-01 | LAN address selection | Connect TV to the normal LAN and run the bounded probe | Reported IPv4 address and interface context | A valid site-local LAN IPv4 is reported; no public, loopback, link-local, or tunnel-only address is selected |
| TCP-01 | Inbound TCP bind and accept | Run the probe and connect from a second device to the reported TV IP and ephemeral port while the 12-second window is open | Client connection result and TV probe result with timestamps | The second device completes a real TCP connection during the probe window |
| TCP-02 | Probe timeout cleanup | Start the probe and do not connect a client | Start/end time; result after timeout | Probe ends within its documented bound and listener is closed |
| TCP-03 | Cancellation cleanup | Start the probe, then cancel it from the app | Cancellation result and subsequent connection attempt | Probe reports cancellation and the old port no longer accepts connections |
| UDP-01 | UDP bind/send | Run the probe | Probe status and socket error details | UDP operations complete without an unhandled service crash |
| MCAST-01 | LAN multicast delivery | While the probe runs, use a second LAN device to observe the designated probe multicast group/port | Packet capture or receiver log on the second device | The second device receives the probe packet; TV-local loopback alone does not pass |
| LIFE-01 | Foreground operation | Run the probe with the app visible | App and service timestamps/results | Probe completes and cleans up |
| LIFE-02 | App navigation | Start the probe, then navigate away using supported app navigation | Whether callback completes, service state, socket state | Behavior is recorded; no orphaned listener remains |
| LIFE-03 | App background/exit | Repeat separately for backgrounding and explicit app exit | Service restart/termination evidence and client connection attempts | Behavior is recorded; no claim of persistent service availability is made |
| LIFE-04 | Standby and wake | Repeat with TV entering standby during/after a probe, then wake it | Before/after service state, network address, and probe result | App can recover safely; stale sockets/ports are not treated as active |
| LIFE-05 | Repeated probes | Run the probe several times sequentially | Each run's start/end time and ports | Each run cleans up; no overlapping listener or resource leak appears |
| NET-02 | Wi-Fi/Ethernet change | If both interfaces are available, repeat after switching network type | Selected LAN address and client reachability | Address reflects the active reachable LAN interface |

## ActivityManager experiment — isolated and optional

Only after the baseline matrix is recorded, a separate **test-only** experiment may evaluate the documented ActivityManager lifecycle:

1. Keep the existing bounded probe unchanged as the baseline.
2. Use a separate test build/branch for one ActivityManager activity associated with a bounded test listener.
3. Complete the activity on every success, timeout, cancellation, and error path.
4. Repeat the foreground, navigation, background, app-exit, standby, and wake scenarios.
5. Record service lifetime, memory/resource behavior, and whether the platform terminates or restarts the service.
6. Remove the experiment after collecting evidence unless a supported product architecture is explicitly approved.

An ActivityManager activity is not proof that an indefinite listener is permitted or reliable. Do not ship an always-on keep-alive based only on a successful test.

## Result template

Copy this block once per physical TV:

```text
Test date/time:
TV model:
webOS version:
Firmware/software version:
Network type:
TV LAN IPv4:
Client device/OS:
Probe build commit:
NET-01:
TCP-01:
TCP-02:
TCP-03:
UDP-01:
MCAST-01:
LIFE-01:
LIFE-02:
LIFE-03:
LIFE-04:
LIFE-05:
NET-02:
Observed errors/logs:
Evidence references:
Overall result: PASS / FAIL / INCOMPLETE
```

## Release gate

Do not implement or advertise a production receiver endpoint until the required older and newer physical-TV coverage demonstrates:

- Real inbound LAN TCP connectivity from a second device.
- Real multicast delivery to a second LAN device, if multicast remains part of discovery.
- Predictable service and socket cleanup through navigation, app exit, standby, and wake.
- A supported per-install TLS identity strategy for each claimed webOS generation.
- Successful real-device TLS handshake testing with certificate validation and existing AboEzzat Cast security checks intact.

A CI pass, successful IPK packaging, local UDP loopback, or Node.js TLS smoke test is not a substitute for these device-level results.
