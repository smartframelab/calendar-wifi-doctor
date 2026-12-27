import Charts
import EventKitUI
import UniformTypeIdentifiers
import CoreLocation
import Network
import NetworkExtension
import PhotosUI
import SwiftUI
import WebKit

extension View {
  fileprivate func panel() -> some View {
    frame(maxWidth: .infinity, alignment: .leading).padding(20)
      .background(
        Color(uiColor: .secondarySystemGroupedBackground),
        in: RoundedRectangle(cornerRadius: 28, style: .continuous))
  }
}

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
        Text("SMARTFRAMELAB").font(.caption.weight(.semibold)).tracking(1.2).lineLimit(1).minimumScaleFactor(0.55)
      }
      .foregroundStyle(.primary)
      .frame(minHeight: 44)
    }.buttonStyle(.plain).accessibilityLabel(tr("SmartFrameLab website"))
  }
}

private let brandTint = Color(
  uiColor: UIColor {
    $0.userInterfaceStyle == .dark ? .systemRed : UIColor(red: 0.8, green: 0, blue: 0.095, alpha: 1)
  })

struct Home: View {
  @AppStorage("language") private var language = "auto"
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
  @State private var nearby = false
  @State private var router = 0
  @State private var deliveryTask = DeliveryTask.event
  @State private var trial = CalendarTrial()
  @State private var fileSummary: CalendarFileSummary?
  @State private var importedCheck: DisplayReceipt?
  @State private var receiptHistory = ReceiptHistory()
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
  private var activated: Bool { deliveryTask.activated(answers) }
  private var stages: [Int] { deliveryTask.stages(hosting: doctor.hosting, answers: answers) }
  var advice: String {
    if deliveryTask == .activation {
      if activated {
        return tr("Activation succeeded. Keep the display paired. Choose an event or photo to test delivery.")
      }
      return tr("Record the setup error. Do not reset an activated display to repeat this test.")
    }
    return doctor.hosting && answers[1] == 0
      ? tr("Check the display over the hotspot. Record only the selected task.")
      : tr(data.results[answers.map(String.init).joined()]!)
  }
  var report: String {
    let note =
      doctor.hosting
      ? tr("Hotspot on this phone · hotspot probe skipped")
      : doctor.snapshots.isEmpty
        ? tr("Current phone check:") + " " + doctor.summary : tr("Network labels chosen manually")
    var lines = ["Digital Calendar & Frame Wi-Fi Doctor", deliveryTask.label, note]
    for i in stages {
      lines.append(
        ProbeResult.reportLine(tr(data.stages[i].name), tr(data.outcomes[answers[i]]), doctor.snapshots[i]?.summary))
    }
    if let importedCheck { lines.append(importedCheck.summary) }
    return (lines + [advice, "https://smartframelab.com/tools/wifi-compatibility/"]).joined(separator: "\n\n")
  }
  private func clearComparison() {
    doctor.clearComparison()
    importedCheck = nil
    answers = [0, 0, 0]
  }
  var body: some View {
    TabView(selection: $tab) {
      check.tabItem { Label(tr("Check"), systemImage: "wifi") }
        .tag(0)
      devices.tabItem { Label(tr("Devices"), systemImage: "display") }.tag(1)
      page(tr("Hotspot")) { hotspot }.tabItem { Label(tr("Hotspot"), systemImage: "personalhotspot") }.tag(
        2)
      page(tr("Report")) {
        VStack(alignment: .leading, spacing: 12) {
          Label(model?.name ?? tr("Display delivery"), systemImage: "display").font(.headline)
          Text(deliveryTask.label).font(.subheadline)
          Text(advice)
          if doctor.hosting { Text(tr("Hotspot on this phone · probe skipped")).foregroundStyle(.tint) }
        }.panel()
        VStack(alignment: .leading, spacing: 16) {
          ForEach(stages, id: \.self) { i in
            LabeledContent(
              tr(data.stages[i].name),
              value: answers[i] == 0 ? tr("Display untested") : tr(data.outcomes[answers[i]]))
            if let sample = doctor.snapshots[i] { Text(tr("Phone ·") + " " + sample.local).font(.footnote) }
          }
          if let importedCheck {
            Text(importedCheck.summary).font(.subheadline)
            Button(tr("Remove display result"), role: .destructive) { self.importedCheck = nil }
          }
          if !doctor.running { ReportPreview(text: report) }
        }.panel()
        if let summary = trial.summary {
          VStack(alignment: .leading, spacing: 10) {
            Label(tr("Calendar sync test"), systemImage: "calendar.badge.clock").font(.headline)
            Text(trial.advice)
            ReportPreview(text: summary)
          }.panel()
        }
        if let fileSummary {
          VStack(alignment: .leading, spacing: 10) {
            Label(tr("ICS file check"), systemImage: "doc.text.magnifyingglass").font(.headline)
            ReportPreview(text: fileSummary.summary)
            Button(tr("Clear ICS results"), role: .destructive) { self.fileSummary = nil }
          }.panel()
        }
        if save && !last.isEmpty {
          Text(tr("Recent phone checks")).font(.headline)
          Text(last).panel()
        }
      }.tabItem { Label(tr("Report"), systemImage: "doc.text") }.tag(3)
      settings.tabItem { Label(tr("Settings"), systemImage: "gearshape") }.tag(4)
    }
    .environment(\.locale, Locale(identifier: Languages.resolve(language)))
    .tint(brandTint)
    .sheet(isPresented: $nearby) {
      NearbyView(doctor: doctor, model: model?.name) {
        nearby = false
        tab = 2
      }.tint(brandTint)
    }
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
        VStack(alignment: .leading, spacing: 16) { content() }
          .frame(maxWidth: 600, alignment: .leading).padding(16)
      }.background(Color(uiColor: .systemGroupedBackground)).navigationTitle(title)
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

  private enum Tool: String, Identifiable {
    case network = "Network details"
    case requests = "Request details"
    case service = "API test"
    case display = "Display check"
    case calendar = "Calendar sync test"
    case file = "ICS file check"
    var id: String { rawValue }
  }
  @State private var activeTool: Tool?
  @StateObject private var networkName = WirelessAccess()
  @Environment(\.dynamicTypeSize) private var typeSize
  @Environment(\.accessibilityReduceMotion) private var reduceMotion

