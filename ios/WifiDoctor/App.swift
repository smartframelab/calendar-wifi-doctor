import Charts
import CoreLocation
import Network
import NetworkExtension
import SwiftUI
import WebKit

@main struct WifiDoctorApp: App {
  @AppStorage("theme") var theme = 0
  var body: some Scene {
    WindowGroup {
      Home().preferredColorScheme(theme == 0 ? nil : theme == 1 ? .light : .dark)
    }
  }
}

// SmartFrameLab /brand/icon.svg, cropped to the mark for small screens.
private struct LabSignature: View {
  var body: some View {
    Link(destination: URL(string: "https://smartframelab.com/")!) {
      HStack(spacing: 9) {
        Canvas { context, size in
          context.scaleBy(x: size.width / 150, y: size.height / 150)
          var frames = Path()
          frames.move(to: CGPoint(x: 8, y: 108))
          frames.addLine(to: CGPoint(x: 8, y: 8))
          frames.addLine(to: CGPoint(x: 108, y: 8))
          frames.move(to: CGPoint(x: 42, y: 42))
          frames.addLine(to: CGPoint(x: 142, y: 42))
          frames.addLine(to: CGPoint(x: 142, y: 142))
          frames.addLine(to: CGPoint(x: 42, y: 142))
          context.stroke(
            frames, with: .color(.primary), style: StrokeStyle(lineWidth: 5, lineCap: .square))
          context.fill(
            Path(CGRect(x: 127, y: 127, width: 15, height: 15)),
            with: .color(Color(red: 216 / 255, green: 74 / 255, blue: 58 / 255)))
        }.frame(width: 25, height: 25)
        Text("SMARTFRAMELAB").font(.caption.weight(.semibold)).tracking(1.2)
      }
      .foregroundStyle(.primary)
      .frame(minHeight: 44)
    }.buttonStyle(.plain).accessibilityLabel("SmartFrameLab website")
  }
}

struct Home: View {
  @StateObject private var doctor = Doctor()
  @AppStorage("theme") var theme = 0
  @AppStorage("save") var save = false
  @AppStorage("last") var last = ""
  @Environment(\.scenePhase) var phase
  @State private var tab = 0
  @State private var search = ""
  @State private var radioFilter = ""
  private var matches: [Catalog.Device] {
    let tokens = search.lowercased().split(whereSeparator: { !$0.isLetter && !$0.isNumber })
    return data.devices.filter { device in
      let key = device.name.lowercased().filter { $0.isLetter || $0.isNumber }
      return (radioFilter.isEmpty || device.band == radioFilter)
        && tokens.allSatisfy { key.contains(String($0)) }
    }
  }
  @State private var model: Catalog.Device?
  @State private var detail: Detail?
  @State private var router = 0
  @State private var answers = [0, 0, 0]
  let data = Catalog.current
  var web: URL {
    var parts = URLComponents(string: "https://smartframelab.com/tools/wifi-compatibility/")!
    if let model {
      parts.queryItems = [URLQueryItem(name: "q", value: model.name)]
      // URLSearchParams on the website treats an unescaped plus as a space.
      parts.percentEncodedQuery = parts.percentEncodedQuery?.replacingOccurrences(
        of: "+", with: "%2B")
    }
    return parts.url!
  }
  var advice: String { data.results[answers.map(String.init).joined()]! }
  var report: String {
    (["Wi-Fi Doctor", model?.name ?? "Display unspecified", "Phone check: " + doctor.summary]
      + data.stages.indices.map { data.stages[$0].name + " · " + data.outcomes[answers[$0]] }
      + [advice, web.absoluteString]).joined(separator: "\n\n")
  }
  var body: some View {
    TabView(selection: $tab) {
      check.tabItem { Label("Check", systemImage: "wifi") }
        .tag(0)
      devices.tabItem { Label("Devices", systemImage: "display") }.tag(1)
      page("Hotspot") { hotspot }.tabItem { Label("Hotspot", systemImage: "personalhotspot") }.tag(
        2)
      page("Report") {
        Text(report).textSelection(.enabled)
        if !doctor.running {
          ShareLink(item: report) {
            Label("Share report", systemImage: "square.and.arrow.up").frame(maxWidth: .infinity)
          }
          .buttonStyle(.borderedProminent).controlSize(.large)
        }
        if save && !last.isEmpty {
          Text("Recent phone checks").font(.headline)
          Text(last)
        }
      }.tabItem { Label("Report", systemImage: "doc.text") }.tag(3)
      settings.tabItem { Label("Settings", systemImage: "gearshape") }.tag(4)
    }
    .tint(
      Color(
        uiColor: UIColor {
          $0.userInterfaceStyle == .dark
            ? .systemRed : UIColor(red: 0.8, green: 0, blue: 0.095, alpha: 1)
        })
    )
    .sheet(item: $detail) { DetailSheet(detail: $0) }
    .onChange(of: phase) { if phase == .background && doctor.running { doctor.stop() } }
    .onChange(of: doctor.running) {
      if save && !doctor.running && doctor.samples.count == ProbeResult.count {
        last =
          ([Date.now.formatted() + " · " + doctor.summary]
          + last.components(separatedBy: "\n").filter { !$0.isEmpty }).prefix(5).joined(
            separator: "\n")
      }
    }
  }
  func page<C: View>(_ title: String, @ViewBuilder content: () -> C)
    -> some View
  {
    NavigationStack {
      ScrollView {
        VStack(alignment: .leading, spacing: 24) { content() }
          .frame(maxWidth: 600, alignment: .leading).padding(22)
      }.navigationTitle(title)
    }
  }

