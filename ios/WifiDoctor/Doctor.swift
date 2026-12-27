import ImageIO
import Vision
import Network
import SwiftUI

enum Languages {
  static let options = ["auto", "en", "es", "zh", "de", "tr"]
  static let names = ["en": "English", "es": "Español", "zh": "简体中文", "de": "Deutsch", "tr": "Türkçe"]
  static let catalog: [String: [String: String]] = {
    guard let url = Bundle.main.url(forResource: "translations", withExtension: "json"),
      let bytes = try? Data(contentsOf: url) else { return [:] }
    return (try? JSONDecoder().decode([String: [String: String]].self, from: bytes)) ?? [:]
  }()
  static func resolve(_ choice: String) -> String {
    let code = choice == "auto" ? String((Locale.preferredLanguages.first ?? "en").prefix(2)) : choice
    return names[code] == nil ? "en" : code
  }
}

func tr(_ key: String) -> String {
  let language = Languages.resolve(UserDefaults.standard.string(forKey: "language") ?? "auto")
  return Languages.catalog[language]?[key] ?? key
}


struct Catalog: Decodable {
  struct Device: Decodable {
    let name, band: String
    var bands: String {
      switch band {
      case "single": tr("2.4 GHz only")
      case "listed24": tr("2.4 GHz listed · 5 GHz unclear")
      case "dual": tr("2.4 and 5 GHz")
      default: tr("Check model variant")
      }
    }
  }
  struct Router: Decodable { let name: String }
  struct Stage: Decodable { let name, tip: String }
  let checked: String
  let devices: [Device]
  let routers: [Router]
  let stages: [Stage]
  let outcomes: [String]
  let results: [String: String]
  static let current = try! JSONDecoder().decode(
    Catalog.self,
    from:
      Data(contentsOf: Bundle.main.url(forResource: "catalog", withExtension: "json")!))
}

enum Attempt: Equatable {
  case verified(Int)
  case timeout, unexpected, siteError, unavailable
  var milliseconds: Int? {
    if case .verified(let value) = self { return value }
    return nil
  }

  static func measure(_ request: () async throws -> (Data, URLResponse)) async -> Attempt {
    let start = ProcessInfo.processInfo.systemUptime
    do {
      let (data, response) = try await request()
      let code = (response as? HTTPURLResponse)?.statusCode ?? 0
      if code >= 400 { return .siteError }
      guard response.url == ProbeResult.endpoint, ProbeResult.accepts(code, data) else {
        return .unexpected
      }
      return .verified(Int((ProcessInfo.processInfo.systemUptime - start) * 1000))
    } catch URLError.timedOut { return .timeout } catch { return .unavailable }
  }
}

enum ProbeResult {
  static func reportLine(_ stage: String, _ delivery: String, _ phone: String?) -> String {
    stage + "\n" + tr("Phone") + " · " + (phone ?? tr("No step check")) + "\n" + tr("Display") + " · " + delivery
  }

