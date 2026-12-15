import SwiftUI
import UIKit
import WebKit

struct RichAssistantMessageView: View {
    let messageId: String
    let rawContent: String
    let isStreaming: Bool
    @Binding var expandedCodeIds: Set<String>
    let onPreviewCode: (CodePreviewRequest) -> Void

    var body: some View {
        let parsed = RichMessageParser.parseAssistantContent(raw: rawContent, isStreaming: isStreaming)
        let segments = RichMessageParser.parseSegments(body: parsed.bodyText, messageId: messageId)

        let companionHtml = segments.compactMap { seg -> String? in
            if case .codeBlock(_, let lang, let code, _) = seg, ["html", "htm", "svg"].contains(lang) {
                return code
            }
            return nil
        }.joined(separator: "\n\n")

        let companionCss = segments.compactMap { seg -> String? in
            if case .codeBlock(_, let lang, let code, _) = seg, ["css", "scss"].contains(lang) {
                return code
            }
            return nil
        }.joined(separator: "\n\n")

        let companionJs = segments.compactMap { seg -> String? in
            if case .codeBlock(_, let lang, let code, _) = seg, ["javascript", "js"].contains(lang) {
                return code
            }
            return nil
        }.joined(separator: "\n\n")

        VStack(alignment: .leading, spacing: 10) {
            if !parsed.thinkingText.isEmpty || parsed.isThinkingInProgress {
                ThinkingDisclosureCard(
                    thinkingText: parsed.thinkingText,
                    isThinking: parsed.isThinkingInProgress
                )
            }

            if segments.isEmpty && isStreaming {
                HStack(spacing: 8) {
                    ProgressView().controlSize(.small)
                    Text(parsed.isThinkingInProgress ? "Pensando…" : "Escribiendo respuesta…")
                        .font(.footnote)
                        .foregroundStyle(.secondary)
                }
            } else {
                ForEach(segments) { segment in
                    switch segment {
                    case .markdownText(_, let text):
                        MarkdownTextView(text: text)

                    case .codeBlock(let blockId, let language, let code, _):
                        CodeBlockCard(
                            blockId: blockId,
                            language: language,
                            code: code,
                            isExpanded: Binding(
                                get: { expandedCodeIds.contains(blockId) },
                                set: { isExp in
                                    if isExp {
                                        expandedCodeIds.insert(blockId)
                                    } else {
                                        expandedCodeIds.remove(blockId)
                                    }
                                }
                            ),
                            onPreview: {
                                let lower = language.lowercased()
                                onPreviewCode(
                                    CodePreviewRequest(
                                        language: language,
                                        code: code,
                                        companionHtml: ["css", "scss", "javascript", "js"].contains(lower) ? companionHtml : "",
                                        companionCss: ["html", "htm", "svg", "javascript", "js"].contains(lower) ? companionCss : "",
                                        companionJs: ["html", "htm", "css", "scss", "svg"].contains(lower) ? companionJs : ""
                                    )
                                )
                            }
                        )
                    }
                }
            }
        }
    }
}

struct MarkdownTextView: View {
    let text: String

    var body: some View {
        Group {
            if let attributed = try? AttributedString(
                markdown: text,
                options: AttributedString.MarkdownParsingOptions(
                    interpretedSyntax: .inlineOnlyPreservingWhitespace
                )
            ) {
                Text(attributed)
            } else {
                Text(text)
            }
        }
        .font(.body)
        .foregroundStyle(Color(red: 0.05, green: 0.05, blue: 0.05))
        .textSelection(.enabled)
    }
}

struct ThinkingDisclosureCard: View {
    let thinkingText: String
    let isThinking: Bool
    @State private var expanded: Bool = false

