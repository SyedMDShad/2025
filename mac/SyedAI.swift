// Mac app for Syed's Personal AI: starts the bundled Python server and shows its web UI.
// Developed by Syed MD Shad
import AppKit
import WebKit

final class AppDelegate: NSObject, NSApplicationDelegate, WKNavigationDelegate, WKUIDelegate, WKDownloadDelegate {
    var window: NSWindow!
    var web: WKWebView!
    var server: Process?
    var token = ""
    var port = 8766
    let support = FileManager.default.urls(for: .applicationSupportDirectory, in: .userDomainMask)[0].appendingPathComponent("SyedAI")
    var config: URL { support.appendingPathComponent("config.json") }

    func applicationDidFinishLaunching(_ note: Notification) {
        buildMenu()
        window = NSWindow(contentRect: NSRect(x: 0, y: 0, width: 760, height: 860),
                          styleMask: [.titled, .closable, .miniaturizable, .resizable], backing: .buffered, defer: false)
        window.title = "Syed's Personal AI"
        window.isReleasedWhenClosed = false
        window.center()
        startOllama()
        prepareConfig()
        startServer()
        waitForServer(tries: 40)
        window.makeKeyAndOrderFront(nil)
        NSApp.activate(ignoringOtherApps: true)
    }

    func startOllama() {
        if let url = NSWorkspace.shared.urlForApplication(withBundleIdentifier: "com.electron.ollama") {
            let options = NSWorkspace.OpenConfiguration()
            options.activates = false
            options.hides = true
            NSWorkspace.shared.openApplication(at: url, configuration: options)
        }
    }

    func prepareConfig() {
        let files = FileManager.default
        try? files.createDirectory(at: support, withIntermediateDirectories: true)
        // Keep the token of an earlier Terminal setup so the phone does not need a new one.
        let old = files.homeDirectoryForCurrentUser.appendingPathComponent("Sites/ShadApps/pc/ai/config.json")
        if !files.fileExists(atPath: config.path) && files.fileExists(atPath: old.path) {
            try? files.copyItem(at: old, to: config)
        }
    }

    func readConfig() {
        guard let data = try? Data(contentsOf: config),
              let json = try? JSONSerialization.jsonObject(with: data) as? [String: Any] else { return }
        token = json["token"] as? String ?? ""
        port = json["port"] as? Int ?? 8766
    }

    func startServer() {
        guard let resources = Bundle.main.resourceURL else { return }
        let candidates = ["/opt/homebrew/bin/python3", "/usr/local/bin/python3",
                          "/Library/Frameworks/Python.framework/Versions/Current/bin/python3", "/usr/bin/python3"]
        guard let python = candidates.first(where: { FileManager.default.isExecutableFile(atPath: $0) }) else { return }
        let process = Process()
        process.executableURL = URL(fileURLWithPath: python)
        process.arguments = [resources.appendingPathComponent("pc/ai/server.py").path]
        var env = ProcessInfo.processInfo.environment
        env["SHAD_AI_CONFIG"] = config.path
        env["PYTHONDONTWRITEBYTECODE"] = "1"  // writing inside the bundle would break its signature
        process.environment = env
        process.standardOutput = FileHandle.nullDevice
        process.standardError = FileHandle.nullDevice
        try? process.run()
        server = process
    }

    func waitForServer(tries: Int) {
        readConfig()
        var request = URLRequest(url: URL(string: "http://127.0.0.1:\(port)/api/providers")!)
        request.setValue(token, forHTTPHeaderField: "X-Token")
        request.timeoutInterval = 2
        URLSession.shared.dataTask(with: request) { _, response, _ in
            DispatchQueue.main.async {
                let status = (response as? HTTPURLResponse)?.statusCode ?? 0
                if status == 200 { self.showWeb() }
                else if status == 401 { self.fail("পোর্ট \(self.port)-এ অন্য একটি AI সার্ভার চলছে। সেটি বন্ধ করে অ্যাপটি আবার খুলুন।") }
                else if tries > 0 { DispatchQueue.main.asyncAfter(deadline: .now() + 0.5) { self.waitForServer(tries: tries - 1) } }
                else { self.fail("AI সার্ভার চালু হয়নি। Mac-এ Python 3 আছে কি না দেখুন।") }
            }
        }.resume()
    }

    func fail(_ message: String) {
        let label = NSTextField(wrappingLabelWithString: message)
        label.alignment = .center
        label.frame = NSRect(x: 40, y: 380, width: 680, height: 80)
        let view = NSView()
        view.addSubview(label)
        window.contentView = view
    }

