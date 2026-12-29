# Nearby Devices checks

Use a test network and an English-language device. Keep service names, network addresses and permission screenshots out of public test artifacts.

## Automated smoke check

Install the preview and connect to Wi-Fi. On a physical device grant access first. Run `maestro --device <device-id> test scripts/nearby.yaml`. The flow checks manual stop, retry, automatic completion and clearing on close. A completed search can have zero results. This flow cannot establish that a receiver is reachable.

## Field checks

1. Disconnect Wi-Fi. Open LAN services on Android or Nearby Devices on iOS and confirm search stays disabled. Reconnect and verify the action becomes available.
2. On a fresh iPhone installation, open the page without starting discovery. The local network alert should wait until search. Deny access, then allow Local Network in Settings and retry. Leave precise location disabled.
3. Use a known HTTP, HTTPS, Cast or UPnP service on Android, or an AirPlay or Cast receiver on iOS. Confirm the appropriate service appears. A single receiver offering both protocols can produce two rows. Stop and verify the service list stops updating.
4. Change networks or background the app mid-search. Previous names should disappear. Close the page, reopen it and inspect a shared report for accidental names or addresses.
5. Repeat on guest Wi-Fi with client isolation. A missing service is inconclusive. Use a fresh photo or calendar event to check the display independently.
6. Try larger fonts, dark mode and a screen reader. Check that the Done and Stop search controls remain accessible.

## Platform notes

- [Apple local network privacy](https://developer.apple.com/documentation/technotes/tn3179-understanding-local-network-privacy)
- [Android network service discovery](https://developer.android.com/develop/connectivity/wifi/use-nsd)
- [Android local network permission](https://developer.android.com/privacy-and-security/local-network-permission)

## Preview images

Both images were captured before discovery. The iOS PNG was 1206 × 2622 and 269,645 bytes. The WebP is 640 × 1392 and 45,708 bytes. The Android PNG was 1080 × 1920 and 162,403 bytes. The WebP is 640 × 1138 and 42,276 bytes.