    var body: some View {
        VStack(alignment: .leading, spacing: 8) {
            Button {
                withAnimation(.easeInOut(duration: 0.2)) {
                    expanded.toggle()
                }
            } label: {
                HStack(spacing: 8) {
                    Image(systemName: "brain.head.profile")
                        .font(.caption.weight(.semibold))
                        .foregroundStyle(Color(red: 0.06, green: 0.64, blue: 0.50))
                    Text(isThinking ? "Pensando…" : "Cómo piensa Lumen AI")
                        .font(.caption.weight(.semibold))
                        .foregroundStyle(.primary)
                    Spacer()
                    Image(systemName: expanded ? "chevron.up" : "chevron.down")
                        .font(.caption2.weight(.semibold))
                        .foregroundStyle(.secondary)
                }
            }
            .buttonStyle(.plain)

            if expanded && !thinkingText.isEmpty {
                Divider()
                Text(thinkingText)
                    .font(.caption)
                    .foregroundStyle(.secondary)
                    .textSelection(.enabled)
            }
        }
        .padding(12)
        .background(Color(red: 0.96, green: 0.97, blue: 0.98))
        .clipShape(RoundedRectangle(cornerRadius: 14, style: .continuous))
        .overlay(
            RoundedRectangle(cornerRadius: 14, style: .continuous)
                .stroke(Color(white: 0.88), lineWidth: 1)
        )
        .onChange(of: isThinking) { _, active in
            if active { expanded = true }
        }
    }
}

struct CodeBlockCard: View {
    let blockId: String
    let language: String
    let code: String
    @Binding var isExpanded: Bool
    let onPreview: () -> Void

    @State private var copied = false

    private let collapsedLineLimit = 14

    private var accentColor: Color {
        switch language.lowercased() {
        case "html", "htm", "svg": return .orange
        case "css", "scss": return .cyan
        case "java": return .yellow
        case "javascript", "js": return Color(red: 0.98, green: 0.80, blue: 0.08)
        default: return Color(white: 0.65)
        }
    }

