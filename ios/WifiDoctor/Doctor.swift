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
  @Published private(set) var snapshots: [Int: String] = [:]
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
        snapshots[step] = Date.now.formatted(date: .omitted, time: .standard) + " · " + summary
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