  private func checkRow(_ title: String, icon: String, destination: Int) -> some View {
    Button {
      tab = destination
    } label: {
      HStack(spacing: 12) {
        Image(systemName: icon).frame(width: 24).foregroundStyle(.tint)
        Text(title).multilineTextAlignment(.leading)
        Spacer()
        Image(systemName: "chevron.right").font(.caption.bold()).foregroundStyle(.tertiary)
      }.frame(minHeight: 46).contentShape(Rectangle())
    }.buttonStyle(.plain)
  }

  var check: some View {
    ScrollView {
      VStack(alignment: .leading, spacing: 28) {
        VStack(alignment: .leading, spacing: 2) {
          LabSignature()
          Text("Wi-Fi Doctor").font(.largeTitle.bold()).accessibilityAddTraits(.isHeader)
        }
        VStack(spacing: 12) {
          ZStack {
            Circle().fill(.tint.opacity(0.07))
            if doctor.running {
              ProgressView().controlSize(.large)
            } else if let ms = doctor.median {
              VStack(spacing: 0) {
                Text("\(ms)").font(.system(size: 36, weight: .semibold, design: .rounded))
                Text("ms").foregroundStyle(.secondary)
              }
            } else {
              Image(systemName: doctor.samples.isEmpty ? "wifi" : "network.slash")
                .font(.system(size: 44, weight: .medium)).foregroundStyle(.tint)
            }
          }.frame(width: 116, height: 116)
          Text(doctor.message).font(.title2.bold())
          if let hint = doctor.hint {
            Text(hint)
              .font(.subheadline).foregroundStyle(.secondary).frame(maxWidth: 310)
          }
          if doctor.running || !doctor.samples.isEmpty {
            Text(doctor.summary).font(.subheadline).foregroundStyle(.secondary)
            if !doctor.running && doctor.median != nil {
              Chart(doctor.samples.indices, id: \.self) { i in
                BarMark(
                  x: .value("Request", String(i + 1)), y: .value("ms", doctor.samples[i] ?? 0)
                )
                .foregroundStyle(.tint).cornerRadius(4)
              }.chartXAxis(.hidden).chartYAxis(.hidden).frame(width: 176, height: 42)
            }
          }
          Button {
            doctor.running ? doctor.stop() : doctor.start()
          } label: {
            Text(
              doctor.running ? "Stop" : doctor.samples.isEmpty ? "Run Wi-Fi check" : "Check again"
            )
            .fontWeight(.semibold).frame(maxWidth: .infinity)
          }.buttonStyle(.borderedProminent).controlSize(.large).disabled(!doctor.wifi)
            .padding(.top, 6)
        }.frame(maxWidth: .infinity).multilineTextAlignment(.center)
        if !doctor.details.isEmpty {
          connectionBreakdown
        }
        if let path = doctor.path {
          CurrentNetwork(path: path, wifi: doctor.wifi)
        }
        VStack(alignment: .leading, spacing: 3) {
          Text("Your display").font(.headline)
          checkRow(model?.name ?? "Choose a display", icon: "display", destination: 1)
          checkRow("Compare with a hotspot", icon: "personalhotspot", destination: 2)
        }
      }.frame(maxWidth: 560, alignment: .leading)
        .padding(.horizontal, 22).padding(.vertical, 10)
    }
  }