    func showWeb() {
        let setup = WKWebViewConfiguration()
        let origin = "http://127.0.0.1:\(port)"
        // Connect the bundled page to this server without any typing.
        let values = try! JSONSerialization.data(withJSONObject: [origin, token])
        let script = """
        (()=>{const [url,token]=\(String(data: values, encoding: .utf8)!);if(location.origin!==url)return;
        let d={};try{d=JSON.parse(localStorage.getItem('shad.ai'))||{}}catch(e){}
        d.url=url;d.token=token;localStorage.setItem('shad.ai',JSON.stringify(d))})()
        """
        setup.userContentController.addUserScript(WKUserScript(source: script, injectionTime: .atDocumentStart, forMainFrameOnly: true))
        web = WKWebView(frame: window.contentView!.bounds, configuration: setup)
        web.navigationDelegate = self
        web.uiDelegate = self
        window.contentView = web
        web.load(URLRequest(url: URL(string: "\(origin)/ai/index.html")!))
    }

    // Only the local page stays inside the app; web links open in the default browser.
    func webView(_ webView: WKWebView, decidePolicyFor action: WKNavigationAction,
                 decisionHandler: @escaping (WKNavigationActionPolicy) -> Void) {
        if action.shouldPerformDownload { return decisionHandler(.download) }
        if let url = action.request.url, url.scheme == "https" || (url.scheme == "http" && url.host != "127.0.0.1") {
            NSWorkspace.shared.open(url)
            return decisionHandler(.cancel)
        }
        decisionHandler(.allow)
    }

    func webView(_ webView: WKWebView, createWebViewWith configuration: WKWebViewConfiguration,
                 for action: WKNavigationAction, windowFeatures: WKWindowFeatures) -> WKWebView? {
        if let url = action.request.url, url.scheme == "https" { NSWorkspace.shared.open(url) }
        return nil
    }

    func webView(_ webView: WKWebView, navigationAction: WKNavigationAction, didBecome download: WKDownload) {
        download.delegate = self
    }

    func download(_ download: WKDownload, decideDestinationUsing response: URLResponse, suggestedFilename: String,
                  completionHandler: @escaping (URL?) -> Void) {
        let panel = NSSavePanel()
        panel.nameFieldStringValue = suggestedFilename
        completionHandler(panel.runModal() == .OK ? panel.url : nil)
    }

    func webView(_ webView: WKWebView, runJavaScriptAlertPanelWithMessage message: String,
                 initiatedByFrame frame: WKFrameInfo, completionHandler: @escaping () -> Void) {
        let alert = NSAlert()
        alert.messageText = message
        alert.runModal()
        completionHandler()
    }

    func webView(_ webView: WKWebView, runJavaScriptConfirmPanelWithMessage message: String,
                 initiatedByFrame frame: WKFrameInfo, completionHandler: @escaping (Bool) -> Void) {
        let alert = NSAlert()
        alert.messageText = message
        alert.addButton(withTitle: "OK")
        alert.addButton(withTitle: "Cancel")
        completionHandler(alert.runModal() == .alertFirstButtonReturn)
    }

    func webView(_ webView: WKWebView, runOpenPanelWith parameters: WKOpenPanelParameters,
                 initiatedByFrame frame: WKFrameInfo, completionHandler: @escaping ([URL]?) -> Void) {
        let panel = NSOpenPanel()
        panel.allowsMultipleSelection = parameters.allowsMultipleSelection
        completionHandler(panel.runModal() == .OK ? panel.urls : nil)
    }

    func buildMenu() {
        let main = NSMenu()
        func add(_ title: String, _ items: [(String, Selector, String)]) {
            let menu = NSMenu(title: title)
            for (name, action, key) in items { menu.addItem(withTitle: name, action: action, keyEquivalent: key) }
            let item = NSMenuItem()
            item.submenu = menu
            main.addItem(item)
        }
        add("Syed AI", [("Hide Syed AI", #selector(NSApplication.hide(_:)), "h"), ("Quit Syed AI", #selector(NSApplication.terminate(_:)), "q")])
        add("Edit", [("Undo", Selector(("undo:")), "z"), ("Cut", #selector(NSText.cut(_:)), "x"), ("Copy", #selector(NSText.copy(_:)), "c"),
                     ("Paste", #selector(NSText.paste(_:)), "v"), ("Select All", #selector(NSText.selectAll(_:)), "a")])
        add("Window", [("Close", #selector(NSWindow.performClose(_:)), "w"), ("Minimize", #selector(NSWindow.performMiniaturize(_:)), "m"),
                       ("Show Syed AI", #selector(showWindow), "0")])
        NSApp.mainMenu = main
    }

    @objc func showWindow() { window.makeKeyAndOrderFront(nil) }

    // Closing the window keeps the server running for the phone; Quit stops it.
    func applicationShouldHandleReopen(_ sender: NSApplication, hasVisibleWindows flag: Bool) -> Bool {
        showWindow()
        return true
    }

    func applicationWillTerminate(_ note: Notification) { server?.terminate() }
}

let app = NSApplication.shared
let delegate = AppDelegate()
app.delegate = delegate
app.setActivationPolicy(.regular)
app.run()