  static let endpoint = URL(string: "https://smartframelab.com/wifi-check.txt")!
  static func serviceURL(_ raw: String) -> URL? {
    guard let parts = URLComponents(string: raw.trimmingCharacters(in: .whitespacesAndNewlines)),
      parts.scheme?.lowercased() == "https", let host = parts.host, !host.isEmpty,
      parts.user == nil,
      parts.password == nil, parts.query == nil, parts.fragment == nil
    else { return nil }
    return parts.url
  }
  static func service(_ url: URL) async -> String {
    let config = URLSessionConfiguration.ephemeral
    config.allowsCellularAccess = false
    config.urlCache = nil
    config.httpCookieStorage = nil
    config.urlCredentialStorage = nil
    config.timeoutIntervalForResource = 6
    let session = URLSession(configuration: config)
    defer { session.invalidateAndCancel() }
    let start = ProcessInfo.processInfo.systemUptime
    let result: String
    do {
      let (_, response) = try await session.bytes(from: url, delegate: ProbeDelegate())
      result =
        "HTTP " + String((response as? HTTPURLResponse)?.statusCode ?? 0) + " · "
        + (response.mimeType ?? tr("No content type"))
    } catch let error as URLError { result = tr(ConnectionDetails.failure(error)) } catch {
      result = tr("Connection failed")
    }
    return "GET " + url.absoluteString + "\n" + result + " · "
      + String(Int((ProcessInfo.processInfo.systemUptime - start) * 1000)) + " ms"
  }
  static let count = 6
  static func summary(_ attempts: [Attempt]) -> String {
    let times = attempts.compactMap(\.milliseconds)
    let english = tr("Verified replies") == "Verified replies"
    var parts = [english ? "\(times.count) of \(attempts.count) verified" : tr("Verified replies") + " · \(times.count)/\(attempts.count)"]
    if let ms = median(times) { parts.append(english ? "\(ms) ms median" : tr("Median response") + " · \(ms) ms") }
    for (failure, label) in [
      (Attempt.timeout, tr("timed out")), (.unexpected, tr("unexpected")), (.siteError, tr("HTTP errors")),
      (.unavailable, tr("unreachable")),
    ] {
      let total = attempts.filter { $0 == failure }.count
      if total > 0 {
        let unit = failure == .siteError && total == 1 ? tr("HTTP error") : label
        parts.append("\(total) \(unit)")
      }
    }
    return parts.joined(separator: " · ")
  }

  static func guidance(_ attempts: [Attempt]) -> String? {
    if attempts.isEmpty { return tr("Check how quickly this device reaches SmartFrameLab over Wi-Fi.") }
    if attempts.contains(.unexpected) {
      return tr("Open a browser to check for a Wi-Fi sign-in page, then retry.")
    }
    if attempts.contains(.siteError) {
      return tr("The check returned an HTTP error. Try again later.")
    }
    if attempts.allSatisfy({ $0 == .timeout }) {
      return tr("The check timed out. Try another website on this device.")
    }
    if attempts.allSatisfy({ $0.milliseconds == nil }) {
      return tr("Try another website. SmartFrameLab may be unreachable.")
    }
    if attempts.contains(where: { $0.milliseconds == nil }) {
      return tr("Only verified replies count toward the median. Retry in the same spot.")
    }
    return nil
  }

  static func accepts(_ status: Int?, _ data: Data) -> Bool {
    status == 200 && data.count < 64
      && String(decoding: data, as: UTF8.self).trimmingCharacters(in: .whitespacesAndNewlines)
        == "smartframelab-wifi-ok"
  }

  static func median(_ samples: [Int?]) -> Int? {
    let times = samples.compactMap { $0 }.sorted()
    guard !times.isEmpty else { return nil }
    return (times[(times.count - 1) / 2] + times[times.count / 2]) / 2
  }
}

struct ConnectionDetails: Sendable {
  var status: Int?
  var elapsed = 0
  var dns: Int?
  var connection: Int?
  var tls: Int?
  var firstByte: Int?
  var reused = false
  var reason: String?

  static func duration(_ start: Date?, _ end: Date?) -> Int? {
    guard let start, let end, end >= start else { return nil }
    return Int((end.timeIntervalSince(start) * 1000).rounded())
  }

  var result: String { status.map { "HTTP \($0)" } ?? reason.map(tr) ?? tr("No response") }

  static func failure(_ error: URLError) -> String {
    switch error.code {
    case .cannotFindHost, .dnsLookupFailed: return "DNS failure"
    case .timedOut: return "Timed out"
    case .secureConnectionFailed, .serverCertificateUntrusted, .serverCertificateHasBadDate,
      .serverCertificateHasUnknownRoot, .serverCertificateNotYetValid:
      return "TLS failure"
    case .cannotConnectToHost: return "Connection refused"
    case .networkConnectionLost: return "Connection lost"
    case .notConnectedToInternet: return "Offline"
    default: return "Connection failed"
    }
  }
}

