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

enum ProbeResult {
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
  @Published var samples: [Int?] = []
  @Published var running = false
  @Published var message = "Connect to Wi-Fi to begin."
  private let monitor = NWPathMonitor()
  private var task: Task<Void, Never>?
  var wifi: Bool { path?.status == .satisfied && path?.usesInterfaceType(.wifi) == true }
  var median: Int? { ProbeResult.median(samples) }
  var summary: String {
    guard !samples.isEmpty else { return message }
    let count = samples.compactMap { $0 }.count
    return "\(count) of \(samples.count) replies · "
      + (median.map { "\($0) ms median" } ?? "No verified reply")
  }
  init() {
    monitor.pathUpdateHandler = { [weak self] newPath in
      Task { @MainActor in
        guard let self else { return }
        self.path = newPath
        if !self.wifi {
          self.stop()
          self.message = "Connect to Wi-Fi to begin."
        } else if self.samples.isEmpty && !self.running {
          self.message = "Ready to check"
        }
      }
    }
    monitor.start(queue: DispatchQueue(label: "path"))
  }
  func stop() {
    task?.cancel()
    samples = []
    running = false
    message = "Check stopped"
  }
  func start() {
    guard wifi, !running else { return }
    samples = []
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
      for _ in 0..<6 {
        let start = ProcessInfo.processInfo.systemUptime
        var sample: Int?
        do {
          let url = URL(string: "https://smartframelab.com/wifi-check.txt")!
          let (data, response) = try await session.data(from: url)
          if response.url == url,
            ProbeResult.accepts((response as? HTTPURLResponse)?.statusCode, data)
          {
            sample = Int((ProcessInfo.processInfo.systemUptime - start) * 1000)
          }
        } catch {}
        guard !Task.isCancelled else { return }
        samples.append(sample)
      }
      running = false
      message = median == nil ? "Site check failed" : "Median response"
    }
  }
}