    var body: some View {
        let allLines = code.components(separatedBy: .newlines)
        let totalLines = allLines.count
        let isCollapsible = totalLines > collapsedLineLimit + 2
        let visibleLines = (isCollapsible && !isExpanded) ? Array(allLines.prefix(collapsedLineLimit)) : allLines

        VStack(spacing: 0) {
            HStack(spacing: 8) {
                Circle()
                    .fill(accentColor)
                    .frame(width: 9, height: 9)
                Text(language.uppercased())
                    .font(.caption.weight(.semibold))
                    .foregroundStyle(Color(white: 0.92))
                Text(totalLines == 1 ? "1 línea" : "\(totalLines) líneas")
                    .font(.caption2)
                    .foregroundStyle(Color(white: 0.62))
                    .padding(.horizontal, 7)
                    .padding(.vertical, 3)
                    .background(Color(red: 0.13, green: 0.15, blue: 0.18))
                    .clipShape(RoundedRectangle(cornerRadius: 6))

                Spacer()

                if RichMessageParser.isPreviewable(language: language) {
                    Button(action: onPreview) {
                        HStack(spacing: 4) {
                            Image(systemName: "play.fill")
                                .font(.caption2)
                            Text("Ver")
                                .font(.caption.weight(.semibold))
                        }
                        .foregroundStyle(Color(red: 0.43, green: 0.91, blue: 0.72))
                        .padding(.horizontal, 10)
                        .padding(.vertical, 5)
                        .background(Color(red: 0.06, green: 0.64, blue: 0.50).opacity(0.22))
                        .clipShape(Capsule())
                    }
                    .buttonStyle(.plain)
                }

                Button {
                    UIPasteboard.general.string = code
                    copied = true
                    DispatchQueue.main.asyncAfter(deadline: .now() + 1.8) {
                        copied = false
                    }
                } label: {
                    HStack(spacing: 4) {
                        Image(systemName: copied ? "checkmark" : "doc.on.doc")
                            .font(.caption2)
                        Text(copied ? "Copiado" : "Copiar")
                            .font(.caption.weight(.medium))
                    }
                    .foregroundStyle(copied ? Color(red: 0.43, green: 0.91, blue: 0.72) : Color(white: 0.92))
                    .padding(.horizontal, 10)
                    .padding(.vertical, 5)
                    .background(Color(red: 0.16, green: 0.18, blue: 0.22))
                    .clipShape(Capsule())
                }
                .buttonStyle(.plain)
            }
            .padding(.horizontal, 12)
            .padding(.vertical, 9)
            .background(Color(red: 0.09, green: 0.11, blue: 0.14))

            Divider().overlay(Color(white: 0.18))

            ScrollView(.horizontal, showsIndicators: true) {
                HStack(alignment: .top, spacing: 12) {
                    VStack(alignment: .trailing, spacing: 3) {
                        ForEach(visibleLines.indices, id: \.self) { idx in
                            Text(String(format: "%2d", idx + 1))
                                .font(.system(size: 12, design: .monospaced))
                                .foregroundStyle(Color(white: 0.45))
                        }
                    }
                    VStack(alignment: .leading, spacing: 3) {
                        ForEach(visibleLines.indices, id: \.self) { idx in
                            Text(visibleLines[idx].isEmpty ? " " : visibleLines[idx])
                                .font(.system(size: 13, design: .monospaced))
                                .foregroundStyle(Color(white: 0.93))
                                .textSelection(.enabled)
                        }
                    }
                }
                .padding(12)
            }
            .background(Color(red: 0.05, green: 0.07, blue: 0.09))

            if isCollapsible {
                Divider().overlay(Color(white: 0.18))
                HStack {
                    Button {
                        withAnimation(.easeInOut(duration: 0.18)) {
                            isExpanded.toggle()
                        }
                    } label: {
                        HStack(spacing: 4) {
                            Image(systemName: isExpanded ? "chevron.up" : "chevron.down")
                                .font(.caption2)
                            Text(isExpanded ? "Contraer" : "Ver todo (\(totalLines) líneas)")
                                .font(.caption.weight(.medium))
                        }
                        .foregroundStyle(Color(red: 0.47, green: 0.75, blue: 1.0))
                    }
                    .buttonStyle(.plain)

                    Spacer()

                    Button {
                        UIPasteboard.general.string = code
                        copied = true
                        DispatchQueue.main.asyncAfter(deadline: .now() + 1.8) {
                            copied = false
                        }
                    } label: {
                        Text(copied ? "✓ Copiado" : "Copiar bloque")
                            .font(.caption2)
                            .foregroundStyle(copied ? Color(red: 0.43, green: 0.91, blue: 0.72) : Color(white: 0.62))
                    }
                    .buttonStyle(.plain)
                }
                .padding(.horizontal, 12)
                .padding(.vertical, 8)
                .background(Color(red: 0.09, green: 0.11, blue: 0.14))
            }
        }
        .clipShape(RoundedRectangle(cornerRadius: 16, style: .continuous))
        .overlay(
            RoundedRectangle(cornerRadius: 16, style: .continuous)
                .stroke(Color(white: 0.22), lineWidth: 1)
        )
    }
}

struct CodePreviewSheet: View {
    let request: CodePreviewRequest
    @Environment(\.dismiss) private var dismiss

    @State private var activeTab = 0 // 0 = Preview/Console, 1 = Code, 2 = Web Console
    @State private var darkCanvas = false
    @State private var combineWithHtml = false
    @State private var consoleLogs: [String] = []
    @State private var reloadToken = UUID()
    @State private var copied = false

    private var isCss: Bool {
        ["css", "scss"].contains(request.language.lowercased())
    }

    private var isWeb: Bool {
        ["html", "htm", "css", "scss", "svg", "javascript", "js"].contains(request.language.lowercased())
    }