private final class ProbeDelegate: NSObject, URLSessionTaskDelegate, @unchecked Sendable {
  private let lock = NSLock()
  private var metrics = ConnectionDetails()
  var details: ConnectionDetails { lock.withLock { metrics } }
  func urlSession(
    _ session: URLSession, task: URLSessionTask, didFinishCollecting report: URLSessionTaskMetrics
  ) {
    guard let t = report.transactionMetrics.last else { return }
    lock.withLock {
      metrics.dns = ConnectionDetails.duration(t.domainLookupStartDate, t.domainLookupEndDate)
      metrics.connection = ConnectionDetails.duration(t.connectStartDate, t.connectEndDate)
      metrics.tls = ConnectionDetails.duration(
        t.secureConnectionStartDate, t.secureConnectionEndDate)
      metrics.firstByte = ConnectionDetails.duration(t.requestStartDate, t.responseStartDate)
      metrics.reused = t.isReusedConnection
    }
  }
  func urlSession(
    _ session: URLSession, task: URLSessionTask,
    willPerformHTTPRedirection response: HTTPURLResponse, newRequest request: URLRequest,
    completionHandler: @escaping (URLRequest?) -> Void
  ) {
    completionHandler(nil)
  }
}

@MainActor final class Doctor: ObservableObject {
  @Published var path: NWPath?
  @Published private(set) var attempts: [Attempt] = []
  @Published private(set) var details: [ConnectionDetails] = []
  var statusCode: Int? {
    guard details.count == ProbeResult.count, let first = details.first?.status,
      details.allSatisfy({ $0.status == first })
    else { return nil }
    return first
  }
  var samples: [Int?] { attempts.map(\.milliseconds) }
  @Published private(set) var testingStep: Int?
  @Published var hosting = false {
    didSet { if oldValue != hosting { snapshots[1] = nil } }
  }
  struct StepSnapshot {
    let time: String
    let summary: String
    var local: String { time + " · " + summary }
  }
  @Published private(set) var snapshots: [Int: StepSnapshot] = [:]
  func clearComparison() {
    if testingStep != nil { stop() }
    snapshots.removeAll()
  }
  @Published var running = false
  var message: String {
    if messageKey.hasPrefix("Check endpoint ·") {
      return tr("Check endpoint") + String(messageKey.dropFirst("Check endpoint".count))
    }
    return tr(messageKey)
  }
  @Published private var messageKey = "Connect to Wi-Fi to begin."
  private let monitor = NWPathMonitor()
  private var task: Task<Void, Never>?
  var wifi: Bool { path?.status == .satisfied && path?.usesInterfaceType(.wifi) == true }
  var median: Int? { ProbeResult.median(samples) }
  var summary: String {
    if running { return tr("Completed") + " · \(attempts.count)/\(ProbeResult.count)" }
    return attempts.isEmpty ? tr("No phone check recorded") : ProbeResult.summary(attempts)
  }
  var hint: String? {
    guard wifi && !running else { return nil }
    if let code = statusCode, code >= 400 {
      if code == 404 || code == 410 {
        return
          tr("The server answered, but the check file is missing. No router change is needed for this error.")
      }
      return
        tr("An HTTP response came back. This error alone cannot tell you if the display is offline.")
    }
    if !details.isEmpty && details.allSatisfy({ $0.reason == "DNS failure" }) {
      return tr("This device could not resolve smartframelab.com. Check whether another site opens.")
    }
    if !details.isEmpty && details.allSatisfy({ $0.reason == "TLS failure" }) {
      return tr("The secure connection failed. Check the device clock and any network sign-in prompt.")
    }
    return ProbeResult.guidance(attempts)
  }
  init() {
    monitor.pathUpdateHandler = { [weak self] newPath in
      Task { @MainActor in
        guard let self else { return }
        let changed = self.wifi && self.path != newPath
        self.path = newPath
        if !self.wifi {
          self.stop()
          self.messageKey = "Connect to Wi-Fi to begin."
        } else if changed && (self.running || !self.attempts.isEmpty) {
          self.stop()
          self.messageKey = "Network changed. Check again."
        } else if self.samples.isEmpty && !self.running {
          self.messageKey = "Ready to check"
        }
      }
    }
    monitor.start(queue: DispatchQueue(label: "path"))
  }
  func stop() {
    task?.cancel()
    testingStep = nil
    details = []
    attempts = []
    running = false
    messageKey = "Check stopped"
  }
  func start(step: Int? = nil) {
    if hosting && step == 1 { return }
    guard wifi, !running else { return }
    testingStep = step
    details = []
    attempts = []
    running = true
    messageKey = "Checking Wi-Fi…"
    task = Task {
      let config = URLSessionConfiguration.ephemeral
      config.allowsCellularAccess = false
      config.urlCache = nil
      config.httpCookieStorage = nil
      config.timeoutIntervalForResource = 3
      let session = URLSession(configuration: config)
      defer { session.invalidateAndCancel() }
      for _ in 0..<ProbeResult.count {
        let delegate = ProbeDelegate()
        let start = ProcessInfo.processInfo.systemUptime
        var transaction = ConnectionDetails()
        let sample = await Attempt.measure {
          do {
            let pair = try await session.data(from: ProbeResult.endpoint, delegate: delegate)
            transaction = delegate.details
            transaction.status = (pair.1 as? HTTPURLResponse)?.statusCode
            return pair
          } catch let error as URLError {
            transaction = delegate.details
            transaction.reason = ConnectionDetails.failure(error)
            throw error
          }
        }
        guard !Task.isCancelled else { return }
        transaction.elapsed = Int(((ProcessInfo.processInfo.systemUptime - start) * 1000).rounded())
        details.append(transaction)
        attempts.append(sample)
      }
      running = false
      if let step {
        snapshots[step] = StepSnapshot(time: Date.now.formatted(date: .omitted, time: .standard), summary: summary)
      }
      testingStep = nil
      if let code = statusCode, code >= 400 {
        messageKey = "Check endpoint" + " · HTTP \(code)"
      } else if median == nil {
        messageKey = "No verified replies"
      } else if samples.contains(nil) {
        messageKey = "Some requests failed"
      } else {
        messageKey = "Median response"
      }
    }
  }
}

