import Foundation

@main struct ProbeTests {
  static func main() {
    let body = Data("smartframelab-wifi-ok\n".utf8)
    precondition(ProbeResult.accepts(200, body))
    for status in [204, 301, 302, 403, 500] { precondition(!ProbeResult.accepts(status, body)) }
    precondition(!ProbeResult.accepts(200, Data("Sign in".utf8)))
    precondition(!ProbeResult.accepts(200, body + Data(repeating: 32, count: 64)))
    precondition(ProbeResult.median([nil, nil]) == nil)
    precondition(ProbeResult.median([80, nil, 10, 23, nil, 30]) == 26)
    precondition(ProbeResult.median([80, nil, 10, 23]) == 23)
    print("Swift probe tests passed")
  }
}
