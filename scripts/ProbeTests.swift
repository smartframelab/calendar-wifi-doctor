import Foundation
import CoreImage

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
    let activation = DeliveryTask.activation
    precondition(activation.stages(hosting: false, answers: [0, 0, 0]) == [0, 1])
    precondition(activation.stages(hosting: true, answers: [0, 0, 0]) == [1, 0])
    precondition(activation.stages(hosting: false, answers: [1, 0, 0]) == [0])
    precondition(activation.stages(hosting: true, answers: [0, 1, 0]) == [1])
    precondition(activation.stages(hosting: false, answers: [2, 1, 0]) == [0, 1])
    precondition(activation.activated([2, 1, 0]) && !activation.activated([0, 2, 1]))
    precondition(DeliveryTask.event.stages(hosting: true, answers: [1, 1, 0]) == [1, 0, 2])
    precondition(DeliveryTask.photo.stages(hosting: false, answers: [1, 1, 0]) == [0, 1, 2])
    precondition(!DeliveryTask.event.instruction.lowercased().contains("photo"))
    var trial = CalendarTrial()
    trial.mode = .twoWay
    precondition(trial.summary == nil)
    trial.begin(at: 10)
    trial.record(.confirmed, at: .screen, now: 11)
    precondition(trial.summary == nil)
    trial.record(.confirmed, at: .source, now: 12)
    trial.record(.waiting, at: .screen, now: 14)
    precondition(trial.elapsed[.screen] == 4 && !trial.available(.writeBack))
    precondition(trial.summary!.contains("Not seen yet") && !trial.summary!.contains(trial.marker))
    trial.record(.confirmed, at: .screen, now: 17)
    precondition(trial.elapsed[.screen] == 7 && trial.available(.writeBack))
    trial.record(.failed, at: .writeBack, now: 23)
    precondition(trial.advice.contains("write access"))
    trial.record(.untested, at: .source, now: 24)
    precondition(trial.summary == nil && trial.elapsed.isEmpty)
    precondition(trial.needsCleanup)
    trial.record(.confirmed, at: .remove, now: 25)
    precondition(!trial.needsCleanup)
    var feed = CalendarTrial()
    feed.mode = .readOnly
    feed.begin()
    precondition(!feed.needsCleanup && !feed.steps.contains(.move) && !feed.steps.contains(.writeBack))
    precondition(!feed.available(.remove))
    var incoming = CalendarTrial()
    incoming.mode = .oneWay
    precondition(!incoming.steps.contains(.writeBack) && incoming.steps.contains(.remove))
    let calendar = """
      BEGIN:VCALENDAR
      VERSION:2.0
      BEGIN:VEVENT
      UID:repeat
       ed
      RRULE:FREQ=WEEKLY
      DTSTART;TZID=Europe/Berlin:20260201T090000
      END:VEVENT
      BEGIN:VEVENT
      UID:repeated
      RECURRENCE-ID:20260201T090000
      STATUS:CANCELLED
      END:VEVENT
      BEGIN:VEVENT
      UID:repeated
      DTSTART:20260201T090000
      END:VEVENT
      BEGIN:VEVENT
      DTSTART;VALUE=DATE:20260201
      DTEND;VALUE=DATE:20260201
      END:VEVENT
      END:VCALENDAR
      """
    for source in [calendar, calendar.replacingOccurrences(of: "\n", with: "\r\n")] {
      let parsed = CalendarFileSummary.parse(Data(source.utf8))!
      precondition(parsed.events == 4 && parsed.exceptions == 1 && parsed.cancelled == 1)
      precondition(parsed.missing == 1 && parsed.dates == 1 && parsed.recurring == 1)
      precondition(parsed.repeated == 1 && parsed.floating == 1)
      precondition(parsed.summary.contains("Events · 4"))
      for detail in ["repeated", "Europe/Berlin", "20260201"] {
        precondition(!parsed.summary.contains(detail))
      }
    }
    precondition(CalendarFileSummary.parse(Data("BEGIN:VCALENDAR\nEND:VEVENT\nEND:VCALENDAR".utf8)) == nil)
    precondition(CalendarFileSummary.parse(Data(repeating: 65, count: CalendarFileSummary.maxBytes + 1)) == nil)
    let code = "SFL1:A:1800000000:2:125:2:W:24:68:CAFEBABE"
    let stamp = 1_800_000_000
    let receipt = DisplayReceipt.parse(" " + code + "\n", now: stamp)!
    precondition(receipt.band == 24 && receipt.strength == 68 && receipt.verified == 2)
    precondition(receipt.summary.contains("2/3") && receipt.summary.contains("125 ms"))
    for secret in ["CAFEBABE", "1800000000", "SFL1", "GHz", "68"] {
      precondition(!receipt.summary.contains(secret))
    }
    precondition(receipt.fresh(now: stamp - 60) && !receipt.fresh(now: stamp - 61))
    precondition(receipt.fresh(now: stamp + 599) && !receipt.fresh(now: stamp + 600))
    let empty = "SFL1:W:1800000000:0:-1:0:U:0:0:A0000000"
    precondition(DisplayReceipt.parse(empty, now: stamp)?.summary.contains("ms") == false)
    for invalid in ["https://example.org/", code + ":https://example.org/", "x" + code,
                    code + String(repeating: " ", count: 88),
                    empty.replacingOccurrences(of: ":-1:", with: ":0:"),
                    empty.replacingOccurrences(of: ":0:U:", with: ":1:U:"),
                    code.replacingOccurrences(of: ":A:", with: ":W:"),
                    code.replacingOccurrences(of: ":W:", with: ":E:"),
                    code.replacingOccurrences(of: ":68:", with: ":127:"),
                    code.replacingOccurrences(of: ":125:", with: ":0125:"),
                    code.replacingOccurrences(of: ":125:", with: ":-1:"),
                    code.replacingOccurrences(of: ":24:", with: ":3:"),
                    code.replacingOccurrences(of: "CAFEBABE", with: "cafebabe")] {
      precondition(DisplayReceipt.parse(invalid, now: stamp) == nil)
    }
    var history = ReceiptHistory()
    precondition(!history.accept(receipt, now: stamp + 600))
    precondition(history.accept(receipt, now: stamp))
    precondition(!history.accept(receipt, now: stamp + 5))
    precondition(DisplayReceipt.fromImage(Data(code.utf8), now: stamp) == nil)
    // The image round trip requires access to the host's graphics services.
    if ProcessInfo.processInfo.environment["SFL_TEST_QR"] == "1" {
      let qr = CIFilter(name: "CIQRCodeGenerator", parameters: ["inputMessage": Data(code.utf8)])!
        .outputImage!.transformed(by: CGAffineTransform(scaleX: 12, y: 12))
      let sample = qr.composited(over: CIImage(color: .white).cropped(to: qr.extent.insetBy(dx: -50, dy: -50)))
      let png = CIContext(options: [.useSoftwareRenderer: true]).pngRepresentation(
        of: sample, format: .RGBA8, colorSpace: CGColorSpace(name: CGColorSpace.sRGB)!)!
      precondition(DisplayReceipt.fromImage(png, now: stamp)?.summary == receipt.summary)
      print("Display QR image round trip passed")
    }
    if let path = ProcessInfo.processInfo.environment["SFL_TEST_WEB_QR"] {
      let image = URL(fileURLWithPath: path)
      let companion = image.deletingPathExtension().appendingPathExtension("txt")
      guard let code = try? String(contentsOf: companion, encoding: .utf8),
        let sample = Int(code.split(separator: ":").dropFirst(2).first ?? ""),
        let expected = DisplayReceipt.parse(code, now: sample), expected.source == "W",
        let data = try? Data(contentsOf: image)
      else { fatalError("Expected a web QR image and a matching .txt fixture") }
      precondition(DisplayReceipt.fromImage(data, now: sample) == expected)
      precondition(!expected.fresh(now: sample + 600))
      print("Web display QR image round trip passed")
    }
    let doctor = Doctor()
    doctor.start()
    precondition(!doctor.running && doctor.attempts.isEmpty)
    print("Swift probe tests passed")
  }
}