enum NearbyOutcome: Equatable {
  case ready, searching, stopped, changed, restricted, limited, empty, found
  static func finished(denied: Bool, unavailable: Bool, count: Int) -> Self {
    if denied { return .restricted }
    if unavailable { return .limited }
    return count > 0 ? .found : .empty
  }
  var title: String {
    switch self {
    case .ready: tr("Find a display on Wi-Fi")
    case .searching: tr("Listening for displays")
    case .stopped: tr("Search stopped")
    case .changed: tr("Connection changed")
    case .restricted: tr("Local Network access blocked")
    case .limited: tr("Search incomplete")
    case .empty: tr("No services found")
    case .found: tr("Search complete")
    }
  }
}

// Only repeatable tasks get a return-to-home step. No task name, calendar identifier or
// event details are taken from a phone calendar.
enum DeliveryTask: CaseIterable {
  case event, photo, activation
  var label: String {
    switch self {
    case .event: tr("Calendar event")
    case .photo: tr("Photo delivery")
    case .activation: tr("First activation")
    }
  }
  var instruction: String {
    switch self {
    case .event: tr("Use a fresh event in the same calendar at each step.")
    case .photo: tr("Use a different photo from the same sender at each step.")
    case .activation: tr("Try setup once per network. Stop as soon as the display activates.")
    }
  }
  func activated(_ answers: [Int]) -> Bool { self == .activation && answers.prefix(2).contains(1) }

  // The hotspot flow, report and share preview use exactly the same observations.
  func stages(hosting: Bool, answers: [Int]) -> [Int] {
    let order = hosting ? [1, 0, 2] : [0, 1, 2]
    guard self == .activation else { return order }
    return order.filter { $0 < 2 && (!activated(answers) || answers[$0] != 0) }
  }
}

