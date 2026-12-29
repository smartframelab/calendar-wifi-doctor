# One display, one diagnosis

Android 0.11.0-dev introduces the four destinations below. Earlier Android builds use five tabs. The full case history, synchronized checks and custom presets remain planned. Keep the existing phone-only path available on iOS.

## What to change first

Today, Check and Tools both launch LAN services, Hotspot, Network details and API test. Devices starts with the model catalog. WirelessKit owns the connection inside a temporary sheet. Report assembles independent results, so changing screens can lose context or mix checks made under different conditions.

Keep a single active case for a household display. The person standing in the kitchen should be able to answer three questions without leaving Check. Which display is selected? What did the last check establish? What should I do next?

| Destination | First screen | Routes it owns |
| --- | --- | --- |
| Check | Selected display, symptom, latest observation and one primary action | First activation, offline, missing event or photo, intermittent connection. Start without a model. Resume after a tool finishes. |
| Devices | Current display and connection options | Find a display, manual address, settings photo, model catalog, router profile, wireless pairing, USB and Agent import. Keep physical devices separate from catalog entries. |
| Tools | Suggested checks for the current symptom, then searchable groups | Network, calendar delivery, hardware and maintenance. A shortcut anywhere opens the same tool with the same input. |
| Report | Current findings and next step | Timeline, home versus hotspot comparison, recent cases, sanitized export and repeat check. |

Move language, appearance, retention, privacy, About and project links into Settings via the top bar. Keep a visible device switcher in all four destinations. Replace numeric tab indices and the hidden hotspot tab with named destinations. Preserve Back, scroll position and the return route after selecting a device or satisfying a prerequisite.

## One example from start to finish

1. A parent selects **New events are missing**. Show the current phone network and any selected calendar. Skip model selection if unknown.
2. No advertised service appears. Offer router client list instructions, typed IPv4 or a settings photo. Confirm the address before sending one Ping. A responding address alone establishes neither identity nor internet access.
3. Ask the parent to create a harmless new event from a separate connection and confirm receipt on the display. Record pending, received or skipped. Avoid collecting the event body.
4. If pending, check the selected calendar and sync direction. Repeat with the display on a hotspot. When this phone provides the hotspot, skip phone Wi-Fi checks. Keep the home result as a dated baseline.
5. If only the hotspot works, recommend checking home network restrictions and repeat on home Wi-Fi. If both fail, check account permissions and service status. A successful delivery with no Ping reply should de-emphasize Ping. Do not diagnose DNS failure from this comparison alone.
6. Offer an optional display-side check where it can resolve uncertainty. Report retains the entire sequence, even without enhanced access.

## Tools by purpose

| Group | Existing tools to connect | Proposed additions |
| --- | --- | --- |
| Network | Phone radio, signal history, placement, nearby Wi-Fi, LAN services, one-address Ping, five-site requests, API test, stability and hotspot | Align phone and display timestamps, compare stages and mark measurements made on different networks |
| Calendar delivery | Calendar trial, ICS reader, service status, photo or event receipt | Separate feed access, account sync and visible delivery. Offer a repeat test after a change |
| Hardware | Bluetooth services, Agent hardware snapshot, sensors, camera and microphone availability | Explain missing, unavailable, denied and present separately. Never infer recording quality from availability |
| Maintenance | USB inventory, wireless pairing, signed Agent update, result import, settings shortcuts on the display | Show verified version and last connection. Keep installation separate from diagnostics |

### Advanced actions and custom checks

Offer a command palette of named, typed operations rather than an unrestricted remote terminal. Start with **Read model and OS**, **Check Agent version**, **Compare time and time zone** and **Summarize network state**. Mark unsupported firmware explicitly. Preview source, target and fields before running. A reusable preset stores operation IDs and validated options only. A new target requires another review. No arbitrary command strings, silent installation, access-control changes or replay of credentials.

Keep user-confirmed maintenance out of presets. Installation requires the selected target, package and signature verification, version check, explicit confirmation and a post-install check. If the display hides its settings icon, offer Android's public settings pages through the installed Agent. If the administrator blocks a page, show an explanation and manufacturer route. No phone-only path can promise to open the remote settings UI.

## State and privacy contract

- A case owns a local display ID, optional catalog reference, symptom, runs and next action. An IP, service name or model is a hint. Two identical displays must have distinct cases.
- Each run stores time, network context, source (phone, user, system diagnostics or Agent), observed result and interpretation separately. A selection or successful pairing is not a measurement.
- Keep connection capabilities independent. An imported Agent receipt works without a live connection. A wireless connection works without an Agent. USB is an alternate transport. Expose missing capabilities where needed and provide a phone-only fallback.
- From Android 0.11.2, Device diagnostics prioritizes a live wireless connection, then an attached USB debugging interface. USB still requires authorization.
- Foreground sessions survive tab changes and closing the sheet. Backgrounding or a route change closes the socket. With automatic reconnect enabled, restore one authorized client only on a matching route and endpoint. Encrypt its identity and endpoint using Android Keystore. Never store the pairing code. Disconnect pauses reconnection. Forget and case reset clear the local record. Installation always requires separate confirmation.
- Treat paired, connecting, connected, reading, partial result and disconnected as separate states. A read failure preserves valid pairing and offers retry. Discard late callbacks after a target or route change. Network changes invalidate live pointers while retaining labeled comparison results.
- Keep case history opt-in. Default exports omit IPs, network names, service names, account identifiers, tokens, photos and raw logs. Preview before sharing. Keep the existing five languages and system theme.

## Delivery order and acceptance

| Proposed milestone | Ship together | Acceptance check |
| --- | --- | --- |
| 0.11 | Named routes, four tabs, case owner, single tool registry, settings migration and wireless lifetime | Pair once, visit Report, return to Devices. Keep the session in foreground. Switching target clears it and isolates findings. |
| 0.12 | Activation and delivery journeys, hotspot comparison, source-tagged report | A quiet display completes the full manual route with no Agent. No phone result is labeled as a display result. |
| 0.13 | Read-only action palette, custom presets and capability checks | Partial failure leaves successful checks visible. No preset can install software or modify settings. |
| 0.14 | Aligned Agent comparison, before/after timeline, private export and accessibility | A report differentiates stale, skipped and failed checks. Test five locales, large type, dark mode, tablet and phone. |
| 1.0 | Field validation and release gates | Run the [multi-brand checklist](field-validation.md) and [discovery checks](nearby-checks.md). Verify disconnect, redaction, update and recovery on real devices. |

Before migration, finish the Samsung and 10K1 pairing, inspection and signed-update trial. Keep this test distinct from simulator and unit results. Reuse the current Compose screens and diagnostic engines during migration. Add a new top-level destination only when an existing destination cannot own the task.