  private var connectionBreakdown: some View {
    VStack(alignment: .leading, spacing: 14) {
      Text("Connection details").font(.headline)
      Text("smartframelab.com/wifi-check.txt").font(.footnote).foregroundStyle(.secondary)
      if let first = doctor.details.first {
        if let dns = first.dns { LabeledContent("DNS lookup", value: "\(dns) ms") }
        if let connect = first.connection {
          LabeledContent("Connection setup", value: "\(connect) ms")
        }
        if let tls = first.tls { LabeledContent("TLS handshake", value: "\(tls) ms") }
        if let firstByte = first.firstByte {
          LabeledContent("Time to first byte", value: "\(firstByte) ms")
        }
      }
      DisclosureGroup("Requests (\(doctor.details.count))") {
        ForEach(doctor.details.indices, id: \.self) { i in
          let item = doctor.details[i]
          HStack {
            Text("\(i+1)").foregroundStyle(.secondary)
            Text(item.result)
            Spacer()
            Text("\(item.elapsed) ms").monospacedDigit()
          }.font(.subheadline).padding(.vertical, 5)
        }
        Text(
          "Phase timings are from the first request. Each total includes any wait for an error response."
        )
        .font(.footnote).foregroundStyle(.secondary)
      }
    }.monospacedDigit()
  }

  var devices: some View {
    NavigationStack {
      List {
        Section {
          NearbyView(wifi: doctor.wifi)
          Picker("Display radio", selection: $radioFilter) {
            Text("All models").tag("")
            Text("Dual band").tag("dual")
            Text("2.4 GHz only").tag("single")
            Text("2.4 GHz listed").tag("listed24")
            Text("Unspecified").tag("unknown")
          }
        }
        Section("\(matches.count) of \(data.devices.count) models · " + data.checked) {
          if matches.isEmpty {
            Button("Clear filters") {
              search = ""
              radioFilter = ""
            }
          }
          ForEach(
            matches, id: \.name
          ) { item in
            Button {
              if model?.name != item.name { answers = [0, 0, 0] }
              model = item
              search = ""
              tab = 2
            } label: {
              HStack {
                VStack(alignment: .leading, spacing: 6) {
                  Text(item.name).font(.headline).foregroundStyle(.primary)
                  Text(item.bands).font(.subheadline).foregroundStyle(.secondary)
                }
                Spacer()
                if item.name == model?.name { Image(systemName: "checkmark") }
              }.padding(.vertical, 7)
            }.buttonStyle(.plain).listRowSeparator(.hidden)
          }
        }
      }.listStyle(.plain).navigationTitle("Devices").searchable(
        text: $search, prompt: "Brand or model")
    }
  }
  var hotspot: some View {
    Group {
      Button(model?.name ?? "Choose your display") { tab = 1 }
      if let model {
        Text(model.bands).font(.headline)
        Button("View model details") { detail = Detail(url: web) }
      }
      Picker("Router", selection: $router) {
        ForEach(data.routers.indices, id: \.self) { Text(data.routers[$0].name) }
      }.pickerStyle(.menu)
      Button("View router guide") {
        detail = Detail(
          url: URL(string: "https://smartframelab.com/tools/wifi-compatibility/")!,
          router: data.routers[router].name)
      }
      ForEach(data.stages.indices, id: \.self) { i in
        VStack(alignment: .leading, spacing: 8) {
          Text(data.stages[i].name).font(.title3.bold())
          Text(data.stages[i].tip)
          Picker("Display result", selection: $answers[i]) {
            ForEach(data.outcomes.indices, id: \.self) { Text(data.outcomes[$0]) }
          }
        }
      }
      Text(advice).font(.headline)
      Button("Preview report") { tab = 3 }
      Button("Clear answers") { answers = [0, 0, 0] }

    }
  }
  var settings: some View {
    NavigationStack {
      Form {
        Section("Appearance") {
          Picker("Theme", selection: $theme) {
            Text("System").tag(0)
            Text("Light").tag(1)
            Text("Dark").tag(2)
          }.pickerStyle(.segmented)
        }
        Section("Privacy") {
          Toggle("Keep up to five phone checks", isOn: $save).onChange(of: save) {
            if !save { last = "" }
          }
          Text(
            "Only the time and response summary are saved locally. Turn this off to clear them. No Wi-Fi names or passwords appear in reports."
          ).font(.footnote).foregroundStyle(.secondary)
        }
        Section("About") {
          LabSignature()
          LabeledContent("Wi-Fi Doctor", value: "0.1.0")
          Button("SmartFrameLab web tool") { detail = Detail(url: web) }
          Button("Hotspot guide") {
            detail = Detail(
              url: URL(string: "https://smartframelab.com/guides/digital-frame-wifi-hotspot/")!)
          }
          Link(destination: URL(string: "https://github.com/smartframelab/calendar-wifi-doctor")!) {
            VStack(alignment: .leading, spacing: 4) {
              Label("GitHub", systemImage: "arrow.up.right")
              Text("smartframelab/calendar-wifi-doctor").font(.footnote)
              Text("Private repository · Access required").font(.caption).foregroundStyle(
                .secondary)
            }
          }
          Text("Built with SwiftUI, Charts and Network.").font(.subheadline)
        }
      }.navigationTitle("Settings")
    }
  }
}