enum TrialMode: CaseIterable {
  case unknown, readOnly, oneWay, twoWay
  var label: String {
    switch self {
    case .unknown: tr("Unspecified")
    case .readOnly: tr("Read-only subscription")
    case .oneWay: tr("One-way sync")
    case .twoWay: tr("Two-way sync")
    }
  }
}

enum CalendarStep: Int, CaseIterable {
  case source, companion, screen, move, writeBack, remove
  var label: String {
    switch self {
    case .source: tr("Visible in the source calendar")
    case .companion: tr("Visible in the companion app")
    case .screen: tr("Visible on the display")
    case .move: tr("New time visible on the display")
    case .writeBack: tr("Display edit visible at the source")
    case .remove: tr("Test event gone from both calendars")
    }
  }
}

enum CalendarObservation: CaseIterable {
  case untested, waiting, confirmed, failed
  var label: String {
    switch self {
    case .untested: tr("Not checked")
    case .waiting: tr("Not seen yet")
    case .confirmed: tr("Confirmed")
    case .failed: tr("Explicit error")
    }
  }
}

struct CalendarTrial {
  let marker = "SFL-" + String(UUID().uuidString.prefix(6))
  var mode: TrialMode = .unknown
  private(set) var started: TimeInterval?
  private(set) var answers: [CalendarStep: CalendarObservation] = [:]
  private(set) var elapsed: [CalendarStep: Int] = [:]
  var active: Bool { started != nil }
  var needsCleanup: Bool { active && mode != .readOnly && answers[.remove] != .confirmed }
  var steps: [CalendarStep] {
    var steps: [CalendarStep] = [.source, .companion, .screen]
    if mode != .readOnly {
      steps.append(.move)
      if mode == .twoWay { steps.append(.writeBack) }
      steps.append(.remove)
    }
    return steps
  }
  mutating func begin(at time: TimeInterval = ProcessInfo.processInfo.systemUptime) {
    if !active { started = time }
  }
  func available(_ step: CalendarStep) -> Bool {
    guard active, steps.contains(step) else { return false }
    switch step {
    case .source, .remove: return true
    case .companion, .screen: return answers[.source] == .confirmed
    case .move, .writeBack: return answers[.screen] == .confirmed
    }
  }
  mutating func record(_ value: CalendarObservation, at step: CalendarStep,
                       now: TimeInterval = ProcessInfo.processInfo.systemUptime) {
    guard let started, available(step), answers[step] != value else { return }
    if step == .source || step == .screen {
      for later in steps where later.rawValue > step.rawValue && later != .remove {
        answers[later] = nil
        elapsed[later] = nil
      }
    }
    if value == .untested {
      answers[step] = nil
      elapsed[step] = nil
    } else {
      answers[step] = value
      elapsed[step] = Int(max(0, now - started))
    }
  }
  var advice: String {
    if answers[.source] != .confirmed {
      return tr("Check the account and calendar on the provider’s website first.")
    }
    if answers[.screen] != .confirmed {
      return answers[.companion] == .confirmed
        ? tr("Check the date and member filters on the display.")
        : tr("Check sharing permissions and the calendars selected for sync.")
    }
    if answers[.writeBack] == .waiting || answers[.writeBack] == .failed {
      return tr("Check write access and the destination calendar on the display.")
    }
    return mode == .readOnly
      ? tr("Read-only feeds do not send edits back.")
      : tr("Use only the test event. Remove it from the original calendar when done.")
  }
  var summary: String? {
    guard !answers.isEmpty else { return nil }
    return ([tr("Calendar sync test") + " · " + mode.label, tr("Manual observations · seconds since start")]
      + steps.map { step in
        let timing = elapsed[step].map { " · \($0) s" } ?? ""
        return step.label + " · " + (answers[step] ?? .untested).label + timing
      } + [advice]).joined(separator: "\n")
  }
}

