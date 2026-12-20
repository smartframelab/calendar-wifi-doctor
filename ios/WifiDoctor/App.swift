import Charts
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
          Text("Last saved phone check").font(.headline)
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
      if save && !doctor.running && doctor.samples.count == 6 {
        last = Date.now.formatted() + " · " + doctor.summary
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
              Image(systemName: doctor.samples.isEmpty ? "wifi" : "wifi.exclamationmark")
                .font(.system(size: 44, weight: .medium)).foregroundStyle(.tint)
            }
          }.frame(width: 116, height: 116)
          Text(doctor.message).font(.title2.bold())
          if !doctor.running && doctor.median == nil {
            Text(
              doctor.samples.isEmpty
                ? "Check how quickly this device reaches SmartFrameLab over Wi-Fi."
                : "SmartFrameLab may be unavailable. Try opening another site on this device."
            )
            .font(.subheadline).foregroundStyle(.secondary).frame(maxWidth: 310)
          }
          if !doctor.samples.isEmpty {
            Text(doctor.summary).font(.subheadline).foregroundStyle(.secondary)
            if doctor.median != nil {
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
        if let path = doctor.path {
          let protocols = [path.supportsIPv4 ? "IPv4" : "", path.supportsIPv6 ? "IPv6" : ""]
            .filter { !$0.isEmpty }.joined(separator: "  ")
          VStack(alignment: .leading, spacing: 14) {
            Text("This device").font(.headline)
            LabeledContent("Wi-Fi", value: doctor.wifi ? "Connected" : "Unavailable")
            if !protocols.isEmpty { LabeledContent("IP support", value: protocols) }
            LabeledContent("Low Data Mode", value: path.isConstrained ? "On" : "Off")
          }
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

  var devices: some View {
    NavigationStack {
      List {
        Section("Compatibility · " + data.checked) {
          ForEach(
            data.devices.filter {
              search.isEmpty || $0.name.localizedCaseInsensitiveContains(search)
            }, id: \.name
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
          Toggle("Remember last phone check", isOn: $save).onChange(of: save) {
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
