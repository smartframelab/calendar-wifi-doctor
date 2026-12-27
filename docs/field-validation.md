# Calendar Doctor field validation

Phone connectivity, a screen request and an event appearing on the wall are three different observations. A successful phone check alone cannot close a case. The development builds have no physical display results attached.

## Before a run

Use a calendar and test network you control. Record the model and firmware locally. Use a throwaway event with no attendees, location or personal information. Check the source web calendar and the screen clock before timing. Keep devices in place, change one variable at a time and undo the change. Avoid factory resets. Delete the temporary event and check the next occurrence before leaving.

## What to observe

| Case | Required observations | When to stop |
| --- | --- | --- |
| First setup | Enter the outcome on home Wi-Fi. If needed, try a protected hotspot. | Stop on successful activation. Keep pairing and start a separate delivery test. |
| Event delivery | Create an event. Check source, companion app where available and display. Move one occurrence, check next week, then remove the test. | Record pending separately from failure. Try a screen edit only on an account that grants write access. |
| Home and hotspot | Run one new event per network in the same calendar. Return to the original Wi-Fi. | If the phone supplies the hotspot, skip its Wi-Fi probe. Record display delivery separately. |
| Connection changes | Check a dual-band network, guest Wi-Fi, a sign-in page and a VPN separately. Start a stability check and change networks. | Cancel on a route change. Count missing radio metadata as unknown. An HTTP login page must never count as a verified reply. |
| Screen import | Use a browser-capable screen or a permitted Android installation. Generate the QR code and check the count on the phone. | Test an expired code and an unrelated QR. Neither should be accepted. A permission denial must leave manual entry available. |
| Privacy and accessibility | Check denial and recovery, system language and a stored override, large text, TalkBack and VoiceOver. Inspect the whole share preview. | Block the release on a secret, an address, a raw test code, a calendar title or an inaccessible critical action. |

For the calendar cases, choose at least two different brands. Examples in the index include Skylight Calendar 2 and Cozyla Calendar+. Select a supported account connection for each exact model. The independent agent needs a display that allows Android app installation. Do not try to unlock a restricted device. Run the browser case on a device that permits browsing.

## Record the results privately

Copy the example below to a file outside the repository. It is incomplete by design. Add one entry per physical calendar. Use a local evidence reference that identifies a redacted record. Keep notes, screenshots, identifiers and credentials out of source control. A case passes when the app correctly handles the observed outcome, even when the display cannot connect.

~~~json
{
  "displays": [
    {
      "brand": "",
      "model": "",
      "firmware": "",
      "date": "",
      "evidence": "",
      "activation": false,
      "event": false,
      "hotspot": false,
      "cleanup": false
    }
  ],
  "checks": {
    "browserImport": false,
    "androidAgent": false,
    "routeChange": false,
    "guestAndPortal": false,
    "vpn": false,
    "permissionRecovery": false,
    "talkBack": false,
    "voiceOver": false,
    "redaction": false
  }
}
~~~

Run `node scripts/check-field.mjs /path/to/private-record.json`. The checker reports missing evidence without printing its contents. It cannot authenticate a field observation. Passing this check still leaves human review, signing and release approval.

## Reproduce software checks

Use the [build commands](../README.md#build-locally). For a same-image round trip, save the Display Check canvas as a PNG and its code as a sibling .txt file with the same basename. Set `SFL_TEST_WEB_QR` to the absolute PNG path for both the Android unit tests and the Swift test executable. Use a three-reply browser sample. The fixture uses the encoded timestamp to test parsing. Live imports always use the phone clock. Set `SFL_TEST_QR=1` for the additional Core Image round trip on macOS.

To verify the public marker from a developer machine, run `SFL_LIVE_CHECK=1 ./gradlew :agent:testDebugUnitTest --rerun-tasks` from the Android directory. This sends three requests to SmartFrameLab. The result describes the developer machine only.