// A bounded preflight for selected event fields. It never dereferences URLs,
// executes alarms, expands recurrence rules or retains event text.
struct CalendarFileSummary {
  static let maxBytes = 1_048_576
  var events = 0, recurring = 0, exceptions = 0, cancelled = 0
  var missing = 0, repeated = 0, floating = 0, dates = 0
  private struct Event {
    var uid = "", start = "", end = "", occurrence = ""
    var allDay = false, hasZone = false, repeats = false, cancelled = false
  }
  private struct Key: Hashable { let uid, instance: String }
  static func parse(_ bytes: Data) -> Self? {
    guard bytes.count <= maxBytes, let text = String(data: bytes, encoding: .utf8) else { return nil }
    let raw = text.replacingOccurrences(of: "\r\n", with: "\n")
      .replacingOccurrences(of: "\r", with: "\n").trimmingCharacters(in: CharacterSet(charactersIn: "\u{feff}"))
    var lines: [String] = []
    for line in raw.split(separator: "\n") {
      guard lines.count < 20_000, line.utf8.count <= 32_768 else { return nil }
      if (line.first == " " || line.first == "\t"), !lines.isEmpty {
        lines[lines.count - 1].append(contentsOf: line.dropFirst())
        guard lines[lines.count - 1].utf8.count <= 32_768 else { return nil }
      } else { lines.append(String(line)) }
    }
    guard lines.first?.uppercased() == "BEGIN:VCALENDAR", lines.last?.uppercased() == "END:VCALENDAR"
    else { return nil }
    var report = Self(), current = Event(), seen: Set<Key> = [], stack: [String] = []
    for line in lines {
      guard let split = line.firstIndex(of: ":") else { return nil }
      let field = line[..<split].uppercased()
      let name = field.prefix { $0 != ";" }
      let value = String(line[line.index(after: split)...])
      if name == "BEGIN" {
        guard stack.count < 12 else { return nil }
        stack.append(value.uppercased())
        if stack == ["VCALENDAR", "VEVENT"] { current = Event() }
        continue
      }
      if name == "END" {
        guard stack.last == value.uppercased() else { return nil }
        let finished = stack == ["VCALENDAR", "VEVENT"]
        stack.removeLast()
        guard finished else { continue }
        report.events += 1
        if current.cancelled { report.cancelled += 1 }
        if current.repeats { report.recurring += 1 }
        if !current.occurrence.isEmpty { report.exceptions += 1 }
        if current.uid.isEmpty || (current.start.isEmpty && !current.cancelled) { report.missing += 1 }
        if !current.uid.isEmpty && !seen.insert(Key(uid: current.uid, instance: current.occurrence)).inserted {
          report.repeated += 1
        }
        if current.allDay {
          if !current.end.isEmpty && current.end <= current.start { report.dates += 1 }
        } else if current.start.contains("T") && !current.hasZone { report.floating += 1 }
        continue
      }
      guard stack == ["VCALENDAR", "VEVENT"] else { continue }
      switch name {
      case "UID": current.uid = value
      case "DTSTART":
        current.start = value
        current.allDay = field.contains(";VALUE=DATE;") || field.hasSuffix(";VALUE=DATE") || value.count == 8
        current.hasZone = field.contains(";TZID=") || value.uppercased().hasSuffix("Z")
      case "DTEND": current.end = value
      case "RRULE": current.repeats = true
      case "RECURRENCE-ID": current.occurrence = value
      case "STATUS": current.cancelled = value.uppercased() == "CANCELLED"
      default: break
      }
    }
    return stack.isEmpty ? report : nil
  }
  var summary: String {
    ([tr("ICS file check")] + counts.map { $0.0 + " · " + String($0.1) }).joined(separator: "\n")
  }
  var counts: [(String, Int)] {
    [(tr("Events"), events), (tr("Recurring"), recurring), (tr("Exceptions"), exceptions),
     (tr("Cancelled"), cancelled), (tr("Repeated UID and instance"), repeated),
     (tr("Missing ID or start"), missing), (tr("All-day end on or before start"), dates),
     (tr("Local times without a zone"), floating)]
  }
}