  private func quickTool(_ name: String, _ icon: String, _ action: @escaping () -> Void)
    -> some View
  {
    Button(action: action) {
      VStack(alignment: .leading, spacing: 12) {
        Image(systemName: icon).font(.title2).foregroundStyle(.tint)
        Text(name).font(.subheadline.weight(.semibold)).fixedSize(horizontal: false, vertical: true)
      }.panel().contentShape(Rectangle())
    }.buttonStyle(.plain)
  }

  private var networkSummary: some View {
    Button {
      activeTool = .network
    } label: {
      HStack(spacing: 14) {
        if !typeSize.isAccessibilitySize {
          Image(systemName: doctor.wifi ? "wifi" : "wifi.slash").font(.title2).foregroundStyle(.tint)
            .accessibilityHidden(true)
        }
        VStack(alignment: .leading, spacing: 4) {
          Text(
            doctor.wifi
              ? (networkName.ssid.isEmpty ? tr("Current Wi-Fi") : networkName.ssid) : tr("Wi-Fi offline")
          ).font(.headline)
          #if targetEnvironment(simulator)
            Text(doctor.wifi ? tr("Simulator · Mac connection") : tr("No Wi-Fi route"))
              .font(.subheadline).foregroundStyle(Color.primary.opacity(0.76))
          #else
            Text(
              doctor.wifi
                ? (networkName.security.isEmpty ? tr("Wi-Fi route active") : tr(networkName.security))
                : tr("No Wi-Fi route")
            )
            .font(.subheadline).foregroundStyle(Color.primary.opacity(0.76))
          #endif
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        Image(systemName: "chevron.right").font(.system(size: 16, weight: .bold))
          .foregroundStyle(.tint).accessibilityHidden(true)
      }.panel().contentShape(Rectangle())
    }.buttonStyle(.plain)
      .onAppear { networkName.update(active: doctor.wifi) }
      .onChange(of: doctor.path) { networkName.update(active: doctor.wifi) }
      .onChange(of: phase) { if phase == .active { networkName.update(active: doctor.wifi) } }
  }
  private var shortcuts: some View {
    LazyVGrid(
      columns: Array(
        repeating: GridItem(.flexible(), spacing: 12), count: typeSize >= .xxLarge ? 1 : 2),
      spacing: 12
    ) {
      quickTool(tr("Display check"), "qrcode") { activeTool = .display }
      quickTool(tr("Calendar sync test"), "calendar.badge.clock") { activeTool = .calendar }
      quickTool(tr("ICS file check"), "doc.text.magnifyingglass") { activeTool = .file }
      quickTool(tr("Nearby Devices"), "dot.radiowaves.left.and.right") { nearby = true }
      quickTool(tr("Hotspot"), "personalhotspot") { tab = 2 }
      quickTool(tr("API test"), "chevron.left.forwardslash.chevron.right") { activeTool = .service }
      quickTool(tr("Network details"), "slider.horizontal.3") { activeTool = .network }
      quickTool(tr("Report"), "doc.text") { tab = 3 }
    }
  }
  private var gauge: some View {
    ZStack {
      Circle().trim(from: 0, to: 0.75).stroke(
        brandTint.opacity(0.11), style: StrokeStyle(lineWidth: 6, lineCap: .round)
      ).rotationEffect(.degrees(135))
      Circle().trim(from: 0, to: 0.75 * CGFloat(doctor.samples.count) / CGFloat(ProbeResult.count))
        .stroke(brandTint, style: StrokeStyle(lineWidth: 6, lineCap: .round)).rotationEffect(
          .degrees(135)
        )
        .animation(reduceMotion ? nil : .easeOut(duration: 0.25), value: doctor.samples.count)
      if doctor.running {
        Text("\(doctor.samples.count)/\(ProbeResult.count)").font(.headline.monospacedDigit())
      } else if let ms = doctor.median {
        VStack(spacing: 0) {
          Text("\(ms)").font(.title.bold()).monospacedDigit().lineLimit(1).minimumScaleFactor(0.65).frame(maxWidth: 92)
          Text("ms").foregroundStyle(.secondary)
        }
      } else {
        Image(systemName: doctor.samples.isEmpty ? "wifi" : "network.slash").font(
          .system(size: 40, weight: .medium)
        ).foregroundStyle(.tint)
      }
    }.frame(width: 116, height: 116)
      .accessibilityHidden(true)
  }
  private var responseChart: some View {
    Chart(doctor.samples.indices, id: \.self) { i in
      if let ms = doctor.samples[i] {
        LineMark(
          x: .value(tr("Request"), i), y: .value("ms", ms),
          series: .value(tr("Run"), doctor.samples.prefix(i).filter { $0 == nil }.count)
        ).foregroundStyle(brandTint)
        PointMark(x: .value(tr("Request"), i), y: .value("ms", ms)).foregroundStyle(brandTint)
      }
    }.chartXScale(domain: 0...ProbeResult.count - 1).chartXAxis(.hidden).chartYAxis(.hidden).frame(
      width: 185, height: 40)
      .accessibilityElement(children: .ignore)
      .accessibilityLabel(tr("Request details ›"))
      .accessibilityValue(doctor.samples.enumerated().map { index, value in
        let time = value.map { "\($0) ms" } ?? tr("Failed")
        return "\(tr("Request")) \(index + 1), \(time)"
      }.joined(separator: ", "))
  }
  var check: some View {
    ScrollView {
      VStack(alignment: .leading, spacing: 14) {
        HStack {
          LabSignature()
          Spacer()
          Button {
            tab = 4
          } label: {
            Image(systemName: "gearshape").font(.title3).frame(width: 44, height: 44)
          }
          .accessibilityLabel(tr("Open settings")).foregroundStyle(.primary)
        }
        let titleLayout = typeSize >= .xxLarge
          ? AnyLayout(VStackLayout(alignment: .leading, spacing: 6))
          : AnyLayout(HStackLayout())
        titleLayout {
          Text("Wi-Fi Doctor").font(.title2.bold()).accessibilityAddTraits(.isHeader)
          if typeSize < .xxLarge { Spacer() }
          Button(model == nil ? tr("Choose display") : tr("My display")) { tab = 1 }.font(
            .subheadline.weight(.medium))
        }
        networkSummary
        if doctor.hosting && !doctor.wifi {
          checkRow(tr("Record hotspot delivery"), icon: "personalhotspot", destination: 2).panel()
        } else {
          VStack(spacing: 12) {
            if typeSize >= .xxLarge {
              if doctor.running {
                ProgressView(value: Double(doctor.samples.count), total: Double(ProbeResult.count))
                  .accessibilityLabel(tr("Request progress"))
              } else if let ms = doctor.median {
                Text("\(ms) ms").font(.title.bold()).monospacedDigit().accessibilityHidden(true)
              }
            } else {
              gauge
            }
            Text(doctor.message).font(.title2.bold()).accessibilityAddTraits(.isHeader)
            if let hint = doctor.hint {
              Text(hint)
                .font(.subheadline).foregroundStyle(Color.primary.opacity(0.76)).frame(maxWidth: 310)
            }
            if doctor.running || !doctor.samples.isEmpty {
              CopyResult(value: doctor.summary)
              if doctor.median != nil { responseChart }
              if !doctor.running { Button(tr("Request details ›")) { activeTool = .requests } }
            }
            Button {
              doctor.running ? doctor.stop() : doctor.start()
            } label: {
              Text(
                doctor.running ? tr("Stop") : doctor.samples.isEmpty ? tr("Run Wi-Fi check") : tr("Check again")
              )
              .fontWeight(.semibold).frame(maxWidth: .infinity)
            }.buttonStyle(.borderedProminent).controlSize(.large).disabled(!doctor.wifi)
              .padding(.top, 6)
            if !doctor.wifi {
              checkRow(tr("Using a phone hotspot?"), icon: "personalhotspot", destination: 2)
            }
          }.frame(maxWidth: .infinity).multilineTextAlignment(.center).panel()
        }
        shortcuts
        if save, let recent = last.split(separator: "\n").first {
          Button {
            tab = 3
          } label: {
            VStack(alignment: .leading, spacing: 6) {
              Text(tr("Last check  ›")).font(.headline)
              Text(String(recent)).font(.subheadline).foregroundStyle(.secondary)
            }.panel()
          }.buttonStyle(.plain)
        }
      }.frame(maxWidth: 560, alignment: .leading).padding(.horizontal, 16).padding(.vertical, 10)
    }.background(Color(uiColor: .systemGroupedBackground))
      .sheet(item: $activeTool, onDismiss: { networkName.update(active: doctor.wifi) }) { tool in
        NavigationStack {
          ScrollView {
            VStack(alignment: .leading, spacing: 12) {
              switch tool {
              case .display: DisplayImportView(result: $importedCheck, history: $receiptHistory)
              case .calendar: CalendarTrialView(trial: $trial)
              case .file: CalendarFileView(summary: $fileSummary)
              case .network:
                if let path = doctor.path {
                  CurrentNetwork(path: path, wifi: doctor.wifi)
                } else {
                  Text(tr("Waiting for a network route."))
                }
              case .requests: connectionBreakdown
              case .service:
                if !doctor.wifi { Text(tr("Connect to Wi-Fi to send a request.")) }
                ServiceCheck(available: doctor.wifi && !doctor.running)
              }
            }.padding(20)
          }.navigationTitle(tr(tool.rawValue)).navigationBarTitleDisplayMode(.inline)
            .toolbar { Button(tr("Done")) { activeTool = nil } }
        }.tint(brandTint).presentationDragIndicator(.visible)
      }
  }

  private var connectionBreakdown: some View {
    VStack(alignment: .leading, spacing: 14) {
      Text(tr("Connection details")).font(.headline)
      CopyResult(value: "GET " + ProbeResult.endpoint.absoluteString)
      if let first = doctor.details.first {
        if let dns = first.dns { LabeledContent(tr("DNS lookup"), value: "\(dns) ms") }
        if let connect = first.connection {
          LabeledContent(tr("Connection setup"), value: "\(connect) ms")
        }
        if let tls = first.tls { LabeledContent(tr("TLS handshake"), value: "\(tls) ms") }
        if let firstByte = first.firstByte {
          LabeledContent(tr("Time to first byte"), value: "\(firstByte) ms")
        }
      }
      DisclosureGroup(tr("Requests") + " · \(doctor.details.count)") {
        ForEach(doctor.details.indices, id: \.self) { i in
          let item = doctor.details[i]
          CopyResult(value: "#\(i+1) · \(item.result) · \(item.elapsed) ms")
        }
        Text(
          tr("Phase timings are from the first request. Each total includes any wait for an error response.")
        )
        .font(.footnote).foregroundStyle(.secondary)
      }
    }.monospacedDigit()
  }

  private var nearbyButton: some View {
    Button {
      nearby = true
    } label: {
      HStack(spacing: 12) {
        Image(systemName: "airplayvideo").foregroundStyle(.tint).frame(width: 24)
        Text(tr("Nearby Devices"))
        Spacer()
        Image(systemName: "chevron.right").font(.caption.bold()).foregroundStyle(.tertiary)
      }.frame(minHeight: 44).contentShape(Rectangle())
    }.buttonStyle(.plain).accessibilityHint(
      tr("Look for AirPlay and Google Cast on this Wi-Fi network"))
  }
  @State private var notices = false
  var devices: some View {
    let groups = Dictionary(grouping: matches) { String($0.name.prefix(1)).uppercased() }
    let letters = groups.keys.sorted()
    return NavigationStack {
      ScrollViewReader { proxy in
        List {
          Section {
            nearbyButton
            Picker(tr("Display radio"), selection: $radioFilter) {
              Text(tr("All models")).tag("")
              Text(tr("Dual band")).tag("dual")
              Text(tr("2.4 GHz only")).tag("single")
              Text(tr("2.4 GHz listed")).tag("listed24")
              Text(tr("Unspecified")).tag("unknown")
            }
          }
          Section(tr("Models") + " · \(matches.count)/\(data.devices.count) · " + data.checked) {
            if matches.isEmpty {
              Button(tr("Clear filters")) {
                search = ""
                radioFilter = ""
              }
            }
          }
          ForEach(letters, id: \.self) { letter in
            Section {
              Text(letter).font(.headline).id(letter)
              ForEach(
                (groups[letter] ?? []).sorted {
                  $0.name.localizedCaseInsensitiveCompare($1.name) == .orderedAscending
                }, id: \.name
              ) { item in
                Button {
                  if model?.name != item.name {
                    clearComparison()
                    trial = CalendarTrial()
                    fileSummary = nil
                  }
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
          }
        }.listStyle(.insetGrouped)
          .scrollDismissesKeyboard(.immediately)
          .safeAreaInset(edge: .trailing, spacing: 0) {
            if letters.count > 1 {
              GeometryReader { geo in
                VStack(spacing: 0) {
                  ForEach(letters, id: \.self) { letter in
                    Button(letter) { proxy.scrollTo(letter, anchor: .top) }
                      .font(.caption2.bold()).frame(maxWidth: .infinity, maxHeight: .infinity)
                  }
                }.frame(height: geo.size.height).contentShape(Rectangle())
                  .simultaneousGesture(
                    DragGesture(minimumDistance: 2).onChanged { gesture in
                      let index = Int(
                        gesture.location.y / max(1, geo.size.height) * CGFloat(letters.count))
                      if letters.indices.contains(index) {
                        proxy.scrollTo(letters[index], anchor: .top)
                      }
                    })
              }.frame(width: 28)
            }
          }
      }.navigationTitle(tr("Devices")).searchable(
        text: $search, prompt: tr("Brand or model"))
    }
  }
  var hotspot: some View {
    Group {
      VStack(alignment: .leading, spacing: 10) {
        Picker(tr("Test task"), selection: $deliveryTask) {
          ForEach(DeliveryTask.allCases, id: \.self) { item in Text(item.label).tag(item) }
        }.disabled(doctor.running).onChange(of: deliveryTask) { clearComparison() }
        Text(tr("Use the same task and account throughout. Changing the task clears these results."))
          .font(.footnote).foregroundStyle(.secondary)
        if !activated { Text(deliveryTask.instruction).font(.subheadline) }
        Toggle(tr("This phone hosts the hotspot"), isOn: $doctor.hosting)
          .font(.headline).disabled(doctor.running || activated).onChange(of: doctor.hosting) { clearComparison() }
        if !activated {
          Text(
            doctor.hosting
              ? tr("Join the display to this hotspot. Mobile data may apply.")
              : tr("Using another phone’s hotspot? Join it on both devices. Phone checks are optional.")
          ).font(.subheadline).foregroundStyle(.secondary)
        }
      }.panel()
      VStack(alignment: .leading, spacing: 12) {
        Button(model?.name ?? tr("Choose your display")) { tab = 1 }
        if let model {
          Text(model.bands).font(.headline)
          Button(tr("View model details")) { detail = Detail(url: web) }
        }
        DisclosureGroup(tr("Router options")) {
          Picker(tr("Router"), selection: $router) {
            ForEach(data.routers.indices, id: \.self) { Text(data.routers[$0].name) }
          }.pickerStyle(.menu).onChange(of: router) { clearComparison() }
          Button(tr("View router guide")) {
            detail = Detail(
              url: URL(string: "https://smartframelab.com/tools/wifi-compatibility/")!,
              router: data.routers[router].name)
          }
        }
      }.panel()
      ForEach(stages, id: \.self) { i in
        VStack(alignment: .leading, spacing: 8) {
          Text(tr(data.stages[i].name)).font(.title3.bold())
          if deliveryTask == .activation && !activated {
            Text(tr("Record the setup error. Do not reset an activated display to repeat this test."))
              .font(.footnote).foregroundStyle(.secondary)
          }
          if doctor.hosting && i == 1 {
            Label(tr("Phone check skipped"), systemImage: "personalhotspot").foregroundStyle(.tint)
          } else {
            if deliveryTask != .activation {
              DisclosureGroup(tr("How to test")) {
                Text(i == 0 ? deliveryTask.instruction : tr(data.stages[i].tip)).font(.subheadline)
              }
            }
            let active = doctor.testingStep == i
            let saved = doctor.snapshots[i]
            if !activated && (active || doctor.wifi) {
              Button {
                if active { doctor.stop() } else { doctor.start(step: i) }
              } label: {
                Text(
                  active
                    ? tr("Stop ·") + " " + doctor.summary
                    : (saved == nil ? tr("Check phone") : tr("Recheck phone")) + " · " + tr("Step") + " \(i+1)"
                ).frame(maxWidth: .infinity)
              }.buttonStyle(.borderedProminent).disabled(
                !active && (doctor.running || !doctor.wifi))
            }
            if let saved { Text(tr("Last completed ·") + " " + saved.local).font(.subheadline) }
          }
          Picker(deliveryTask.label, selection: $answers[i]) {
            ForEach(data.outcomes.indices, id: \.self) { Text(tr(data.outcomes[$0])) }
          }.disabled(activated || doctor.running)
        }.panel()
      }
      Text(advice).font(.headline).panel()
      Button(tr("Preview report")) { tab = 3 }
      Button(tr("Clear comparison")) { clearComparison() }

    }
  }
  private func projectRow(_ name: String, _ icon: String, _ url: URL) -> some View {
    Link(destination: url) {
      HStack(spacing: 12) {
        Image(systemName: icon).frame(width: 22).foregroundStyle(.tint)
        Text(name).fontWeight(.medium)
        Spacer()
        Image(systemName: "chevron.right").font(.caption.bold()).foregroundStyle(.tertiary)
      }.frame(minHeight: 36).contentShape(Rectangle())
    }.buttonStyle(.plain).listRowSeparator(.hidden)
  }
  var settings: some View {
    NavigationStack {
      Form {
        Picker(tr("Language"), selection: $language) {
          ForEach(Languages.options, id: \.self) { code in
            Text(Languages.names[code] ?? tr("Follow device")).tag(code)
          }
        }
        Section(tr("About")) {
          LabSignature()
          Text("Digital Calendar & Frame Wi-Fi Doctor").font(.headline)
          projectRow(tr("Web checker"), "globe", web)
          projectRow(
            tr("More projects"), "square.grid.2x2",
            URL(string: "https://smartframelab.com/about/#projects")!)
          projectRow(
            tr("Hotspot guide"), "personalhotspot",
            URL(string: "https://smartframelab.com/guides/digital-frame-wifi-hotspot/")!)
        }
        Section {
          Link(destination: URL(string: "https://github.com/smartframelab/calendar-wifi-doctor")!) {
            VStack(alignment: .leading, spacing: 10) {
              HStack(spacing: 12) {
                Image("GitHubMark").resizable().frame(width: 32, height: 32)
                VStack(alignment: .leading) {
                  Text(tr("GitHub · Source & license")).font(.headline)
                  Text("v0.9.6-dev · Dec 27, 2026").font(.caption)
                }
              }
              HStack {
                Text("smartframelab/calendar-wifi-doctor").font(.footnote)
                Spacer()
                Image(systemName: "arrow.up.right").font(.caption)
              }
              Text(tr("Android releases and iOS source")).font(.caption).foregroundStyle(.secondary)
            }.padding(.vertical, 6)
          }.tint(.primary)
          Button(tr("MITNC-1.0 · License & notices")) { notices = true }.tint(.primary)
        }
        Section(tr("Privacy")) {
          Toggle(tr("Keep up to five phone checks"), isOn: $save).onChange(of: save) {
            if !save { last = "" }
          }
          Text(
            tr("Only the time and response summary are saved locally. Turn this off to clear them. No Wi-Fi names or passwords appear in reports.")
          ).font(.footnote).foregroundStyle(.secondary)
        }
        Section(tr("Local network")) {
          nearbyButton
          Link(tr("Open app settings"), destination: URL(string: UIApplication.openSettingsURLString)!)
          Text(
            tr("Local Network access is used when you start discovery. Service names are never saved or shared.")
          ).font(.footnote).foregroundStyle(.secondary)
        }
      }.navigationTitle(tr("Settings"))
        .toolbar {
          ToolbarItem(placement: .topBarTrailing) {
            Menu {
              Picker(tr("Theme"), selection: $theme) {
                Text(tr("System")).tag(0)
                Text(tr("Light")).tag(1)
                Text(tr("Dark")).tag(2)
              }
            } label: {
              Label(tr("Theme"), systemImage: "circle.lefthalf.filled").foregroundStyle(.primary)
            }
          }
        }.sheet(isPresented: $notices) {
          NavigationStack {
            ScrollView {
              if let url = Bundle.main.url(forResource: "Notices", withExtension: "txt"),
                let contents = try? String(contentsOf: url, encoding: .utf8)
              {
                Text(contents).font(.footnote).textSelection(.enabled).padding()
              } else {
                Link("MITNC-1.0", destination: URL(string: "https://github.com/the-shop/mitnc")!)
              }
            }.navigationTitle(tr("License & notices")).navigationBarTitleDisplayMode(.inline)
              .toolbar { Button(tr("Done")) { notices = false } }
          }
        }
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
  @State private var failure = ""
  @State private var loading = true
  var body: some View {
    NavigationStack {
      ZStack {
        if !failure.isEmpty {
          ContentUnavailableView {
            Label(tr("Guide unavailable"), systemImage: "wifi.exclamationmark")
          } description: {
            Text(failure)
            CopyResult(value: detail.url.absoluteString)
          } actions: {
            Link(tr("Open in browser"), destination: detail.url)
            Button(tr("Try again")) {
              loading = true
              failure = ""
            }
          }
        } else {
          SiteReader(detail: detail, failure: $failure, loading: $loading)
          if loading { ProgressView() }
        }
      }
      .navigationTitle(detail.router ?? "SmartFrameLab")
      .navigationBarTitleDisplayMode(.inline)
      .toolbar { Button(tr("Done")) { dismiss() } }
    }
  }
}

private struct SiteReader: UIViewRepresentable {
  let detail: Detail
  @Binding var failure: String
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
          reader.failure = tr("Redirect blocked")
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
        reader.failure = "HTTP " + String(http.statusCode)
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
      if (error as NSError).code != NSURLErrorCancelled {
        reader.failure = error.localizedDescription
      }
    }
    func webView(
      _ view: WKWebView, didFailProvisionalNavigation navigation: WKNavigation!,
      withError error: Error
    ) {
      if (error as NSError).code != NSURLErrorCancelled {
        reader.failure = error.localizedDescription
      }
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
      if manager == nil {
        manager = CLLocationManager()
        manager?.delegate = self
      }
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

private struct CopyResult: View {
  var value: String
  var title: String? = nil
  @State private var copied = false
  var body: some View {
    Button {
      UIPasteboard.general.setItems(
        [["public.utf8-plain-text": value]],
        options: [.localOnly: true, .expirationDate: Date().addingTimeInterval(120)])
      copied = true
    } label: {
      HStack {
        Text(title ?? value).font(.subheadline).multilineTextAlignment(.leading)
        Spacer()
        Image(systemName: copied ? "checkmark" : "doc.on.doc").foregroundStyle(.secondary)
      }.frame(minHeight: 36).contentShape(Rectangle())
    }.buttonStyle(.plain).accessibilityHint(tr("Copy")).task(id: copied) {
      if copied {
        try? await Task.sleep(for: .seconds(1))
        copied = false
      }
    }
  }
}
private struct ServiceCheck: View {
  let available: Bool
  @State private var input = ""
  @State private var result = ""
  @State private var pending: URL?
  @Environment(\.scenePhase) var phase
  var body: some View {
    VStack(alignment: .leading, spacing: 12) {
      Text(tr("Test a service")).font(.headline)
      TextField("https://example.com/health", text: $input).textInputAutocapitalization(.never)
        .autocorrectionDisabled().keyboardType(.URL).disabled(pending != nil)
        .onChange(of: input) { result = "" }
      Text(tr("One GET request. Use a public health endpoint without credentials or query parameters."))
        .font(.footnote).foregroundStyle(.secondary)
      Button(pending == nil ? tr("Send GET") : tr("Checking…")) {
        pending = ProbeResult.serviceURL(input)
        result = ""
      }
      .disabled(!available || pending != nil || ProbeResult.serviceURL(input) == nil)
      .buttonStyle(.borderedProminent)
      if !result.isEmpty { CopyResult(value: result) }
    }.task(id: pending) {
      guard let url = pending else { return }
      let reply = await ProbeResult.service(url)
      if !Task.isCancelled {
        result = reply
        pending = nil
      }
    }.onChange(of: available) {
      if !available {
        pending = nil
        result = ""
      }
    }
    .onChange(of: phase) { if phase != .active { pending = nil } }
    .onDisappear { pending = nil }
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
        Text(tr("Current Wi-Fi")).font(.title3.bold())
        Spacer()
        Text(refreshed, style: .time).font(.caption).foregroundStyle(.secondary)
        Button(action: refresh) {
          Image(systemName: "arrow.clockwise").frame(width: 44, height: 44)
        }
        .accessibilityLabel(tr("Refresh network details"))
      }
      #if targetEnvironment(simulator)
        Label(tr("Simulator · Mac connection"), systemImage: "desktopcomputer").font(
          .subheadline.bold())
        Text(
          tr("These settings come from the simulator. Wi-Fi name, security, band and signal are unavailable here.")
        )
        .font(.footnote).foregroundStyle(.secondary)
      #else
        if wifi {
          if !access.ssid.isEmpty {
            LabeledContent(tr("Network"), value: access.ssid)
            LabeledContent(tr("Security"), value: tr(access.security))
          } else {
            Text(tr("iOS may require precise location access to show the network name and security. The app never requests coordinates."))
            .font(.footnote).foregroundStyle(.secondary)
            if access.permissionNeeded {
              Link(
                tr("Open app settings"), destination: URL(string: UIApplication.openSettingsURLString)!)
            } else {
              Button(tr("Show network name and security")) { access.request() }
            }
          }
          Text(tr("iOS does not report the Wi-Fi band or signal level here.")).font(.footnote)
            .foregroundStyle(.secondary)
        }
      #endif
      LabeledContent(tr("Wi-Fi route"), value: wifi ? tr("Active") : tr("Unavailable"))
      if wifi {
        if !info.name.isEmpty { LabeledContent(tr("Interface"), value: info.name) }
        LabeledContent(tr("IPv4 address"), value: info.ipv4.isEmpty ? tr("Not reported") : info.ipv4)
        if !info.mask.isEmpty { LabeledContent(tr("Subnet mask"), value: info.mask) }
        let gateways = path.gateways.map { String(describing: $0) }
        LabeledContent(
          tr("Gateway"), value: gateways.isEmpty ? tr("Not reported") : gateways.joined(separator: "\n"))
        LabeledContent(
          tr("System DNS"),
          value: dns.isEmpty
            ? (path.supportsDNS ? tr("Configured") : tr("Not reported")) : dns.joined(separator: "\n"))
        if !info.ipv6.isEmpty {
          DisclosureGroup(tr("IPv6 addresses") + " · \(info.ipv6.count)") {
            ForEach(info.ipv6, id: \.self) { Text($0).font(.footnote.monospaced()) }
          }
        } else {
          LabeledContent("IPv6", value: path.supportsIPv6 ? tr("Supported") : tr("Not reported"))
        }
        if info.mtu > 0 { LabeledContent("MTU", value: "\(info.mtu) bytes") }
        LabeledContent(tr("Low Data Mode"), value: path.isConstrained ? tr("On") : tr("Off"))
        LabeledContent(tr("Metered by iOS"), value: path.isExpensive ? tr("Yes") : tr("No"))
        CopyResult(
          value: ([access.ssid, access.security, info.name, info.ipv4, info.mask] + gateways + dns
            + info.ipv6).filter { !$0.isEmpty }.joined(separator: "\n"),
          title: tr("Copy network details"))
        Text(tr("Network details stay out of reports. Tap the copy icon to copy them locally.")).font(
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
  static let types = [("AirPlay", "_airplay._tcp"), ("Google Cast", "_googlecast._tcp")]
  @Published private(set) var results: [String: [String]] = [:]
  @Published private(set) var status: [String: String] = [:]
  @Published private(set) var outcome: NearbyOutcome = .ready
  @Published private(set) var seconds = 0
  var count: Int { results.values.reduce(0) { $0 + $1.count } }
  var running: Bool { outcome == .searching }
  private var browsers: [NWBrowser] = []
  private var timer: Task<Void, Never>?

  func stop(_ reason: NearbyOutcome = .stopped) {
    timer?.cancel()
    timer = nil
    for b in browsers { b.cancel() }
    browsers.removeAll()
    outcome = reason
    if reason == .ready || reason == .changed {
      results = [:]
      status = [:]
      seconds = 0
    } else {
      status = status.mapValues { $0 == "Listening" || $0 == "Starting" ? "Stopped" : $0 }
    }
  }
  private func finish() {
    stop(
      .finished(
        denied: status.values.contains("Blocked"),
        unavailable: status.values.contains(where: { $0 != "Listening" }), count: count))
  }
  func start() {
    stop(.ready)
    outcome = .searching
    seconds = 15
    for (label, type) in Self.types {
      status[label] = "Starting"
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
          case .ready: self.status[label] = "Listening"
          case .waiting(.dns(-65570)), .failed(.dns(-65570)):  // kDNSServiceErr_PolicyDenied
            self.status[label] = "Blocked"
          case .waiting: self.status[label] = "Waiting"
          case .failed: self.status[label] = "Unavailable"
          default: break
          }
          if self.status.count == Self.types.count
            && self.status.values.allSatisfy({ $0 == "Blocked" || $0 == "Unavailable" })
          {
            self.finish()
          }
        }
      }
      browser.browseResultsChangedHandler = { [weak self, weak browser] values, _ in
        Task { @MainActor in
          guard let self, let browser, self.browsers.contains(where: { $0 === browser }) else {
            return
          }
          let names: [String] = values.compactMap { value in
            if case .service(let name, _, _, _) = value.endpoint { return name }
            return nil
          }
          self.results[label] = Set(names).sorted()
        }
      }
      browser.start(queue: .main)
    }
    timer = Task { [weak self] in
      for n in (0..<15).reversed() {
        do { try await Task.sleep(for: .seconds(1)) } catch { return }
        guard !Task.isCancelled else { return }
        self?.seconds = n
      }
      self?.finish()
    }
  }
}

struct NearbyView: View {
  @ObservedObject var doctor: Doctor
  let model: String?
  let compare: () -> Void
  @StateObject private var browser = NearbyBrowser()
  @Environment(\.scenePhase) private var phase
  @Environment(\.dismiss) private var dismiss
  var body: some View {
    NavigationStack {
      ScrollView {
        VStack(alignment: .leading, spacing: 24) {
          VStack(alignment: .leading, spacing: 10) {
            Label(
              doctor.wifi ? tr("Wi-Fi active") : tr("Wi-Fi unavailable"),
              systemImage: doctor.wifi ? "wifi" : "wifi.slash"
            ).foregroundStyle(.tint).font(.subheadline.bold())
            Text(browser.outcome.title).font(.title.bold()).accessibilityAddTraits(.isHeader)
            Text(
              doctor.wifi
                ? tr("Listen for AirPlay and Google Cast for 15 seconds. One screen can advertise both services.")
                : tr("Connect to the same Wi-Fi as your display, then try again.")
            ).foregroundStyle(.secondary)
            #if targetEnvironment(simulator)
              Text(tr("Simulator · Verify Local Network permission on an iPhone.")).font(.footnote)
                .foregroundStyle(.secondary)
            #endif
          }
          VStack(alignment: .leading, spacing: 12) {
            if browser.running {
              ProgressView(value: Double(15 - browser.seconds), total: 15).accessibilityLabel(
                tr("Search progress"))
              Text(tr("Seconds left") + " · \(browser.seconds)").monospacedDigit().font(.footnote)
            }
            Button {
              if browser.running { browser.stop() } else { browser.start() }
            } label: {
              Text(
                browser.running
                  ? tr("Stop search") : browser.outcome == .ready ? tr("Start search") : tr("Search again")
              ).frame(maxWidth: .infinity)
            }.buttonStyle(.borderedProminent).controlSize(.large).disabled(
              !doctor.wifi && !browser.running)
            if browser.outcome == .restricted || browser.outcome == .limited {
              Link(
                tr("Check Local Network in Settings"),
                destination: URL(string: UIApplication.openSettingsURLString)!)
            }
          }
          VStack(alignment: .leading, spacing: 16) {
            Text(tr("Services") + " · \(browser.count)").font(.headline).accessibilityAddTraits(.isHeader)
            ForEach(NearbyBrowser.types.indices, id: \.self) { index in
              let label = NearbyBrowser.types[index].0
              let names = browser.results[label] ?? []
              LabeledContent(label, value: tr(browser.status[label] ?? "Ready"))
              ForEach(names, id: \.self) { name in
                Label(name, systemImage: "display").font(.subheadline).accessibilityLabel(
                  "\(label), \(name)")
              }
            }
          }
          VStack(alignment: .leading, spacing: 10) {
            Text(model ?? tr("Check your display")).font(.headline)
            Text(
              browser.count > 0
                ? tr("A service name alone cannot identify your model. Send a new photo or calendar event and check that it arrives.")
                : tr("Many frames never advertise either service. Guest Wi-Fi can also hide devices. Send a new photo or event before assuming your screen is offline.")
            ).foregroundStyle(.secondary)
            Button(tr("Compare with a hotspot"), action: compare)
            Text(tr("Names stay here until you close this screen. They are excluded from reports."))
              .font(.footnote).foregroundStyle(.secondary)
          }
        }.frame(maxWidth: 560, alignment: .leading).padding(24)
      }.navigationTitle(tr("Nearby Devices")).navigationBarTitleDisplayMode(.inline)
        .toolbar { ToolbarItem(placement: .confirmationAction) { Button(tr("Done")) { dismiss() } } }
    }
    .onDisappear { browser.stop(.ready) }
    .onChange(of: doctor.path) { if browser.outcome != .ready { browser.stop(.changed) } }
    .onChange(of: phase) { if phase == .background { browser.stop(.ready) } }
  }
}

private struct ReportPreview: View {
  let text: String
  var body: some View {
    DisclosureGroup(tr("Preview shared text")) {
      VStack(alignment: .leading, spacing: 14) {
        CopyResult(value: text)
        ShareLink(item: text) {
          Label(tr("Share report"), systemImage: "square.and.arrow.up").frame(maxWidth: .infinity)
        }.buttonStyle(.borderedProminent).controlSize(.large)
      }.padding(.top, 12)
    }
  }
}

// iOS 17 presents the editor out of process. The app does not ask for event
// store access or look up the saved event.
private struct TrialEditor: UIViewControllerRepresentable {
  let marker: String
  let finished: (Bool) -> Void

  final class Delegate: NSObject, EKEventEditViewDelegate {
    let finished: (Bool) -> Void
    init(_ finished: @escaping (Bool) -> Void) { self.finished = finished }
    func eventEditViewController(_ controller: EKEventEditViewController,
                                 didCompleteWith action: EKEventEditViewAction) {
      finished(action == .saved)
    }
  }
  func makeCoordinator() -> Delegate { Delegate(finished) }
  func makeUIViewController(context: Context) -> EKEventEditViewController {
    let controller = EKEventEditViewController()
    let store = EKEventStore()
    let event = EKEvent(eventStore: store)
    event.title = marker
    event.startDate = Date.now.addingTimeInterval(3600)
    event.endDate = event.startDate.addingTimeInterval(900)
    event.availability = .free
    controller.eventStore = store
    controller.event = event
    controller.editViewDelegate = context.coordinator
    return controller
  }
  func updateUIViewController(_ controller: EKEventEditViewController, context: Context) {}
}

private struct CalendarTrialView: View {
  @Binding var trial: CalendarTrial
  @State private var editing = false
  @State private var confirmClear = false
  var body: some View {
    VStack(alignment: .leading, spacing: 16) {
      VStack(alignment: .leading, spacing: 12) {
        Picker(tr("Connection type"), selection: $trial.mode) {
          ForEach(TrialMode.allCases, id: \.self) { mode in Text(mode.label).tag(mode) }
        }.disabled(trial.active)
        if trial.mode == .readOnly {
          Text(tr("Follow one existing event. Do not edit it.")).font(.subheadline)
        } else {
          CopyResult(value: trial.marker)
          Text(tr("Choose your own synced calendar, keep the code and remove alerts. Do not invite anyone."))
            .font(.subheadline)
        }
        if !trial.active {
          if trial.mode != .readOnly {
            Button(tr("Create test event")) { editing = true }
              .buttonStyle(.borderedProminent)
          }
          Button(trial.mode == .readOnly ? tr("Start observation") : tr("I created it manually")) {
            trial.begin()
          }
        }
      }.panel()
      if trial.active {
        Text(tr("Manual observations · seconds since start")).font(.footnote).foregroundStyle(.secondary)
        VStack(alignment: .leading, spacing: 16) {
          ForEach(trial.steps, id: \.self) { step in
            if trial.available(step) {
              VStack(alignment: .leading, spacing: 4) {
                Text(step.label).font(.headline)
                switch step {
                case .move:
                  Text(tr("Move the test event 15 minutes later at the source. Change only this occurrence."))
                case .writeBack:
                  Text(tr("Edit the test event on the display and check the original calendar."))
                case .remove:
                  Text(tr("Remove only the test event at the source. Check both calendars."))
                case .companion: Text(tr("Skip if unavailable."))
                case .source, .screen: EmptyView()
                }
                HStack {
                  Picker(step.label, selection: Binding(
                    get: { trial.answers[step] ?? .untested },
                    set: { trial.record($0, at: step) })) {
                    ForEach(CalendarObservation.allCases, id: \.self) { value in
                      Text(value.label).tag(value)
                    }
                  }.labelsHidden()
                  if let seconds = trial.elapsed[step] {
                    Text("\(seconds) s").monospacedDigit().foregroundStyle(.secondary)
                  }
                }
              }.font(.subheadline)
            }
          }
        }.panel()
        Text(trial.advice).font(.subheadline.weight(.medium))
        if trial.needsCleanup {
          Label(tr("Remove the test event before changing devices or leaving the app."), systemImage: "calendar.badge.minus")
            .font(.footnote)
        }
        if let summary = trial.summary { ReportPreview(text: summary).panel() }
        Button(tr("Clear observations"), role: .destructive) { confirmClear = true }
          .confirmationDialog(tr("This clears local results only. It cannot delete events."), isPresented: $confirmClear,
                              titleVisibility: .visible) {
            Button(tr("Clear observations"), role: .destructive) { trial = CalendarTrial() }
          }
      }
    }.sheet(isPresented: $editing) {
      TrialEditor(marker: trial.marker) { saved in
        editing = false
        if saved { trial.begin() }
      }
    }
  }
}

private struct CalendarFileView: View {
  @State private var picker = false
  @State private var loading = false
  @State private var failed = false
  @Binding var summary: CalendarFileSummary?
  @State private var loader: Task<Void, Never>?
  var body: some View {
    VStack(alignment: .leading, spacing: 14) {
      Text(tr("Local preview only. No calendar import or subscription. UTF-8, up to 1 MB."))
        .font(.subheadline)
      Button(tr("Choose an ICS file")) { picker = true }.buttonStyle(.borderedProminent)
        .disabled(loading)
      if loading { ProgressView() }
      if failed { Text(tr("Cannot read this calendar. Check the format and size.")) }
      if let summary {
        VStack(spacing: 12) {
          ForEach(summary.counts, id: \.0) { label, count in
            LabeledContent(label, value: String(count))
          }
        }.monospacedDigit().panel()
        Text(tr("Floating times and exceptions can be valid. Check the original calendar before editing."))
          .font(.footnote)
        ReportPreview(text: summary.summary)
        Button(tr("Clear ICS results")) { self.summary = nil }
      }
    }.fileImporter(isPresented: $picker, allowedContentTypes: [UTType(filenameExtension: "ics") ?? .data]) {
      selection in
      failed = false
      summary = nil
      guard let url = try? selection.get(), url.isFileURL else { failed = true; return }
      loading = true
      loader = Task {
        let result = await Task.detached(priority: .userInitiated) { () -> CalendarFileSummary? in
          let scoped = url.startAccessingSecurityScopedResource()
          defer { if scoped { url.stopAccessingSecurityScopedResource() } }
          guard let file = try? FileHandle(forReadingFrom: url) else { return nil }
          defer { try? file.close() }
          guard let data = try? file.read(upToCount: CalendarFileSummary.maxBytes + 1) else { return nil }
          return CalendarFileSummary.parse(data)
        }.value
        guard !Task.isCancelled else { return }
        loading = false
        failed = result == nil
        summary = result
      }
    }.onDisappear { loader?.cancel() }
  }
}

private struct DisplayImportView: View {
  @Binding var result: DisplayReceipt?
  @Binding var history: ReceiptHistory
  @State private var selection: PhotosPickerItem?
  @State private var preview: DisplayReceipt?
  @State private var invalid = false
  @State private var input = ""

  private func review(_ value: DisplayReceipt?) {
    input = ""
    preview = value
    invalid = value == nil
  }
  var body: some View {
    VStack(alignment: .leading, spacing: 14) {
      Text(tr("Run the check on the display. Paste its SFL1 code or choose a photo of one QR code within 10 minutes."))
      Text(tr("The QR code is read locally. A code cannot prove which display sent it."))
        .font(.footnote).foregroundStyle(.secondary)
      if let preview {
        VStack(alignment: .leading, spacing: 12) {
          Text(tr("Review display result")).font(.headline)
          Text(preview.summary).monospacedDigit()
          if preview.transport != "U" {
            LabeledContent(tr("Connection type"), value: preview.link)
          }
          if preview.band > 0 {
            LabeledContent(tr("Display band"), value: preview.band == 24 ? "2.4 GHz" : "\(preview.band) GHz")
          }
          if preview.strength > 0 { LabeledContent(tr("Signal"), value: "−\(preview.strength) dBm") }
          Text(preview.verified > 0
               ? tr("Check a new event or photo on the display separately.")
               : tr("Try another site on the display before changing Wi-Fi."))
            .foregroundStyle(.secondary)
          if preview.clock == 2 { Text(tr("Check automatic time on the display.")) }
          Text(tr("Confirm only your own result. The report omits the image, code, time and radio details."))
            .font(.footnote).foregroundStyle(.secondary)
          Button {
            guard history.accept(preview) else { review(nil); return }
            result = preview
            self.preview = nil
          } label: {
            Text(result == nil ? tr("Add to report") : tr("Replace display result"))
              .frame(maxWidth: .infinity)
          }.buttonStyle(.borderedProminent).controlSize(.large)
          Button(tr("Cancel")) { self.preview = nil }
        }
      } else {
        if selection == nil {
          TextField(tr("Paste SFL1 code"), text: $input)
            .autocorrectionDisabled().textInputAutocapitalization(.never)
            .textFieldStyle(.roundedBorder)
            .onChange(of: input) {
              if input.utf16.prefix(91).count > 90 { review(nil) }
            }
            .onSubmit { review(DisplayReceipt.parse(input)) }
          Button(tr("Review display result")) { review(DisplayReceipt.parse(input)) }
            .buttonStyle(.borderedProminent).disabled(input.isEmpty)
          PhotosPicker(selection: $selection, matching: .images) {
            Label(tr("Choose QR photo"), systemImage: "photo")
          }.frame(minHeight: 44)
        } else {
          ProgressView()
        }
        if invalid {
          Text(tr("Missing, expired or already used code. Run a new check on the display."))
            .foregroundStyle(.tint)
        }
        if let result {
          Text(tr("Included in report")).font(.headline)
          Text(result.summary).font(.subheadline)
          Button(tr("Remove display result"), role: .destructive) { self.result = nil }
        }
      }
    }
    .task(id: selection) {
      guard let selection else { return }
      let value: DisplayReceipt?
      if let data = try? await selection.loadTransferable(type: Data.self), !Task.isCancelled {
        value = await Task.detached(priority: .userInitiated) { DisplayReceipt.fromImage(data) }.value
      } else { value = nil }
      guard !Task.isCancelled else { return }
      self.selection = nil
      review(value)
    }
  }
}
