import Network
import SwiftUI

struct Catalog: Decodable {
  struct Device: Decodable {
    let name, band: String
    var bands: String {
      switch band {
      case "single": "2.4 GHz only"
      case "dual": "2.4 and 5 GHz"
      default: "Check model variant"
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
  static let endpoint = URL(string: "https://smartframelab.com/wifi-check.txt")!
  static let count = 6
  static func summary(_ attempts: [Attempt]) -> String {
    let times = attempts.compactMap(\.milliseconds)
    var parts = ["\(times.count) of \(attempts.count) verified"]
    if let ms = median(times) { parts.append("\(ms) ms median") }
    for (failure, label) in [
      (Attempt.timeout, "timed out"), (.unexpected, "unexpected"), (.siteError, "HTTP errors"),
      (.unavailable, "unreachable"),
    ] {
      let total = attempts.filter { $0 == failure }.count
      if total > 0 {
        let unit = failure == .siteError && total == 1 ? "HTTP error" : label
        parts.append("\(total) \(unit)")
      }
    }
    return parts.joined(separator: " · ")
  }

  static func guidance(_ attempts: [Attempt]) -> String? {
    if attempts.isEmpty { return "Check how quickly this device reaches SmartFrameLab over Wi-Fi." }
    if attempts.contains(.unexpected) {
      return "Open a browser to check for a Wi-Fi sign-in page, then retry."
    }
    if attempts.contains(.siteError) {
      return "The check returned an HTTP error. Try again later."
    }
    if attempts.allSatisfy({ $0 == .timeout }) {
      return "The check timed out. Try another website on this device."
    }
    if attempts.allSatisfy({ $0.milliseconds == nil }) {
      return "Try another website. SmartFrameLab may be unreachable."
    }
    if attempts.contains(where: { $0.milliseconds == nil }) {
      return "Only verified replies count toward the median. Retry in the same spot."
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

private final class ProbeDelegate: NSObject, URLSessionTaskDelegate {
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
  var samples: [Int?] { attempts.map(\.milliseconds) }
  @Published var running = false
  @Published var message = "Connect to Wi-Fi to begin."
  private let monitor = NWPathMonitor()
  private var task: Task<Void, Never>?
  var wifi: Bool { path?.status == .satisfied && path?.usesInterfaceType(.wifi) == true }
  var median: Int? { ProbeResult.median(samples) }
  var summary: String {
    if running { return "\(attempts.count) of \(ProbeResult.count) complete" }
    return attempts.isEmpty ? "No phone check recorded" : ProbeResult.summary(attempts)
  }
  var hint: String? { wifi && !running ? ProbeResult.guidance(attempts) : nil }
  init() {
    monitor.pathUpdateHandler = { [weak self] newPath in
      Task { @MainActor in
        guard let self else { return }
        let changed = self.wifi && self.path != newPath
        self.path = newPath
        if !self.wifi {
          self.stop()
          self.message = "Connect to Wi-Fi to begin."
        } else if changed && (self.running || !self.attempts.isEmpty) {
          self.stop()
          self.message = "Network changed. Check again."
        } else if self.samples.isEmpty && !self.running {
          self.message = "Ready to check"
        }
      }
    }
    monitor.start(queue: DispatchQueue(label: "path"))
  }
  func stop() {
    task?.cancel()
    attempts = []
    running = false
    message = "Check stopped"
  }
  func start() {
    guard wifi, !running else { return }
    attempts = []
    running = true
    message = "Checking Wi-Fi…"
    task = Task {
      let config = URLSessionConfiguration.ephemeral
      config.allowsCellularAccess = false
      config.urlCache = nil
      config.httpCookieStorage = nil
      config.timeoutIntervalForResource = 3
      let session = URLSession(configuration: config, delegate: ProbeDelegate(), delegateQueue: nil)
      defer { session.invalidateAndCancel() }
      for _ in 0..<ProbeResult.count {
        let sample = await Attempt.measure {
          try await session.data(from: ProbeResult.endpoint)
        }
        guard !Task.isCancelled else { return }
        attempts.append(sample)
      }
      running = false
      if median == nil {
        message = "No verified replies"
      } else if samples.contains(nil) {
        message = "Some requests failed"
      } else {
        message = "Median response"
      }
    }
  }
}