    var body: some View {
        NavigationStack {
            VStack(spacing: 0) {
                ScrollView(.horizontal, showsIndicators: false) {
                    HStack(spacing: 8) {
                        tabButton(isWeb ? "Vista previa" : "Consola", index: 0)
                        tabButton("Código", index: 1)
                        if isWeb {
                            tabButton(consoleLogs.isEmpty ? "Consola" : "Consola (\(consoleLogs.count))", index: 2)
                            Button {
                                darkCanvas.toggle()
                                consoleLogs.removeAll()
                                reloadToken = UUID()
                            } label: {
                                Text(darkCanvas ? "Fondo oscuro" : "Fondo blanco")
                                    .font(.caption.weight(.medium))
                                    .padding(.horizontal, 12)
                                    .padding(.vertical, 7)
                                    .background(darkCanvas ? Color.black : Color(white: 0.94))
                                    .foregroundStyle(darkCanvas ? .white : .primary)
                                    .clipShape(Capsule())
                            }
                            if isCss && !request.companionHtml.isEmpty {
                                Button {
                                    combineWithHtml.toggle()
                                    consoleLogs.removeAll()
                                    reloadToken = UUID()
                                } label: {
                                    Text(combineWithHtml ? "Con HTML" : "Solo CSS")
                                        .font(.caption.weight(.medium))
                                        .padding(.horizontal, 12)
                                        .padding(.vertical, 7)
                                        .background(combineWithHtml ? Color(red: 0.06, green: 0.64, blue: 0.50).opacity(0.16) : Color(white: 0.94))
                                        .foregroundStyle(combineWithHtml ? Color(red: 0.04, green: 0.48, blue: 0.37) : .primary)
                                        .clipShape(Capsule())
                                }
                            }
                        }
                    }
                    .padding(.horizontal, 16)
                    .padding(.vertical, 10)
                }

                Divider()

                if activeTab == 0 {
                    if isWeb {
                        let html = RichMessageParser.buildHtmlDocument(
                            code: request.code,
                            language: request.language,
                            companionHtml: request.companionHtml,
                            companionCss: request.companionCss,
                            companionJs: request.companionJs,
                            darkCanvas: darkCanvas,
                            useCompanionHtml: isCss ? combineWithHtml : !request.companionHtml.isEmpty
                        )
                        LumenWebPreviewView(html: html, reloadToken: reloadToken) { line in
                            consoleLogs.append(line)
                        }
                    } else {
                        let inspection = RichMessageParser.inspectJavaCode(request.code)
                        ScrollView {
                            VStack(alignment: .leading, spacing: 12) {
                                if !inspection.classNames.isEmpty || !inspection.methodSignatures.isEmpty {
                                    VStack(alignment: .leading, spacing: 6) {
                                        Text("Estructura Java").font(.subheadline.weight(.semibold))
                                        if !inspection.classNames.isEmpty {
                                            Text("Clases: \(inspection.classNames.joined(separator: ", "))").font(.caption)
                                        }
                                        if !inspection.methodSignatures.isEmpty {
                                            Text("Métodos: \(inspection.methodSignatures.joined(separator: " · "))")
                                                .font(.caption)
                                                .foregroundStyle(.secondary)
                                        }
                                    }
                                    .frame(maxWidth: .infinity, alignment: .leading)
                                    .padding(14)
                                    .background(Color(white: 0.96))
                                    .clipShape(RoundedRectangle(cornerRadius: 14))
                                }

                                VStack(alignment: .leading, spacing: 6) {
                                    Text("Consola de salida")
                                        .font(.caption.weight(.semibold))
                                        .foregroundStyle(Color(red: 0.06, green: 0.64, blue: 0.50))
                                    if inspection.consoleLines.isEmpty {
                                        Text(inspection.note ?? "Sin salida de consola")
                                            .font(.caption)
                                            .foregroundStyle(Color(white: 0.68))
                                    } else {
                                        ForEach(inspection.consoleLines.indices, id: \.self) { i in
                                            Text("> \(inspection.consoleLines[i])")
                                                .font(.system(size: 13, design: .monospaced))
                                                .foregroundStyle(.white)
                                                .textSelection(.enabled)
                                        }
                                    }
                                }
                                .frame(maxWidth: .infinity, alignment: .leading)
                                .padding(14)
                                .background(Color(red: 0.05, green: 0.07, blue: 0.09))
                                .clipShape(RoundedRectangle(cornerRadius: 14))
                            }
                            .padding(16)
                        }
                    }
                } else if activeTab == 1 {
                    ScrollView([.vertical, .horizontal]) {
                        Text(request.code)
                            .font(.system(size: 13, design: .monospaced))
                            .foregroundStyle(.white)
                            .textSelection(.enabled)
                            .padding(16)
                    }
                    .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .topLeading)
                    .background(Color(red: 0.05, green: 0.07, blue: 0.09))
                } else {
                    ScrollView {
                        VStack(alignment: .leading, spacing: 6) {
                            if consoleLogs.isEmpty {
                                Text("Sin mensajes en consola todavía.")
                                    .font(.caption)
                                    .foregroundStyle(.secondary)
                            } else {
                                ForEach(consoleLogs.indices, id: \.self) { idx in
                                    Text("> \(consoleLogs[idx])")
                                        .font(.system(size: 13, design: .monospaced))
                                        .textSelection(.enabled)
                                }
                            }
                        }
                        .frame(maxWidth: .infinity, alignment: .leading)
                        .padding(16)
                    }
                }
            }
            .navigationTitle("Vista \(request.language.uppercased())")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .topBarLeading) {
                    Button("Cerrar") { dismiss() }
                }
                ToolbarItem(placement: .topBarTrailing) {
                    Button {
                        UIPasteboard.general.string = request.code
                        copied = true
                        DispatchQueue.main.asyncAfter(deadline: .now() + 1.5) { copied = false }
                    } label: {
                        Text(copied ? "Copiado" : "Copiar")
                    }
                }
            }
        }
    }

    private func tabButton(_ title: String, index: Int) -> some View {
        Button {
            activeTab = index
        } label: {
            Text(title)
                .font(.caption.weight(.semibold))
                .padding(.horizontal, 14)
                .padding(.vertical, 7)
                .background(activeTab == index ? Color(red: 0.06, green: 0.64, blue: 0.50) : Color(white: 0.94))
                .foregroundStyle(activeTab == index ? .white : .primary)
                .clipShape(Capsule())
        }
    }
}