private struct Detail: Identifiable {
  let id = UUID()
  let url: URL
  var router: String? = nil
}

private struct DetailSheet: View {
  let detail: Detail
  @Environment(\.dismiss) private var dismiss
  @State private var failed = false
  @State private var loading = true
  var body: some View {
    NavigationStack {
      ZStack {
        if failed {
          ContentUnavailableView {
            Label("Guide unavailable", systemImage: "wifi.exclamationmark")
          } description: {
            Text("You can still compare home Wi-Fi and a hotspot in the app.")
          } actions: {
            Button("Try again") {
              loading = true
              failed = false
            }
          }
        } else {
          SiteReader(detail: detail, failed: $failed, loading: $loading)
          if loading { ProgressView() }
        }
      }
      .navigationTitle(detail.router ?? "SmartFrameLab")
      .navigationBarTitleDisplayMode(.inline)
      .toolbar { Button("Done") { dismiss() } }
    }
  }
}

private struct SiteReader: UIViewRepresentable {
  let detail: Detail
  @Binding var failed: Bool
  @Binding var loading: Bool
  func makeCoordinator() -> Coordinator { Coordinator(self) }
  func makeUIView(context: Context) -> WKWebView {
    let config = WKWebViewConfiguration()
    config.websiteDataStore = .nonPersistent()
    let view = WKWebView(frame: .zero, configuration: config)
    view.navigationDelegate = context.coordinator
    view.load(URLRequest(url: detail.url, timeoutInterval: 15))
    return view
  }
  func updateUIView(_ view: WKWebView, context: Context) {}
  static func dismantleUIView(_ view: WKWebView, coordinator: Coordinator) {
    view.navigationDelegate = nil
    view.stopLoading()
  }
  @MainActor final class Coordinator: NSObject, WKNavigationDelegate {
    let reader: SiteReader
    var focused = false
    init(_ reader: SiteReader) { self.reader = reader }
    func webView(
      _ view: WKWebView, decidePolicyFor action: WKNavigationAction,
      decisionHandler: @escaping (WKNavigationActionPolicy) -> Void
    ) {
      guard let url = action.request.url, url.scheme == "https" else {
        decisionHandler(.cancel)
        return
      }
      if url.host == "smartframelab.com" && (url.port == nil || url.port == 443)
        && action.targetFrame != nil
      {
        decisionHandler(.allow)
      } else {
        decisionHandler(.cancel)
        if action.navigationType == .linkActivated {
          UIApplication.shared.open(url)
        } else if action.targetFrame?.isMainFrame == true {
          reader.failed = true
        }
      }
    }
    func webView(
      _ view: WKWebView, decidePolicyFor response: WKNavigationResponse,
      decisionHandler: @escaping (WKNavigationResponsePolicy) -> Void
    ) {
      if response.isForMainFrame, let http = response.response as? HTTPURLResponse,
        http.statusCode >= 400
      {
        reader.failed = true
        decisionHandler(.cancel)
      } else {
        decisionHandler(.allow)
      }
    }
    func webView(_ view: WKWebView, didFinish navigation: WKNavigation!) {
      reader.loading = false
      guard !focused, let name = reader.detail.router, view.url?.host == "smartframelab.com" else {
        return
      }
      focused = true
      view.callAsyncJavaScript(
        """
        const menu = document.querySelector('#router');
        const tab = document.querySelector('.tabs [data-go="2"]');
        if (!menu || !tab) return;
        tab.click();
        const option = Array.from(menu.options).find(o => o.text === name);
        if (option) {
          menu.value = option.value;
          menu.dispatchEvent(new Event('change',{bubbles:true}));
        }
        document.querySelector('#context')?.scrollIntoView();
        """, arguments: ["name": name], in: nil, in: .page, completionHandler: nil)
    }
    func webView(_ view: WKWebView, didFail navigation: WKNavigation!, withError error: Error) {
      if (error as NSError).code != NSURLErrorCancelled { reader.failed = true }
    }
    func webView(
      _ view: WKWebView, didFailProvisionalNavigation navigation: WKNavigation!,
      withError error: Error
    ) {
      if (error as NSError).code != NSURLErrorCancelled { reader.failed = true }
    }
  }
}