// The same bounded, unsigned SFL1 observation as android/protocol/DisplayReceipt.kt.
// Nonces are only used to reject duplicates during this session. An imported code never triggers a request.
struct DisplayReceipt: Sendable, Equatable {
  let source: String
  let timestamp: Int
  let verified, median, clock: Int
  let transport: String
  let band, strength: Int
  fileprivate let nonce: String

  private static let format = #"\ASFL1:[WA]:[1-9][0-9]{9}:[0-3]:(-1|0|[1-9][0-9]{0,4}):[012]:[WEOU]:(0|24|5|6):(0|[1-9][0-9]{0,2}):[A-F0-9]{8}\z"#

  func fresh(now: Int = Int(Date.now.timeIntervalSince1970)) -> Bool {
    (timestamp - 60 ..< timestamp + 600).contains(now)
  }

  static func parse(_ input: String, now: Int = Int(Date.now.timeIntervalSince1970)) -> Self? {
    guard input.utf16.prefix(91).count <= 90 else { return nil }
    let text = input.trimmingCharacters(in: .whitespacesAndNewlines)
    guard text.range(of: format, options: .regularExpression) != nil else { return nil }
    let parts = text.split(separator: ":")
    guard parts.count == 10, let timestamp = Int(parts[2]), let verified = Int(parts[3]),
      let median = Int(parts[4]), let clock = Int(parts[5]), let band = Int(parts[7]),
      let strength = Int(parts[8]), strength <= 126,
      (verified == 0) == (median == -1), verified > 0 || clock == 0,
      parts[1] != "W" || parts[6] == "U",
      parts[6] == "W" || (band == 0 && strength == 0)
    else { return nil }
    let result = Self(source: String(parts[1]), timestamp: timestamp, verified: verified,
                      median: median, clock: clock, transport: String(parts[6]),
                      band: band, strength: strength, nonce: String(parts[9]))
    return result.fresh(now: now) ? result : nil
  }

  static func fromImage(_ data: Data, now: Int = Int(Date.now.timeIntervalSince1970)) -> Self? {
    guard data.count <= 20_000_000, let source = CGImageSourceCreateWithData(data as CFData, nil),
      let image = CGImageSourceCreateThumbnailAtIndex(source, 0, [
        kCGImageSourceCreateThumbnailFromImageAlways: true,
        kCGImageSourceCreateThumbnailWithTransform: true,
        kCGImageSourceThumbnailMaxPixelSize: 2048,
      ] as CFDictionary)
    else { return nil }
    let request = VNDetectBarcodesRequest()
    request.symbologies = [.qr]
    do {
      try VNImageRequestHandler(cgImage: image).perform([request])
      guard let results = request.results, results.count == 1,
        let payload = results.first?.payloadStringValue else { return nil }
      return parse(payload, now: now)
    } catch { return nil }
  }

  var origin: String { source == "W" ? tr("Display browser") : tr("Android display agent") }
  var link: String {
    switch transport {
    case "W": "Wi-Fi"
    case "E": "Ethernet"
    case "O": tr("Other")
    default: tr("Not reported")
    }
  }
  var clockStatus: String {
    switch clock {
    case 1: tr("Within two minutes")
    case 2: tr("Over two minutes apart")
    default: tr("Not reported")
    }
  }
  // Allow-list only. Omit the original code, time, signal and radio information.
  var summary: String {
    var lines = [tr("Imported display check") + " · " + origin,
                 tr("Verified replies") + " · \(verified)/3"]
    if verified > 0 { lines.append(tr("Median response") + " · \(median) ms") }
    lines.append(tr("Clock difference") + " · " + clockStatus)
    return lines.joined(separator: "\n")
  }
}

struct ReceiptHistory {
  private var used: [String: Int] = [:]
  mutating func accept(_ item: DisplayReceipt, now: Int = Int(Date.now.timeIntervalSince1970)) -> Bool {
    used = used.filter { now < $0.value + 600 }
    guard item.fresh(now: now), used[item.nonce] == nil else { return false }
    used[item.nonce] = item.timestamp
    return true
  }
}
