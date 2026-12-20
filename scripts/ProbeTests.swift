import Foundation

@main struct ProbeTests {
  @MainActor static func main() async {
    precondition(NearbyOutcome.finished(denied: true, unavailable: true, count: 0) == .restricted)
    precondition(NearbyOutcome.finished(denied: false, unavailable: true, count: 1) == .limited)
    precondition(NearbyOutcome.finished(denied: false, unavailable: false, count: 0) == .empty)
    precondition(NearbyOutcome.finished(denied: false, unavailable: false, count: 1) == .found)
    precondition(NearbyOutcome.stopped.title != NearbyOutcome.empty.title)
    precondition(
      ProbeResult.reportLine("Home", "Worked", nil)
        == "Home\nPhone · No step check\nDisplay · Worked")
    precondition(
      ProbeResult.reportLine("Hotspot", "Failed", "6 of 6 verified")
        == "Hotspot\nPhone · 6 of 6 verified\nDisplay · Failed")
    precondition(ProbeResult.serviceURL("https://example.com/health") != nil)
    for invalid in [
      "http://example.com", "https://user:pass@example.com", "https://example.com/?token=1",
      "invalid",
    ] {
      precondition(ProbeResult.serviceURL(invalid) == nil)
    }
    let body = Data("smartframelab-wifi-ok\n".utf8)
    precondition(ProbeResult.accepts(200, body))
    for status in [204, 301, 302, 403, 500] { precondition(!ProbeResult.accepts(status, body)) }
    precondition(!ProbeResult.accepts(200, Data("Sign in".utf8)))
    precondition(!ProbeResult.accepts(200, body + Data(repeating: 32, count: 64)))
    precondition(ProbeResult.median([nil, nil]) == nil)
    precondition(ProbeResult.median([80, nil, 10, 23, nil, 30]) == 26)
    precondition(ProbeResult.median([80, nil, 10, 23]) == 23)
    let timeout = await Attempt.measure { throw URLError(.timedOut) }
    let offline = await Attempt.measure { throw URLError(.notConnectedToInternet) }
    precondition(timeout == .timeout && offline == .unavailable)
    for (code, data, expected) in [
      (302, body, Attempt.unexpected), (200, Data("Login".utf8), .unexpected),
      (503, body, .siteError),
    ] {
      let attempt = await Attempt.measure {
        (
          data,
          HTTPURLResponse(
            url: ProbeResult.endpoint, statusCode: code, httpVersion: nil, headerFields: nil)!
        )
      }
      precondition(attempt == expected)
    }
    let mixed: [Attempt] = [
      .timeout, .verified(32), .verified(71), .unavailable, .verified(45), .timeout,
    ]
    precondition(
      ProbeResult.summary(mixed) == "3 of 6 verified · 45 ms median · 2 timed out · 1 unreachable")
    precondition(ProbeResult.guidance(mixed) != nil)
    precondition(ProbeResult.guidance([.verified(20)]) == nil)
    precondition(ProbeResult.summary([.timeout]).contains("median") == false)
    let now = Date()
    precondition(ConnectionDetails.duration(now, now.addingTimeInterval(0.027)) == 27)
    precondition(ConnectionDetails.duration(nil, now) == nil)
    precondition(ConnectionDetails.duration(now, now.addingTimeInterval(-1)) == nil)
    precondition(ConnectionDetails.failure(URLError(.cannotFindHost)) == "DNS failure")
    precondition(ConnectionDetails.failure(URLError(.secureConnectionFailed)) == "TLS failure")
    precondition(ConnectionDetails(status: 404).result == "HTTP 404")
    let doctor = Doctor()
    doctor.start()
    precondition(!doctor.running && doctor.attempts.isEmpty)
    print("Swift probe tests passed")
  }
}
