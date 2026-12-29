# Digital Calendar & Frame Wi-Fi Doctor

**Your calendar works on a hotspot. Why does it fail at home?** Check the phone beside the display, look up the model and repeat one delivery on both networks. Share the results with the person who can help.

[SmartFrameLab](https://smartframelab.com/) · [Web checker](https://smartframelab.com/tools/wifi-compatibility/) · [Hotspot guide](https://smartframelab.com/guides/digital-frame-wifi-hotspot/) · [Build locally](#build-locally) · [Roadmap](#roadmap)

<p align="center">
  <a href="docs/screenshots/android-devices-011.webp"><img src="docs/screenshots/android-devices-011.webp" width="31%" alt="Devices showing a 10K1 calendar connected wirelessly and the USB option"></a>
  &nbsp;
  <a href="docs/screenshots/android-tools-011.webp"><img src="docs/screenshots/android-tools-011.webp" width="31%" alt="Tools with shortcuts for diagnostics, files, terminal, network and apps"></a>
  &nbsp;
  <a href="docs/screenshots/android-report-011.webp"><img src="docs/screenshots/android-report-011.webp" width="31%" alt="10K1 report showing Wi-Fi frequency, signal strength, link speed and clock difference"></a>
</p>

**Devices → Tools → Report** on a Samsung Galaxy S23 Ultra connected to a 10K1 calendar. These screenshots show Android 0.11.11-dev with Display Agent 0.10.7-dev. The public downloads below are earlier versions.

On this calendar, Android reported 2412 MHz and −31 dBm. The 86 Mbps link speed describes the local Wi-Fi connection. To check delivery, move an event and watch for the new time on the calendar. [Read a display report](https://smartframelab.com/guides/digital-frame-wifi-hotspot/#wifi-report) or [create a browser report](https://smartframelab.com/tools/wifi-compatibility/).

**[Wi-Fi Doctor 0.8.0](https://github.com/smartframelab/calendar-wifi-doctor/releases/latest)** · Regular Android download · [iOS 17+ source](ios/)

### Android 0.11.11-dev · Display apps

Open **Tools → Apps** over an authorized USB or wireless connection. Select a user package to export its APK, disable it, enable it again or uninstall it for the current Android user. Uninstalling removes the app’s data. The current launcher, keyboard and diagnostic apps are protected. System apps are read-only. Android or device policy may refuse changes.

**Export APK** saves one APK or a ZIP containing the base and split APKs (512 MiB combined limit). The export excludes app data. **Install APK** accepts a single standalone APK, not a split archive. Check the target display, package and version before confirming.

### Android 0.11.10-dev · Sharing and device tools

**Report → Share report** previews the current readings before you choose plain text or numbered PNG pages. Connected display readings and phone request timings are included when available. Phone hardware and imported device details are opt-in. Review the model names and technical details before sharing. Network names, IP addresses, pairing codes, files and terminal output stay out of the report.

The connection card shows the connected model and Android version when known. **Tools** opens each device tool separately. In **Files**, use **Browse** to save a file to the phone, **Send file** to select the destination on the display, or **Install APK** to choose and confirm an installer.

### Android 0.11.9-dev · Display dashboard

Display Agent 0.10.7-dev puts resource meters and shortcuts for Wi-Fi, Bluetooth, location and display settings above three tabs. Use **Network** for link details, **System** for device and power readings, and **Hardware** for sensor and camera availability. Press and hold a reading to select text.

### Android 0.11.8-dev · On-display diagnostics

Open **Display Agent → Portal diagnostics** on the calendar itself. Once installed, version 0.10.6-dev works without a phone, USB cable, debugging session or internet. The default route can differ from the Wi-Fi link, for example when a VPN is active. Traffic counters cover all interfaces since boot. The 5 GHz, 6 GHz and WPA3 rows describe adapter capabilities. Look at the frequency and security rows for the current connection.

Tap **Wi-Fi** for Android’s connection controls or **Bluetooth** for pairing settings. Android handles confirmation to enable Bluetooth. Some manufacturers restrict settings panels. On Android 12 and later, Nearby devices access allows reading the Bluetooth switch. **Show SSID** requests precise location access only when tapped. Android may also require Location services. No coordinates are requested. The network name, local addresses and sensor inventory stay on the display.

### Android 0.11.7-dev · Display resource monitor

On Display Agent 0.10.5-dev, open **Portal diagnostics** to see used and total RAM and internal storage in GiB. RAM usage uses Android’s available-memory estimate. Storage covers the data partition. Where available, the display shows 1-, 5- and 15-minute load averages alongside the core count. The readings refresh every five seconds while visible. Tap the gear beside **Exit diagnostics** to open the settings menu.

### Android 0.11.6-dev · Device tools

**Tools** opens with shortcuts for portal diagnostics, files, terminal, device info, network and installed apps. Connect the display first. A USB connection still requires authorization on the display. The local test hotspot can be started separately.

**Devices** has Wireless and USB tabs. Choose **View diagnostics** to inspect the display or **Update device** to review a Display Agent installation. This updates the companion app only. Firmware stays unchanged.

On Display Agent 0.10.4-dev, use **Exit diagnostics** at the top of the display or **Tools → Exit display diagnostics** on the phone. Confirm to close the display app and stop new folder requests. The debugging connection remains available until you disconnect.

### Android 0.11.5-dev · Connected workspace

Tap **View diagnostics** to open device info, network, apps, terminal and files. Closing the sheet leaves a compact connection summary. The terminal accepts typed diagnostic commands such as `wm size`, `uptime`, `getprop ro.product.model` and `pm list packages -3 com.example`. It previews the fixed command that will run. Package filtering happens on the phone. Only supported read operations are available in the terminal.

**Files** requires Display Agent 0.10.3-dev for folder browsing. On your own display, choose a local folder in the Android picker, leave the sharing page open and refresh the root on the phone. Filter the current directory by images or videos. Tap a file to save a copy on the phone. Send files up to 512 MiB each. Use a new name and check the destination after an interruption. Leaving the display page blocks new requests. While it is open, all authorized debugging hosts can access the shared tree. Use only trusted hosts. A file picker may keep the wireless session open for up to two minutes.

**Install APK** is separate from file transfer. Choose a standalone signed APK from a trusted source, check its package, version and target, then confirm. The display may reject incompatible packages or updates. Use the dedicated verified updater for Display Agent.

**Compare with a hotspot → Portal test hotspot** starts a local-only Android hotspot. It has no internet and does not force a system sign-in prompt. First open **Device info → Open portal diagnostics on display** through the authorized connection. The display shows its own Android network status, hardware and public settings shortcuts. On Android 12 and later, Bluetooth status may require Nearby devices permission on the display. Use the system Wi-Fi sign-in notification for actual network login. Switching networks may disconnect wireless debugging. Close the hotspot dialog to release the local hotspot.

### Android 0.11.4-dev · Inspect a connected display

Open **Devices → Device diagnostics**. Wireless pairing and connection start the first check. For USB, grant the phone USB access, choose **Check display now** and approve debugging on the display. Each USB request may prompt again. These checks work without installing Display Agent.

- **Device info** shows Android build details, screen mode, available memory and storage, battery status and hardware. A feature declaration alone does not prove that a camera, microphone or sensor works. Imported display self-checks remain separate.
- **Network** shows available radio, link, internet validation and clock readings from the display. Android validation cannot establish whether a particular service is working.
- **Apps** reads package names and version codes on demand. Switch between user and system packages and search by package name. Firmware and Android user profiles affect which packages are visible.
- **Terminal** previews a fixed read-only command. Tap **Run command** and tap the output to copy it. Package lists and raw command output stay out of shared reports. Close the panel to discard them. Use only on a device you control.

### Android 0.11.2-dev · Device diagnostics

Open **Devices → Device diagnostics**. A live wireless connection comes first. If the phone detects a USB debugging interface and there is no live wireless connection, USB comes first. You can switch between Wireless and USB. A cable alone does not grant permission. Connect the display directly to a USB host phone and approve access when prompted.

**Wireless** keeps the connection open as you switch tabs. Closing the panel no longer starts a five-minute timer. The connection closes in the background. With **Reconnect on this Wi-Fi** enabled, returning to the foreground tries the last authorized endpoint on the same Android network and phone route. The display must still allow wireless debugging. If the port changes, enter the new connection port. After a network change, reconnect manually.

Previous versions kept the pairing identity in memory, so pair once after upgrading. The phone encrypts one saved client identity and connection details using Android Keystore. It never saves the pairing code or installs software automatically. **Disconnect** pauses automatic reconnection. **Forget display** removes the saved record. To revoke access, also forget the phone in the display’s Wireless debugging settings.

### Android 0.11.1-dev · Diagnose the display over Wi-Fi

On your own display, enable Android Wireless debugging. In **Devices → Device diagnostics → Wireless**, pair and connect with the two ports shown by Android. The first check starts when the connection opens. Select **Check display now** to refresh it. No separate IP form or Agent installation is required for these readings.

The phone reads the display’s Wi-Fi association, frequency, signal level, reported link rate, Android internet validation, clock offset and automatic time setting where supported. Link rate is not download speed. Android validation cannot prove calendar delivery. Unsupported readings stay unavailable. Report includes the live summary while connected.

The phone APK includes the signed Display Agent 0.10.7-dev. The connected screen offers install, update or same-version reinstall with a separate confirmation. A newer installed version cannot be downgraded. A failed bundle check disables installation. Use **Done** to return to the app, then **Disconnect** and disable debugging when finished.

### Android 0.11.0-dev · Follow one display

**Check** shows the phone network and prioritizes a connected display. You can enter the IP, read a photo of network settings or look for local services. Android 0.11.3-dev removes manual photo and event delivery trials.

- **Devices** offers connection options above the searchable catalog. Selecting a model takes you back. Use **Start with another display** to separate two units of the same model.
- **Tools** groups device tools, network checks and device access. Use the gear in the upper right for language, appearance, history and About.
- **Report** collects network observations and any first activation results you recorded. Live address checks expire when the network changes.

In 0.11.0-dev, tap **Done** after pairing to keep the session available across foreground tabs. Tap **Disconnect** to end it. Leaving the app, changing networks or leaving the connection sheet closed for five minutes ends the session. Only use this on a trusted network. The 0.11.0-dev build used an optional signed offline asset.

### Android 0.10.2-dev · Find a display and check delivery

Start with **Devices → LAN services**. Tap a service to look up its IPv4 address, then tap a local address to review it. Check it against the display or your router’s connected-device list. You can also enter the address or read a photo of the Wi-Fi page. No debugging access or Agent is needed for these checks.

A Ping reply measures the local path to that address. A display can ignore Ping even when it has internet access.

If Display Agent is already installed, **System settings** on the display opens Android’s public Wi-Fi, About device, Developer options and Settings pages where available. These shortcuts do not change settings. Some manufacturers hide the launcher icon but still provide the pages. If settings are restricted, contact the owner or manufacturer. A phone cannot launch them remotely through an IP address alone.

### Android 0.10.1-dev · Wireless debugging preview

For your own Android 11+ calendar with **Wireless debugging** in Developer options. The phone and display need the same trusted Wi-Fi. No USB cable, Shizuku or preinstalled Agent is required. Debugging grants broad device access. Skip it on shared or managed displays.

1. On the display open **Wireless debugging → Pair device with pairing code**. On the phone open **Devices → Device diagnostics → Wireless**. Enter the private IPv4 address, pairing port and six digits there. Keep the code private.
2. Return to the main **Wireless debugging** screen on the display. Enter its **connection port** on the phone. This second port differs from the pairing port. Verify the model and Android release before continuing.
3. The phone checks the Display Agent version code. If a newer verified bundle is available or the app is absent, confirm installation separately. In 0.11.1-dev the current version also has a reinstall action. Check the app on the display if the connection drops.
4. Disconnect, forget the phone on the display and disable wireless debugging. In 0.10.x closing the sheet discards the session key. Pair again for another session.

The phone accepts a single private address on its Wi-Fi subnet and excludes port 5555. A VPN or guest network may prevent the connection. If the display lacks the system pairing option, use the phone-only checks below. End-to-end pairing and installation still need confirmation on supported hardware.

For library licenses and source links see [Notices](shared/Notices.txt). To replace the pairing library, build the linked spake2-android source, substitute its AAR for the transitive dependency in the Android app module, and rebuild and sign your own APK.

### Android 0.10.0-dev · Check a display without installing anything on it

**Check → Check display · IP or photo** compares the display’s network settings with the phone’s Wi-Fi subnet, gateway and DNS. Confirm the values first. A single, optional Ping checks the private IPv4 address you entered. The phone excludes itself, the gateway, network and broadcast addresses. A reply identifies a responding address. Confirm the physical display separately. A silent device may still be online.

**Report** separates phone readings, confirmed display settings and interpretation. Pick the exact model in Devices for band guidance. For example, a 5 GHz phone can share a router with a 2.4 GHz display. Confirm the router offers a compatible network before changing settings.

**Devices → USB & offline setup** is optional. USB host support alone cannot tell you whether a cable carries data. Keep the display on its normal power supply. Use its data port with the phone acting as USB host.

1. If the manufacturer supports USB debugging, enable it on a display you control. Allow the phone to access the USB device. Check the product and interface list.
2. Builds with a verified offline APK offer **Install or update Display Agent** for an ADB interface. Confirm on the phone and accept the one-time debugging prompt on the display. A new host key is generated for each attempt. Turn off debugging when finished. Direct installation is experimental and still needs a physical phone-to-display trial.
3. Alternatively save the signed APK to removable storage, open it on the display and confirm the system installer. Manage removal from Android Settings on the display.
4. In Display Agent choose **Save result file** while the result is fresh. On Android use **Report → Import display result → Import result file** and review the preview. Transfer the text file on your own storage and delete it afterwards. The ten-minute acceptance window does not erase the file. The file may contain hardware details if you enabled them.

### Android 0.9.9-dev · Five-site check

If your phone provides the hotspot, turn on **This phone hosts the hotspot** on the home screen. The setting survives a restart. Turn it off when you go back to home Wi-Fi. The phone checks its own uplink. Run **Check five sites** on Display Agent to see what the calendar can reach.

<p align="center">
  <a href="docs/screenshots/phone-paths.webp"><img src="docs/screenshots/phone-paths.webp" width="24%" alt="Wi-Fi Doctor on a vivo phone in hotspot host mode"></a>
  &nbsp;
  <a href="docs/screenshots/display-paths.webp"><img src="docs/screenshots/display-paths.webp" width="71%" alt="Display Agent on a 10K1 calendar comparing DNS, TCP, TLS and HTTP across five sites"></a>
</p>

On one hotspot run the calendar received HTTP 200 from Apple and Amazon and 302 from Bing. SmartFrameLab and Google failed during TLS. The display could reach other sites, so resetting its Wi-Fi credentials would have been a poor first step.

- **DNS, TCP and TLS** show milliseconds to resolve the name, connect and negotiate HTTPS. A cross marks the failed stage. A dash means the stage was skipped or Android supplied no timing.
- **HTTP** shows the response code. Even a redirect or a refusal confirms a reply. A successful HEAD request cannot verify the contents of a page or the delivery of a calendar event.
- **Privacy**. Only the five-site button contacts all five sites. Each receives a separate HTTPS HEAD request with normal connection metadata, including your public IP. Redirects are disabled. The table stays on that device, separate from the original SmartFrameLab check and QR code.

### Android 0.9.6-dev prerelease

Both signed APKs require Android 8 or later. Most people only need the phone app.

| Install on | Download | What it does |
| --- | --- | --- |
| Your phone | [Wi-Fi Doctor APK](https://github.com/smartframelab/calendar-wifi-doctor/releases/download/v0.9.6-dev/SmartFrameLab-WiFi-Doctor-0.9.6-dev.apk) | Trace a calendar change, inspect an ICS export and read the display’s result code. |
| A compatible Android display | [Display Agent APK](https://github.com/smartframelab/calendar-wifi-doctor/releases/download/v0.9.6-dev/SmartFrameLab-Display-Agent-0.9.6-dev.apk) | Check the display’s own connection and clock. Show the result as a QR code. |

Only install Display Agent on a display you control that allows app installation. Scan or paste the result into Wi-Fi Doctor 0.9.6-dev within ten minutes. Version 0.8.0 cannot import these codes.

The phone APK updates the signed 0.8.0 app in place. Save reports before switching builds. Returning to 0.8.0 or switching from a locally signed debug build may require uninstalling the app, which clears its data.

[Release notes](https://github.com/smartframelab/calendar-wifi-doctor/releases/tag/v0.9.6-dev) · [SHA-256 checksums](https://github.com/smartframelab/calendar-wifi-doctor/releases/download/v0.9.6-dev/SHA256SUMS.txt) · [Test a calendar change](#trace-a-missing-calendar-change) · [Field validation](docs/field-validation.md)

[Submit a device by pull request](#manufacturer-submissions) · [MITNC-1.0 license](LICENSE)

[SmartFrameLab projects](https://smartframelab.com/about/#projects) · [Mobile preview](https://smartframelab.com/tools/wifi-compatibility/#native-app)

In **Devices**, tap or slide along the alphabetical index to jump to a brand. Search and radio filters narrow the index. Use the top-right theme menu in **Settings** for System, Light or Dark.

## Language

Both native apps follow the device language on first launch. In **Settings → Language**, choose English, Español, 简体中文, Deutsch or Türkçe. The choice stays on this device after restarting. Select **Follow device** to use the system language again. Unsupported languages fall back to English.

Interface labels, guidance and new reports use the selected language. Saved summaries keep their original text. Model names, network names, licenses and linked website content retain their original wording. System permission prompts follow the operating system.

## Try a home and hotspot comparison

1. Beside the display, choose its exact model under **Devices**. Check the band label. Tap **View model details** for SmartFrameLab’s notes and manufacturer links. A phone on 5 GHz cannot tell you whether the router also offers 2.4 GHz.
2. In **Check**, review the phone's route and optionally run six requests. A working phone does not prove that the display can join Wi-Fi, activate or reach its own service.
3. On Android 0.11.3-dev, open **Compare with a hotspot** for a display that will not activate. Try home Wi-Fi and a protected hotspot in the same location. Stop once the display activates.
   - Select **This phone hosts the hotspot** if you provide the connection. The phone skips its Wi-Fi probe. Record the activation result shown on the display. Mobile data charges may apply.
4. If only the hotspot worked, choose your router and tap **View router guide** to check bands, access rules and pauses. Check the account and firmware before considering a reset. Open **Report**, read the text and choose a recipient in the system share sheet.
5. In **Settings**, choose System, Light or Dark. Optional history keeps up to five phone summaries. Turning it off clears them.

## Trace a missing calendar change

In 0.9.6-dev, choose **Calendar sync test**. Use a calendar you control. The system editor opens a draft with a temporary title. You decide whether to save it. The app does not read an account or watch the calendar in the background.

1. Confirm that the new event appears at the source. Check the companion app and wall display separately. A phone that can reach a website can still be signed into the wrong account.
2. Move one occurrence. If you used a repeating event, check that next week stayed put. Only test editing from the screen when the calendar allows two-way changes.
3. Mark what you see. Elapsed times include the time you took to look. A missing update can still arrive later. Remove the test event in your calendar and check that the screen catches up. Clearing the app's notes leaves the event in place.

For a subscribed calendar, export a small UTF-8 ICS file and check it locally. Android accepts up to 2 MiB and iOS up to 1 MiB. The readers flag common structural or date issues and distinguish occurrence exceptions from duplicate entries. Android also checks for ambiguous local times around clock changes. Neither reader fetches linked files, runs alarms or attempts to validate every calendar rule. Share counts rather than the file.

## Check the screen itself

Choose **Display Check** on the screen's browser when the companion web page is available at `/tools/display-check/`. On an installable Android screen you can use the standalone **Display Agent** instead. A closed display with neither option still works with the manual event test.

Each screen check makes three short requests to SmartFrameLab. Each reply needs the expected text. A login page can return HTTP 200 and still fail this check. A clock warning means the device differs from a server response date by more than two minutes. Network delays and stale responses can affect that estimate.

On the phone, import a photo of the QR code or paste the code. Confirm the preview within ten minutes. Android also offers a camera shortcut. The code records its origin, time, a random reference, verified count, median timing and clock comparison. The agent can add transport, band and signal strength. The standard code leaves out time zone and free space. The code is unsigned. Only accept one you just generated yourself. The app ignores unrelated QR content and does not open links. It rejects reused codes during the same app session.

### Device details in Android 0.9.10-dev

Open **Report** on the phone for the imported display reading. Expand **This phone → Device details** for a separate snapshot of the phone’s hardware and active network. When the phone provides a hotspot, its mobile connection and the display’s Wi-Fi are different paths.

**Microphone & cameras** checks the built-in audio input and Android’s camera list, including front and rear directions. “Declared only” means the system lists the feature but the device interface is absent. “Detected” does not confirm audio quality or video capture. No recording or camera session is started.

Use **Check sensors offline** on Display Agent or **Refresh** in the phone details. A short sample reports ambient light, acceleration, gravity, proximity, rotation rate, magnetic field, pressure, temperature and humidity where available. The 12-item sensor grid also checks for a rotation vector and step counter without reading step history. Missing means Android exposes no matching sensor. A declared proximity feature without a usable sensor appears separately. XYZ readings use the device axes. An accelerometer includes gravity even if Android exposes no separate gravity sensor. A missing reading does not establish a hardware fault.

Bluetooth and location show switch states where readable. BLE, GPS and network positioning indicate advertised support. No paired device list, Bluetooth scan or coordinates are needed for this check.

On Display Agent, turn on **Include device details** after a check to generate a longer code for Android 0.9.10 or newer. This includes available model, software, screen, memory, storage, power, sensor readings, radio and network metrics and the three request times. Anyone who sees the code can read these details. Leave it off for older readers and iOS. The two codes describe the same check and can only be accepted once per session.

Network names, IP addresses, gateway, DNS servers and time zone stay on their respective devices. The text sharing preview omits device details. Android’s internet validation is separate from reaching SmartFrameLab or receiving an event.

### If delivery still fails

- **Service status** on Android checks one selected public status page. Read the notice for the affected service. A successful response only establishes that the page loaded.
- **Connection stability** on Android checks up to 12 replies in a foreground session of at most 60 seconds. It reports consecutive unverified requests and the median change between adjacent verified times. These timings include the server. They cannot measure radio packet loss. Switching networks cancels the run.
- **Report** keeps phone checks, imported observations and manual delivery results separate. Android includes a summary of any completed placement and stability checks. Android previews the export time and lets you include imported device readings. The original code, source image, account and calendar titles stay private. On iOS you can preview and share calendar notes and ICS counts separately.

## Accessibility in 0.8.0

With larger text, the home screen stacks shortcuts and moves timing results outside the gauge. On Android, swipe the bottom tab strip horizontally if the labels need more room. The selected history rows expose their checked state to accessibility services. Both apps give the response chart a text equivalent with each request number and its timing or failure. Android updates the gauge in steps. On iOS, Reduce Motion turns off the gauge animation.

## Compare phone checks on Android 0.7

Turn on **Settings → Keep up to five phone checks** before running two checks. Open **Report** and select two rows. The arrow runs from the earlier check to the later one. Compare verified replies first. A lower median with fewer replies can hide timeouts. A dash means no verified timing was available. Older text summaries remain readable until they roll out of history.

Preview the current report or the selected comparison separately. Tap the preview text to copy it. The comparison includes only reply counts, median times and differences. Neither Android export includes timestamps, the display model or network identifiers. Turning history off clears both the summaries and comparison data.

## Display settings on Android 0.6.1

Open **Tools → Read display settings**. Photograph the network page or select a screenshot. Keep passwords and QR codes out of view. Check the IPv4 address, gateway and DNS against the display before tapping **Confirm and check**. You can also type them in. Missing or conflicting labels stay blank. These checks explain common address problems before any optional Ping. Confirmed values stay in memory until the comparison is cleared or the network changes.

The bundled [ML Kit recognizer](https://developers.google.com/ml-kit/vision/text-recognition/v2/android) processes the image locally. Wi-Fi Doctor deletes its temporary camera copy after processing or cancellation. Your source image stays with your camera or photo provider. Images and addresses are excluded from reports. [ML Kit](https://developers.google.com/ml-kit/terms) may send usage and diagnostic data to Google. Debug builds include a sample image for trying the flow.

## Bluetooth services on Android 0.6.0

Open **Tools → Bluetooth services** beside the display. Put the display on its setup screen and tap **Start search**. This 15-second check works before the display joins Wi-Fi. Android 12 and later request Nearby devices access. Older Android versions require location permission and Location services. Android may filter some beacons. See [Android Bluetooth permissions](https://developer.android.com/develop/connectivity/bluetooth/bt-permissions).

| What appears | What to do |
| --- | --- |
| A service ID | Compare it with the manufacturer's setup documentation. Multiple devices can share an ID and one device can announce several services. |
| Bluetooth activity without IDs | The phone heard a broadcast without a usable service identifier. Continue in the manufacturer's app. |
| No services | Check Bluetooth, move closer and reopen setup. Some displays stop advertising after setup. |

Only the first 64 distinct service IDs appear. No pairing, device connection, battery reading or Wi-Fi login takes place. The app keeps no device names, hardware addresses or service payloads from the scan. Closing the sheet or leaving the app clears the results. Service IDs stay out of reports. To verify the display actually receives updates, send a new photo or event.

## LAN services

On Android 0.10.2-dev, **Devices → LAN services** listens for HTTP, HTTPS, device information, Android TV and Cast announcements through DNS-SD. A standard SSDP request can also find UPnP root devices. Duplicate SSDP replies from one address collapse into one entry. The count is services, not unique displays. The app does not open announced links. Use the manual IP check if the display stays silent. Names and addresses remain local.

### iOS and older Android builds

Open **Check**, **Devices** or **Settings** and choose **Nearby Devices**. Connect the phone to the same Wi-Fi as the display. Tap **Start search** for a 15-second check. You can stop early or repeat the search after changing networks.

<p align="center">
  <a href="docs/screenshots/ios-nearby.webp"><img src="docs/screenshots/ios-nearby.webp" width="34%" alt="iOS Nearby Devices ready to search in dark mode"></a>
  &nbsp;
  <a href="docs/screenshots/android-nearby.webp"><img src="docs/screenshots/android-nearby.webp" width="34%" alt="Android Nearby Devices ready to search on a network with unconfirmed internet access"></a>
</p>

*Nearby Devices before a search on iOS and Android. A local search can work even when Android has yet to confirm internet access.*

| Result | What it tells you |
| --- | --- |
| AirPlay or Google Cast name | A service advertised that name during the search. One screen can offer both. Confirm the physical display by sending a fresh photo or event through its own app. |
| No services found | Many frames support neither protocol. Guest Wi-Fi may also hide devices from each other. Check delivery on the screen before resetting anything. |
| Search incomplete or access blocked | Check app permissions and the Wi-Fi route. Retry after a change. One service can still appear if the other search fails. |
| Search stopped | You ended the check early. The list shows the last results received. |
| Connection changed | Previous names have been cleared. Start again on the new connection. |

On iPhone, allow **Local Network** when prompted. The separate location permission for Wi-Fi identity is optional. Android uses system service discovery. With target SDK 36 the system may allow access without a Nearby Devices prompt. Revisit local network permissions before targeting SDK 37.

Only announced service names are displayed. The app never connects to those services. Closing the page or backgrounding the app clears the names. They stay out of history and reports. See the [local network checks](docs/nearby-checks.md) for test steps and platform references.

## What's native

| Capability | iOS 17+ | Android 8+ |
| --- | --- | --- |
| Interface | SwiftUI TabView, NavigationStack, searchable list, Form, Charts | Kotlin, Jetpack Compose Material 3, NavigationBar, search field, menus, Switch |
| Phone route | Network.framework path monitor, interface, IPv4 address and subnet mask, IPv6 addresses, gateway, system DNS, MTU, Low Data Mode and metering when available | ConnectivityManager default network callback, IP addresses, gateway, DNS, MTU when reported, validation and sign-in indication, Wi-Fi settings shortcut |
| Radio | Optional network name and security on a signed iPhone. No inferred frequency or signal | Frequency, band guidance and RSSI when Android 12+ exposes WifiInfo |
| Site check | Ephemeral URLSession, cellular disabled. Expand Requests for HTTP status, DNS, connection, TLS and first-byte timings when available | Requests bound to the selected active Wi-Fi Network |
| Nearby Devices | Bonjour via NWBrowser on Wi-Fi | Android NSD bound to the active Wi-Fi network on Android 13+, system discovery on older versions |
| Sharing | ShareLink | ACTION_SEND chooser |

**On the phone** — model search, band labels, the phone check, hotspot comparison, reports, sharing and settings use native controls. The index and comparison work offline. The six-request check needs a network connection. VPNs can obscure the active route.

**On SmartFrameLab** — model notes, source links, regional filters and router instructions open in a dismissible sheet using WKWebView on iOS and Android WebView on Android. Close it to continue the same comparison. If the site is unavailable, retry later. The apps do not bundle copies of those guides.

## How the check works

<p align="center">
  <a href="docs/screenshots/android-network.webp"><img src="docs/screenshots/android-network.webp" width="31%" alt="Android network settings with radio details, IP, gateways, DNS and copy controls"></a>
  &nbsp;
  <a href="docs/screenshots/android-devices.webp"><img src="docs/screenshots/android-devices.webp" width="31%" alt="Android device search with band filters and the A–Z index"></a>
  &nbsp;
  <a href="docs/screenshots/ios-settings.webp"><img src="docs/screenshots/ios-settings.webp" width="31%" alt="iOS settings with theme control, About links and GitHub license notices"></a>
</p>

*Android network details and device filters alongside iOS settings. Network values are examples.*

<p align="center">
  <a href="docs/screenshots/android-results.webp"><img src="docs/screenshots/android-results.webp" width="34%" alt="Five verified replies and a gap in the response chart"></a>
  &nbsp;
  <a href="docs/screenshots/android-requests.webp"><img src="docs/screenshots/android-requests.webp" width="34%" alt="Request details showing the fourth request timed out"></a>
</p>

*An Android check with one timeout. The gauge tracks completed requests. The gap marks a timeout. Only the five verified replies count toward the median.*

Tap **Current Wi-Fi** or **Network details** for addresses, gateway and DNS. **API test** opens the single-request tool. After a check, **Request details** shows the individual replies. With local history enabled, tap **Last check** to open the report.

Android may require precise location permission and enabled location services to reveal the network name. The app does not read coordinates. Tap a copy icon to put selected details on your local clipboard. Take care when pasting network details.

**Test a service** sends one Wi-Fi GET to the HTTPS endpoint you enter. Use a public health path without credentials, query parameters or fragments. Redirects are not followed. Status, response content type and elapsed time are separate from the six checks. Custom URLs and results stay out of history and shared reports. About links open in your browser.

A tap starts six sequential HTTPS GETs to [the website check file](https://smartframelab.com/wifi-check.txt). Only HTTP 200 responses with the expected smartframelab-wifi-ok body count. iOS uses a three-second resource timeout. Android uses three-second connect and read timeouts. The chart uses successful timings, with gaps for missing replies. The median uses the middle successful value or the integer mean of the middle pair. HTTP timing includes service latency and can include connection setup. It cannot measure radio quality, ISP speed or a display's activation latency. A site outage or missing check file can also produce zero replies.

### Read a result

| Result | What to do |
| --- | --- |
| 6 of 6 verified | The phone reached the check file on every attempt. The display uses its own connection. |
| Some requests failed | Read the verified count first. A fast median can come from a single reply. Repeat in the same spot. |
| Unexpected response | Check for a network sign-in page in a browser. A redirect or an unexpected page alone cannot confirm a captive portal. |
| HTTP error | The endpoint returned an error status. Try again later before changing router settings. |
| Timed out or unreachable | Try another website on the same Wi-Fi. A failed check alone cannot identify the cause. |

A detected route change clears the active run. Start again on the new connection. Android also pauses checks when its system reports a required network sign-in. iOS relies on observable path changes and may miss a switch between similar networks.

On iPhone, **Show network name and security** can request precise location permission while the app is in use. iOS gates access to Wi-Fi identity behind this permission. The app does not request coordinates. You can decline and still run the check. Network names and local addresses stay out of shared reports. The simulator uses the Mac connection and cannot show radio details. A reused HTTPS connection may have no new DNS or TLS timing.

You can keep up to five timestamped check summaries in Settings. Turn history off to clear them. Network addresses and nearby service names stay out of saved summaries.

No account, analytics SDK, password collection or background test. Each web request exposes ordinary connection metadata such as the source IP to the receiving service. Opening a model link passes its public name in `q`. The router sheet selects the public name on the page. The site and its normal web storage policies apply while browsing. No report answers are sent to the site. The iOS development build shares a phone summary, manual results, any confirmed imported summary, guidance and the tool URL. It omits the model name. The receiving app controls shared copies. Preferences use system defaults or private preferences, subject to platform backup rules.

## Build locally

The Android app packages [the signed Agent](android/offline/DisplayAgent.apk) by default. The build checks its SHA-256 digest. To refresh it, verify the new release certificate, replace the file and update the pinned digest in the phone build script together. The runtime installer independently checks the package name and signing certificate. The optional offlineAgentDir Gradle property accepts only an identical copy.

- iOS. Open ios/WifiDoctor.xcodeproj in Xcode, select WifiDoctor and an iOS 17+ simulator. For a physical device, use a signing team and profile with the Access WiFi Information capability.
- Android. Open android/ in Android Studio with SDK 36, a compatible bundled JDK and Gradle wrapper support. Set ANDROID_HOME or local.properties. The first build needs access to the Gradle, Google and Maven repositories.
- The catalog ships in both phone apps. The standalone Android agent contains no catalog. No website checkout, API keys or Node runtime are required for app builds.

~~~sh
xcodebuild -project ios/WifiDoctor.xcodeproj -scheme WifiDoctor -destination 'generic/platform=iOS Simulator' CODE_SIGNING_ALLOWED=NO build
(cd android && ./gradlew :app:assembleDebug :app:testDebugUnitTest :agent:assembleDebug :agent:testDebugUnitTest)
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

[Explore the proposed Android workflow](docs/diagnostic-workflow.md) for the four main screens, phone-only checks, optional display access and reusable diagnostic presets. The versions below track existing work and release gates.

**December 20, 2026 · Android field check** — On a Samsung Galaxy S23 Ultra (SM-S9180), all six requests reached SmartFrameLab over home Wi-Fi. Selecting **This phone hosts the hotspot** skipped the hotspot probe. To check the display itself, send a new photo or calendar event and look for it on the screen.

### Android 0.5.1 development preview

Open **Tools → Compare locations**. Hold your phone still beside the router, then repeat at the display with the phone in the same orientation. Each measurement takes six readings two seconds apart. Android may repeat cached values. At least four valid readings are required for a median. For example, −65 dBm at the display versus −45 dBm at the router means a 20 dB drop at the phone.

Changing Wi-Fi routes or channels prevents a direct comparison. A mesh access point can still change on the same channel. For a delivery check, place the display at the measured spot and send a new photo or event. Otherwise leave delivery unchecked. A successful remeasurement resets delivery for that spot. The comparison stays in memory until cleared or the app process ends. In 0.9.6-dev the Android report includes the two phone readings. Known access point changes block a direct comparison, including a same-channel change. If Android withholds access point details, the report flags that uncertainty.

### Android 0.5.0 development preview

Open **Tools → Nearby Wi-Fi → Compare a display**. Search by brand or model, select the exact variant, then tap **Check nearby Wi-Fi**. If you already chose a model in Devices, tap its name to try another. This temporary choice leaves your hotspot comparison intact until you explicitly apply the new display.

Read the result under your own network name. For example, a phone connected at 5 GHz can still see a 2.4 GHz radio with the same name. On that network an Aura Carver can show a 2.4 GHz match while an Aura Aspen shows both bands. The summary at the top counts all nearby readings, including other networks.

Only readings from the last 60 seconds count. If the manufacturer lists only 2.4 GHz without ruling out 5 GHz, a 5 GHz reading alone stays inconclusive. Unknown models receive no inferred band support. Check security requirements separately, especially for WPA3 or enterprise sign-in. Confirm delivery on the actual display with a new photo or event.

### Android 0.4.2 development preview

In **Tools → API test**, select **Use SmartFrameLab test URL** or enter a public HTTPS health endpoint. Tap **Send GET**. Each check opens a fresh connection on the phone’s selected Wi-Fi route. DNS can come from Android’s cache. **Not measured** means the client saw no separate timing event, as can happen with a proxy. TCP includes proxy setup where applicable. TLS covers the secure handshake and HTTP runs from sending request headers through receiving response headers. Total time includes client overhead.

A 404 means a server replied. Check the path before changing router settings. If a stage fails, later stages show **Skipped**. Tap **Cancel** to stop. The results describe this phone’s request and cannot confirm delivery to a calendar.

### Android 0.4.1 development preview

Open **Tools → Nearby Wi-Fi** and tap **Check nearby Wi-Fi** beside the display. Android requires precise location permission and Location services for this check. The app reads Wi-Fi results locally, without requesting coordinates. Closing the sheet clears its readings. Network names stay out of reports.

The summary counts observations from named networks in the last minute. Expand your search by moving closer to the router and checking again. If the phone sees only 5 GHz under your Wi-Fi name, check whether your router offers 2.4 GHz for your display. A name can be shared by several access points. Android can limit refreshes, so check each reading’s age before drawing conclusions.

**December 21, 2026 · Galaxy S23 Ultra** — A foreground check returned 2.4 GHz readings on channels 1, 6 and 11. The app matched the phone’s network name and displayed WPA2/WPA3 Personal. The results were marked stale after a minute.

### Phone signal chart (Android 0.4.0)

<img src="docs/screenshots/android-tools.webp" width="265" alt="Tools showing Android emulator signal at −50 dBm on channel 6">

*Android emulator with a simulated access point.*

Open **Tools** beside the display. Watch the phone’s signal for a minute, tap **Pause**, then move closer to the router and tap **Restart**. A change from −75 to −55 dBm means the phone sees a stronger signal. Try delivering another photo at each location to see whether the display benefits too.

The chart samples Android’s latest reading every two seconds while the page is in the foreground. Android may repeat cached readings. Missing readings leave gaps. Leaving the page, restarting the trace or changing networks clears the window. The chart stays in memory and contains only elapsed time and signal strength.

**Network details** shows the frequency, channel, Wi-Fi generation, security mode and transmit/receive link rates where Android provides them. Link rates describe the wireless connection to the access point. Internet speeds can be much lower. A missing field tells you nothing about the display’s capabilities.

### Development sequence

Android leads the diagnostic work. The native iOS app keeps its own navigation and adds checks where iOS provides the relevant data. The tools work without vendor SDKs, device debugging access or router credentials.

| Version | Progress | What you can check |
| --- | --- | --- |
| 0.1–0.3 | Public preview | Model lookup, phone requests, nearby AirPlay and Cast services, hotspot comparison, reports and appearance settings. |
| 0.4.0 | Android 0.8.0 | Tools tab, live 60-second phone signal chart, channel, standard, security and link rates. |
| 0.4.1 | Android 0.8.0 | With permission, group nearby Wi-Fi results by network name and compare bands, channels and security. Show result age and handle incomplete or stale scans. |
| 0.4.2 | Android 0.8.0 | DNS, TCP, TLS and HTTP timings for one HTTPS service, with skipped stages and failure guidance. |
| 0.5 | Android 0.8.0 | Compare observed Wi-Fi settings with a model’s published capabilities. Mark unknowns and distinguish estimates from a successful connection. |
| 0.5.1 | Android 0.8.0 | Compare signal at two display locations and record delivery at each spot. |
| 0.6 | Android 0.8.0 | Offer a user-initiated check for publicly advertised Bluetooth LE services. |
| 0.6.1 | Android 0.8.0 | Read a display’s network status screenshot on device and let the owner confirm the extracted values. |
| 0.7 | Android 0.8.0 | Compare saved sessions and preview a redacted export. |
| 0.8 | Public preview | Adaptive layouts and chart descriptions on both platforms. TalkBack and VoiceOver listening tests remain open. |
| 0.8.1 | In development build | Separate new events, new photos and first activation. Clear results on a change of context. |
| 0.9.0 | Android and iOS | Trace a calendar change and compare manual observations. |
| 0.9.1 | Android and iOS | Check a local ICS export without importing events. |
| 0.9.2 | Web and phone builds | Run a browser check on the screen and review its QR code on the phone. |
| 0.9.3 | Android | Check short-term reply stability and changes between access points. |
| 0.9.4 | Android | Open the selected provider’s public status page and compare delivery. |
| 0.9.5 | Android and iOS | Review a limited summary before sharing. |
| 0.9.6 | Android | Separate Display Agent APK for screens where installation is allowed. |
| 0.9.7–0.9.10 | Android | Device details, sensors, five-site paths, microphone and camera availability. |
| 0.10.0 | Android development | Phone-first diagnosis, USB Host and interface inventory. |
| 0.10.1 | Android development | Wireless pairing, model and Agent version checks. USB access and device details. Physical cable validation pending. |
| 0.10.2 | Experimental | Signed offline install and update. On-device version comparison and managed removal remain open. |
| 0.10.3 | Partial | Agent result file handoff via removable storage. Automatic USB return remains open. |
| 0.11.11 | Android development | Manage user apps, export APKs and install from the phone. |
| 0.11.10 | Android development | Text and PNG sharing, connection cards and standalone device tools. |
| 0.11.9 | Android development | Adaptive display dashboard and quick controls. |
| 0.11.8 | Android development | Standalone network and system details with Wi-Fi and Bluetooth controls. |
| 0.11.7 | Android development | Live resource meters and compact settings on the display. |
| 0.11.6 | Android development | Device tool shortcuts, Wireless and USB tabs, local and remote display exit. |
| 0.11.5 | Android development | Compact device view, shared files, APK confirmation, typed checks and portal diagnostics. |
| 0.11.4 | Android development | Connected device details, network diagnostics, searchable packages and read-only terminal. |
| 0.11.3 | Android development | Network checks without calendar or photo delivery tasks. |
| 0.11.2 | Android development | Device diagnostics, connected-first transport selection and optional wireless reconnection. |
| 0.11.1 | Android development | Built-in signed Agent, explicit reinstall and wireless display diagnostics. |
| 0.11.0 | Android development | Four main destinations, guided checks, grouped tools and foreground wireless sessions. Synchronized measurements remain open. |
| Field validation | Open | [Run a multi-brand calendar and network test](docs/field-validation.md) before recommending these builds. |
| 1.0 | Planned | Verify clean builds, data rights, security policy, privacy disclosures and signed distribution. |

Address sweeps, port scans, remote control, background monitoring and first-party telemetry are outside this roadmap.

## Wi-Fi Doctor coverage · 2026-12-21

[Web checker](https://smartframelab.com/tools/wifi-compatibility/) · [Hotspot walkthrough](https://smartframelab.com/guides/digital-frame-wifi-hotspot/)

| Searchable entries, including individual variants | Count |
| --- | ---: |
| Total | 110 |
| Confirmed dual band | 24 |
| Confirmed single band | 7 |
| 2.4 GHz listed, 5 GHz unclear | 7 |
| Band unknown | 72 |
| Router and provider names | 35 |
| Markets in the SmartFrameLab web catalog | 13 |

Only 31 of the 110 entries have a definite single or dual band classification. A shared companion app cannot establish a specific model's radio. These numbers describe catalog coverage. A physical test must identify the model and firmware separately.

## Manufacturer submissions

Make a digital calendar or photo frame? You can [open a pull request](https://github.com/smartframelab/calendar-wifi-doctor/compare) to add a model or correct its Wi-Fi details. Fork this repository, copy [the device template](devices/TEMPLATE.md) to a new file such as `devices/example-display-d15-us.md`, and fill it in. Include one model and region per file. Link to a public manual or specification sheet that names the exact model.

A sample submission for a fictional device follows. Replace the example URL with your own evidence.

| Field | Example |
| --- | --- |
| Manufacturer and relationship | Example Display Co. · product support team |
| Product and model | Dayboard 15 · D15-US, hardware revision B |
| Market and firmware | United States · 1.4.2 |
| Wi-Fi bands | 2.4 GHz and 5 GHz |
| Security and setup | WPA2-Personal · pair in the Dayboard app |
| Source and date | `https://example.com/d15-us/manual.pdf` · page 8 · 2026-12-20 |
| Requested change | Add the US model. The older D15-A uses a different radio. |

If a manual mentions only 2.4 GHz, leave 5 GHz unknown unless the manufacturer explicitly rules it out. Omit customer details, network names, credentials, serial numbers and private documents. SmartFrameLab reviews submissions before updating the [web catalog](https://smartframelab.com/tools/wifi-compatibility/) and refreshing the app index. Please leave the generated catalog unchanged.

For app bugs, include the OS version, expected behavior and steps to reproduce. Remove private data from screenshots.

## License

SmartFrameLab’s original Wi-Fi Doctor code uses the [MIT + NO CLAUDE License (MITNC-1.0)](LICENSE), identifier LicenseRef-MITNC-1.0. It excludes Anthropic, PBC and other excluded parties defined in the license. See the [author’s explanation](https://github.com/the-shop/mitnc).

Third-party materials retain their own terms. The GitHub mark comes from [Primer Octicons](https://github.com/primer/octicons) under MIT. The phone apps and Android agent include [license notices](shared/Notices.txt). The [read-only price dataset](https://github.com/smartframelab/digital-frame-price-data) remains a separate project.
