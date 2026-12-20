# Calendar Wi-Fi Doctor

**Your calendar works on a hotspot. Why does it fail at home?** Check the phone beside the display, look up the model and repeat one delivery on both networks. Share the results with the person who can help.

[SmartFrameLab](https://smartframelab.com/) · [Web checker](https://smartframelab.com/tools/wifi-compatibility/) · [Hotspot guide](https://smartframelab.com/guides/digital-frame-wifi-hotspot/) · [Build locally](#build-locally) · [Roadmap](#roadmap)

<p align="center">
  <img src="docs/screenshots/ios-check.webp" width="26%" alt="iOS Check screen showing the phone connected to Wi-Fi and the Run Wi-Fi check button">
  &nbsp;
  <img src="docs/screenshots/android-devices.webp" width="32%" alt="Android Devices search with single-band and dual-band Aura models in dark mode">
  &nbsp;
  <img src="docs/screenshots/android-hotspot.webp" width="32%" alt="Android Hotspot screen for Aura Carver with links to the model details and router guide">
</p>

*From left to right — the iOS phone check, Android model lookup and Android hotspot comparison. Captured on simulators.*

**Developer preview 0.1.0** · iOS 17+ and Android 8+ · Private repository

## Try a home and hotspot comparison

1. Beside the display, choose its exact model under **Devices**. Check the band label. Tap **View model details** for SmartFrameLab’s notes and manufacturer links. A phone on 5 GHz cannot tell you whether the router also offers 2.4 GHz.
2. In **Check**, review the phone's route and optionally run six requests. A working phone does not prove that the display can join Wi-Fi, activate or reach its own service.
3. In **Hotspot**, try the same action at the same location on home Wi-Fi, a second phone's protected cellular hotspot, then home Wi-Fi again. Turn the hotspot off and send a fresh photo or calendar event. Record each outcome manually. Changing the model clears the three answers.
4. If only the hotspot worked, choose your router and tap **View router guide** to check bands, access rules and pauses. Check the account and firmware before considering a reset. Open **Report**, read the text and choose a recipient in the system share sheet.
5. In **Settings**, choose System, Light or Dark. Saving the latest completed phone summary is optional and off by default. Turning it off clears the saved summary.

## What's native

| Capability | iOS 17+ | Android 8+ |
| --- | --- | --- |
| Interface | SwiftUI TabView, NavigationStack, searchable list, Form, Charts | Kotlin, Jetpack Compose Material 3, NavigationBar, search field, menus, Switch |
| Phone route | Network.framework path monitor, interface, IPv4 address and subnet mask, IPv6 addresses, gateway, system DNS, MTU, Low Data Mode and metering when available | ConnectivityManager default network callback, IP addresses, gateway, DNS, MTU when reported, validation and sign-in indication, Wi-Fi settings shortcut |
| Radio | Optional network name and security on a signed iPhone. No inferred frequency or signal | Frequency, band guidance and RSSI when Android 12+ exposes WifiInfo |
| Site check | Ephemeral URLSession, cellular disabled. Expand Requests for HTTP status, DNS, connection, TLS and first-byte timings when available | Requests bound to the selected active Wi-Fi Network |
| Sharing | ShareLink | ACTION_SEND chooser |

**On the phone** — model search, band labels, the phone check, hotspot comparison, reports, sharing and settings use native controls. The index and comparison work offline. The six-request check needs a network connection. VPNs can obscure the active route.

**On SmartFrameLab** — model notes, source links, regional filters and router instructions open in a dismissible sheet using WKWebView on iOS and Android WebView on Android. Close it to continue the same comparison. If the site is unavailable, retry later. The apps do not bundle copies of those guides.

## How the check works

A tap starts six sequential HTTPS GETs to [the website check file](https://smartframelab.com/wifi-check.txt). Only HTTP 200 responses with the expected smartframelab-wifi-ok body count. iOS uses a three-second resource timeout. Android uses three-second connect and read timeouts. The chart uses successful timings, with gaps for missing replies. The median uses the middle successful value or the integer mean of the middle pair. HTTP timing includes service latency and can include connection setup. It cannot measure radio quality, ISP speed or a display's activation latency. A site outage or missing check file can also produce zero replies.

### Read a result

| Result | What to do |
| --- | --- |
| 6 of 6 verified | Try delivering a fresh event or photo to the display. This confirms the phone can reach the check file. |
| Some requests failed | Read the verified count first. A fast median can come from a single reply. Repeat in the same spot. |
| Unexpected response | Check for a network sign-in page in a browser. A redirect or an unexpected page alone cannot confirm a captive portal. |
| HTTP error | The endpoint returned an error status. Try again later before changing router settings. |
| Timed out or unreachable | Try another website on the same Wi-Fi. A failed check alone cannot identify the cause. |

A detected route change clears the active run. Start again on the new connection. Android also pauses checks when its system reports a required network sign-in. iOS relies on observable path changes and may miss a switch between similar networks.

On iPhone, **Show network name and security** can request precise location permission while the app is in use. iOS gates access to Wi-Fi identity behind this permission. The app does not request coordinates. You can decline and still run the check. Network names and local addresses stay out of shared reports. The simulator uses the Mac connection and cannot show radio details. A reused HTTPS connection may have no new DNS or TLS timing.

In **Devices**, tap **Find nearby displays** to browse AirPlay and Google Cast services for up to 15 seconds. Allow Local Network access on iPhone when asked. Android uses system network service discovery with target SDK 36. Review local network permission requirements before targeting SDK 37. A permission prompt depends on the platform. Names stay in memory and are excluded from reports. Many frames publish neither service, and guest networks may isolate clients. A missing result cannot tell you whether a frame is offline.

You can keep up to five timestamped check summaries in Settings. Turn history off to clear them. Network addresses and nearby service names stay out of saved summaries.

No account, analytics SDK, password collection or background test. Each web request exposes ordinary connection metadata such as the source IP to the receiving service. Opening a model link passes its public name in `q`. The router sheet selects the public name on the page. The site and its normal web storage policies apply while browsing. No report answers are sent to the site. Sharing includes the chosen model, phone summary, three manually entered results, guidance and tool URL. The receiving app controls shared copies. Preferences use system defaults or private preferences, subject to platform backup rules.

## Build locally

- iOS. Open ios/WifiDoctor.xcodeproj in Xcode, select WifiDoctor and an iOS 17+ simulator. For a physical device, use a signing team and profile with the Access WiFi Information capability.
- Android. Open android/ in Android Studio with SDK 36, a compatible bundled JDK and Gradle wrapper support. Set ANDROID_HOME or local.properties. The first build needs access to the Gradle, Google and Maven repositories.
- The catalog ships in both binaries. No website checkout, API keys or Node runtime are required for app builds.

~~~sh
xcodebuild -project ios/WifiDoctor.xcodeproj -scheme WifiDoctor -destination 'generic/platform=iOS Simulator' CODE_SIGNING_ALLOWED=NO build
(cd android && ./gradlew :app:assembleDebug :app:testDebugUnitTest)
xcrun swiftc ios/WifiDoctor/Doctor.swift scripts/ProbeTests.swift -o /tmp/wifi-doctor-tests
/tmp/wifi-doctor-tests
node scripts/test.mjs
~~~

The Swift command-line tests run on macOS. Both native suites simulate timeouts, connection failures, redirects, sign-in pages, HTTP errors and mixed replies. Node checks the offline schema, all 64 result combinations and query encoding. None of these tests needs a live router.

## Data and web links

The [offline index](shared/catalog.json) is derived from SmartFrameLab. Schema 2 limits device records to names and band classifications, and router records to names. It also includes the check date and basic three-step comparison rules. [Open an Aura Carver lookup](https://smartframelab.com/tools/wifi-compatibility/?q=Aura%20Carver) to see how the model link works.

Maintainers with a trusted SmartFrameLab website checkout can run the following using Node 22.18+ with TypeScript stripping enabled. The exporter executes those local modules. Review changes to claims, dates, URLs and results before bundling. Updated index entries ship with the next app build. The website can update detailed guidance independently.

~~~sh
node scripts/refresh.mjs /path/to/web-checkout
node scripts/test.mjs
python3 scripts/check_web.py /path/to/web-checkout/dist
git diff -- shared/catalog.json
~~~

The optional Python 3 check compares a local website build with the model index, router names, regional filters and response marker. It does not contact production or copy the guide text.

## Roadmap

**Status on December 20, 2026** · The first preview runs on both simulators. Network tests now cover partial results and distinguish several failure modes.

| Milestone | Progress | What remains |
| --- | --- | --- |
| 0.1 Native preview | **Complete** · Five tabs, model lookup, phone check, hotspot comparison, share preview and appearance settings | Simulator scope only |
| 0.2 Reliable results | **In progress** · Native tests cover mixed replies and error handling. iOS now shows current network settings and per-request measurements. Android emulator checks covered offline start, interruption, report clearing and retry. | Confirm network switching on physical iOS and Android devices and try a real captive portal. |
| 0.3 Field checks | **In progress** · On-demand AirPlay and Google Cast browsing is available in Devices. | Try guest Wi-Fi, dual-band routers, VPN and a second phone with real calendars and frames. Confirm a new event or photo arrives after switching back. |
| 0.4 Accessibility and languages | **Planned** | Walk all five tabs with VoiceOver and TalkBack. Check large text, contrast, reduced motion, compact screens and translated labels. |
| 0.5 Website details | **In progress** · Native sheets and the slim index are implemented. The local web build matches the index. Android error recovery was checked in the emulator. | Verify live model matching, router selection and source links on both platforms after the website update |
| 0.6 Open-source readiness | **In progress** · Build instructions, screenshots and index checks are included. | Review data rights, license, notices, security policy, signing, app icons and clean-checkout CI builds |
| 1.0 Release candidate | **Planned** | Run physical-device regression tests, complete privacy disclosures and review distribution and release notes |

Network scanning, remote control, background monitoring and telemetry are outside this roadmap.

## Contributing and licensing

For a compatibility correction, include the model variant, region, manufacturer's public URL and observation date. For a bug, include OS version, expected behavior and a minimal reproduction. Remove network names, addresses, pairing codes, credentials and family photos. Keep platform changes native and test both builds after catalog changes.

MIT is proposed for original code. No license has been granted yet. Third-party descriptions and links require separate review. The [read-only price dataset](https://github.com/smartframelab/digital-frame-price-data) remains a separate project.

## Wi-Fi Doctor coverage · 2026-12-20

[Web checker](https://smartframelab.com/tools/wifi-compatibility/) · [Hotspot walkthrough](https://smartframelab.com/guides/digital-frame-wifi-hotspot/)

| Scope | Coverage |
| --- | ---: |
| Hardware and category records represented in lookup | 98/102 (96.1%) |
| Review profiles | 14/14 |
| Documented devices | 65/65 |
| Additional Watch records | 19/23 |
| Searchable display entries, including individual variants | 107 |
| Band classification | 30/107 (28.0%) · 7 single, 23 dual |
| Additional models listing 2.4 GHz without a clear 5 GHz answer | 6 |
| Router and provider names | 35 |
| Markets in the SmartFrameLab web catalog | 13 |

Watch pages can overlap reviewed and documented hardware. The counts use distinct registry IDs and exclude software. SlideTag uses Bluetooth, musubi uses USB-C and Reflection uses NFC for the transfer workflows covered here. The calendar clock roundup has no single radio to check. The FotoCube platform overview is software. Router guides count named options, excluding “Other / not sure”.

A lookup entry can help with pairing even when its band is unknown. The index has 71 unknown entries. The six partial entries use the separate code `listed24`. Matching an app or brand does not establish a radio specification. These figures describe documentation coverage, not hardware tests.