private struct InterfaceInfo {
  var name = ""
  var ipv4 = ""
  var mask = ""
  var ipv6: [String] = []
  var mtu = 0

  static func numeric(_ address: UnsafeMutablePointer<sockaddr>?) -> String {
    guard let address else { return "" }
    var buffer = [CChar](repeating: 0, count: Int(NI_MAXHOST))
    guard
      getnameinfo(
        address, socklen_t(address.pointee.sa_len), &buffer, socklen_t(buffer.count), nil, 0,
        NI_NUMERICHOST) == 0
    else { return "" }
    return String(cString: buffer)
  }

  static func read(_ name: String) -> Self {
    var result = Self(name: name)
    var head: UnsafeMutablePointer<ifaddrs>?
    guard getifaddrs(&head) == 0, let head else { return result }
    defer { freeifaddrs(head) }
    for entry in sequence(first: head, next: { $0.pointee.ifa_next }) {
      let row = entry.pointee
      guard String(cString: row.ifa_name) == name, let addr = row.ifa_addr else { continue }
      switch Int32(addr.pointee.sa_family) {
      case AF_INET:
        result.ipv4 = numeric(addr)
        result.mask = numeric(row.ifa_netmask)
      case AF_INET6:
        let ip = numeric(addr)
        if !ip.isEmpty { result.ipv6.append(ip) }
      case AF_LINK:
        if let data = row.ifa_data {
          result.mtu = Int(data.assumingMemoryBound(to: if_data.self).pointee.ifi_mtu)
        }
      default: break
      }
    }
    return result
  }
}

@MainActor private final class WirelessAccess: NSObject, ObservableObject, CLLocationManagerDelegate
{
  @Published var ssid = ""
  @Published var security = ""
  @Published var permissionNeeded = false
  private var manager: CLLocationManager?
  private var requestID = UUID()

  func request() {
    let location = CLLocationManager()
    manager = location
    location.delegate = self
    if location.authorizationStatus == .notDetermined {
      location.requestWhenInUseAuthorization()
    } else {
      update()
    }
  }