struct LumenWebPreviewView: UIViewRepresentable {
    let html: String
    let reloadToken: UUID
    let onConsoleMessage: (String) -> Void

    func makeCoordinator() -> Coordinator {
        Coordinator(onConsoleMessage: onConsoleMessage)
    }

    func makeUIView(context: Context) -> WKWebView {
        let config = WKWebViewConfiguration()
        config.userContentController.add(context.coordinator, name: "lumenConsole")
        let webView = WKWebView(frame: .zero, configuration: config)
        webView.isOpaque = false
        webView.backgroundColor = .clear
        context.coordinator.lastSignature = "\(reloadToken.uuidString)|\(html)"
        webView.loadHTMLString(html, baseURL: URL(string: "https://lumen.local/"))
        return webView
    }

    func updateUIView(_ uiView: WKWebView, context: Context) {
        let sig = "\(reloadToken.uuidString)|\(html)"
        if context.coordinator.lastSignature != sig {
            context.coordinator.lastSignature = sig
            uiView.loadHTMLString(html, baseURL: URL(string: "https://lumen.local/"))
        }
    }

    final class Coordinator: NSObject, WKScriptMessageHandler {
        var lastSignature = ""
        let onConsoleMessage: (String) -> Void

        init(onConsoleMessage: @escaping (String) -> Void) {
            self.onConsoleMessage = onConsoleMessage
        }

        func userContentController(_ userContentController: WKUserContentController, didReceive message: WKScriptMessage) {
            if let dict = message.body as? [String: Any],
               let msg = dict["message"] as? String {
                DispatchQueue.main.async {
                    self.onConsoleMessage(msg)
                }
            }
        }
    }
}