  nonisolated func locationManagerDidChangeAuthorization(_ manager: CLLocationManager) {
    Task { @MainActor [weak self] in self?.update() }
  }

  func update(active: Bool = true) {
    let id = UUID()
    requestID = id
    ssid = ""
    security = ""
    guard active else { return }
    #if !targetEnvironment(simulator)
      if let manager {
        permissionNeeded =
          [.restricted, .denied].contains(manager.authorizationStatus)
          || (manager.authorizationStatus != .notDetermined
            && manager.accuracyAuthorization != .fullAccuracy)
      }
      NEHotspotNetwork.fetchCurrent { [weak self] network in
        guard let self, self.requestID == id, let network else { return }
        self.ssid = network.ssid
        switch network.securityType {
        case .open: self.security = "Open"
        case .WEP: self.security = "WEP"
        case .personal: self.security = "WPA family · Personal"
        case .enterprise: self.security = "WPA family · Enterprise"
        default: self.security = "Not reported"
        }
      }
    #endif
  }
}

private struct CurrentNetwork: View {
  let path: Network.NWPath
  let wifi: Bool
  @StateObject private var access = WirelessAccess()
  @Environment(\.scenePhase) var phase
  @State private var info = InterfaceInfo()
  @State private var dns: [String] = []
  @State private var refreshed = Date.now

  func refresh() {
    let interface = path.availableInterfaces.first { $0.type == .wifi }
    info = wifi ? InterfaceInfo.read(interface?.name ?? "en0") : InterfaceInfo()
    dns = wifi ? SystemResolvers() : []
    access.update(active: wifi)
    refreshed = .now
  }
  var body: some View {
    VStack(alignment: .leading, spacing: 14) {
      HStack {
        Text("Current Wi-Fi").font(.title3.bold())
        Spacer()
        Text(refreshed, style: .time).font(.caption).foregroundStyle(.secondary)
        Button(action: refresh) {
          Image(systemName: "arrow.clockwise").frame(width: 44, height: 44)
        }
        .accessibilityLabel("Refresh network details")
      }
      #if targetEnvironment(simulator)
        Label("Simulator · Mac connection", systemImage: "desktopcomputer").font(
          .subheadline.bold())
        Text(
          "These settings come from the simulator. Wi-Fi name, security, band and signal are unavailable here."
        )
        .font(.footnote).foregroundStyle(.secondary)
      #else
        if wifi {
          if !access.ssid.isEmpty {
            LabeledContent("Network", value: access.ssid)
            LabeledContent("Security", value: access.security)
          } else {
            Text(
              "iOS may require precise location access to show the network name and security. The app never requests coordinates."
            )
            .font(.footnote).foregroundStyle(.secondary)
            if access.permissionNeeded {
              Link(
                "Open app settings", destination: URL(string: UIApplication.openSettingsURLString)!)
            } else {
              Button("Show network name and security") { access.request() }
            }
          }
          Text("iOS does not report the Wi-Fi band or signal level here.").font(.footnote)
            .foregroundStyle(.secondary)
        }
      #endif
      LabeledContent("Wi-Fi route", value: wifi ? "Active" : "Unavailable")
      if wifi {
        if !info.name.isEmpty { LabeledContent("Interface", value: info.name) }
        LabeledContent("IPv4 address", value: info.ipv4.isEmpty ? "Not reported" : info.ipv4)
        if !info.mask.isEmpty { LabeledContent("Subnet mask", value: info.mask) }
        let gateways = path.gateways.map { String(describing: $0) }
        LabeledContent(
          "Gateway", value: gateways.isEmpty ? "Not reported" : gateways.joined(separator: "\n"))
        LabeledContent(
          "System DNS",
          value: dns.isEmpty
            ? (path.supportsDNS ? "Configured" : "Not reported") : dns.joined(separator: "\n"))
        if !info.ipv6.isEmpty {
          DisclosureGroup("IPv6 addresses (\(info.ipv6.count))") {
            ForEach(info.ipv6, id: \.self) { Text($0).font(.footnote.monospaced()) }
          }
        } else {
          LabeledContent("IPv6", value: path.supportsIPv6 ? "Supported" : "Not reported")
        }
        if info.mtu > 0 { LabeledContent("MTU", value: "\(info.mtu) bytes") }
        LabeledContent("Low Data Mode", value: path.isConstrained ? "On" : "Off")
        LabeledContent("Metered by iOS", value: path.isExpensive ? "Yes" : "No")
        Text("Network names and addresses stay on this screen and are excluded from reports.").font(
          .footnote
        ).foregroundStyle(.secondary)
      }
    }.font(.subheadline)
      .onAppear(perform: refresh)
      .onChange(of: path) { refresh() }
      .onChange(of: phase) { if phase == .active { refresh() } }
  }
}

@MainActor final class NearbyBrowser: ObservableObject {
  @Published var results: [String: [String]] = [:]
  @Published var running = false
  @Published var blocked = false
  private var browsers: [NWBrowser] = []
  private var timer: Task<Void, Never>?
  func stop(clear: Bool = false) {
    timer?.cancel()
    for browser in browsers { browser.cancel() }
    browsers.removeAll()
    running = false
    if clear {
      results = [:]
      blocked = false
    }
  }
  func start() {
    stop(clear: true)
    running = true
    for (label, type) in [("AirPlay", "_airplay._tcp"), ("Google Cast", "_googlecast._tcp")] {
      let params = NWParameters()
      params.requiredInterfaceType = .wifi
      let browser = NWBrowser(for: .bonjour(type: type, domain: "local."), using: params)
      browsers.append(browser)
      browser.stateUpdateHandler = { [weak self, weak browser] state in
        Task { @MainActor in
          guard let self, let browser, self.browsers.contains(where: { $0 === browser }) else {
            return
          }
          switch state {
          case .failed, .waiting: self.blocked = true
          default: break
          }
        }
      }
      browser.browseResultsChangedHandler = { [weak self, weak browser] values, _ in
        Task { @MainActor in
          guard let self, let browser, self.browsers.contains(where: { $0 === browser }) else {
            return
          }
          self.results[label] = values.compactMap { value -> String? in
            if case .service(let name, _, _, _) = value.endpoint { return name }
            return nil
          }.sorted()
        }
      }
      browser.start(queue: .main)
    }
    timer = Task { [weak self] in
      try? await Task.sleep(for: .seconds(15))
      if !Task.isCancelled { self?.stop() }
    }
  }
}
struct NearbyView: View {
  let wifi: Bool
  @StateObject private var browser = NearbyBrowser()
  @State private var started = false
  @Environment(\.scenePhase) var phase
  var body: some View {
    VStack(alignment: .leading, spacing: 8) {
      Button {
        if browser.running {
          browser.stop()
        } else {
          started = true
          browser.start()
        }
      } label: {
        Label(
          browser.running ? "Stop discovery" : "Find nearby displays", systemImage: "airplayvideo")
      }
      .buttonStyle(.borderless).disabled(!wifi)
      Text(
        !wifi
          ? "Connect to Wi-Fi to search."
          : "Look for AirPlay and Google Cast for 15 seconds. Many frames never advertise either service."
      ).font(.footnote).foregroundStyle(.secondary)
      ForEach(browser.results.keys.sorted(), id: \.self) { key in
        ForEach(Array(Set(browser.results[key] ?? [])).sorted(), id: \.self) { name in
          Text(name + " · " + key).font(.subheadline)
        }
      }
      if browser.blocked {
        Link(
          "Discovery limited · Check Local Network access",
          destination: URL(string: UIApplication.openSettingsURLString)!
        ).font(.footnote)
      } else if started && !browser.running && browser.results.values.allSatisfy({ $0.isEmpty }) {
        Text("No services found. Your frame could still be online.").font(.footnote)
      }
    }.onDisappear {
      browser.stop(clear: true)
      started = false
    }
    .onChange(of: wifi) {
      browser.stop(clear: true)
      started = false
    }
    .onChange(of: phase) {
      if phase == .background {
        browser.stop(clear: true)
        started = false
      }
    }
  }
}
