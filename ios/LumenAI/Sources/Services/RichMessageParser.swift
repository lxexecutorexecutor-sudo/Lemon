import Foundation

struct ParsedAssistantContent: Equatable {
    let thinkingText: String
    let isThinkingInProgress: Bool
    let bodyText: String
}

enum MessageSegment: Identifiable, Equatable {
    case markdownText(id: String, text: String)
    case codeBlock(id: String, language: String, code: String, isClosed: Bool)

    var id: String {
        switch self {
        case .markdownText(let id, _): return id
        case .codeBlock(let id, _, _, _): return id
        }
    }
}

struct CodePreviewRequest: Identifiable, Equatable {
    let id = UUID().uuidString
    let language: String
    let code: String
    let companionHtml: String
    let companionCss: String
    let companionJs: String
}

struct JavaInspectionResult: Equatable {
    let classNames: [String]
    let methodSignatures: [String]
    let consoleLines: [String]
    let note: String?
}

enum RichMessageParser {
    static func parseAssistantContent(raw: String, isStreaming: Bool) -> ParsedAssistantContent {
        guard !raw.isEmpty else {
            return ParsedAssistantContent(thinkingText: "", isThinkingInProgress: false, bodyText: "")
        }

        var remaining = raw
        var thoughts: [String] = []

        if let regex = try? NSRegularExpression(
            pattern: "<(think|thought)>([\\s\\S]*?)</\\1>",
            options: [.caseInsensitive]
        ) {
            let matches = regex.matches(in: remaining, range: NSRange(remaining.startIndex..., in: remaining))
            for match in matches.reversed() {
                if match.numberOfRanges >= 3,
                   let innerRange = Range(match.range(at: 2), in: remaining),
                   let fullRange = Range(match.range(at: 0), in: remaining) {
                    let inner = remaining[innerRange].trimmingCharacters(in: .whitespacesAndNewlines)
                    if !inner.isEmpty { thoughts.insert(inner, at: 0) }
                    remaining.removeSubrange(fullRange)
                }
            }
        }

        var inProgress = false
        if let openRegex = try? NSRegularExpression(pattern: "<(think|thought)>([\\s\\S]*)$", options: [.caseInsensitive]),
           let match = openRegex.firstMatch(in: remaining, range: NSRange(remaining.startIndex..., in: remaining)),
           match.numberOfRanges >= 3,
           let innerRange = Range(match.range(at: 2), in: remaining),
           let fullRange = Range(match.range(at: 0), in: remaining) {
            let inner = remaining[innerRange].trimmingCharacters(in: .whitespacesAndNewlines)
            if !inner.isEmpty { thoughts.append(inner) }
            remaining.removeSubrange(fullRange)
            inProgress = isStreaming
        }

        return ParsedAssistantContent(
            thinkingText: thoughts.joined(separator: "\n\n").trimmingCharacters(in: .whitespacesAndNewlines),
            isThinkingInProgress: inProgress,
            bodyText: remaining.trimmingCharacters(in: .whitespacesAndNewlines)
        )
    }

    static func parseSegments(body: String, messageId: String) -> [MessageSegment] {
        guard !body.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty else { return [] }
        var segments: [MessageSegment] = []
        let lines = body.components(separatedBy: .newlines)
        var textBuffer: [String] = []
        var codeBuffer: [String] = []
        var inCode = false
        var codeLang = ""
        var segIndex = 0

        func flushText() {
            let txt = textBuffer.joined(separator: "\n").trimmingCharacters(in: .whitespacesAndNewlines)
            if !txt.isEmpty {
                segments.append(.markdownText(id: "\(messageId)_txt_\(segIndex)", text: txt))
                segIndex += 1
            }
            textBuffer.removeAll()
        }

        for line in lines {
            let trimmed = line.drop(while: { $0 == " " || $0 == "\t" })
            if trimmed.hasPrefix("```") {
                if !inCode {
                    flushText()
                    inCode = true
                    let rawLang = String(trimmed.dropFirst(3)).trimmingCharacters(in: .whitespaces)
                    codeLang = rawLang.split(whereSeparator: { $0.isWhitespace }).first.map(String.init)?.lowercased() ?? ""
                    codeBuffer.removeAll()
                } else {
                    let rawCode = codeBuffer.joined(separator: "\n").trimmingCharacters(in: .whitespacesAndNewlines)
                    let resolved = resolveLanguage(explicit: codeLang, code: rawCode)
                    let (finalLang, finalCode) = unwrapStyleOnlyCss(language: resolved, code: rawCode)
                    segments.append(.codeBlock(id: "\(messageId)_code_\(segIndex)", language: finalLang, code: finalCode, isClosed: true))
                    segIndex += 1
                    inCode = false
                    codeLang = ""
                    codeBuffer.removeAll()
                }
            } else if inCode {
                codeBuffer.append(line)
            } else {
                textBuffer.append(line)
            }
        }

        if inCode {
            let rawCode = codeBuffer.joined(separator: "\n").trimmingCharacters(in: .whitespacesAndNewlines)
            let resolved = resolveLanguage(explicit: codeLang, code: rawCode)
            let (finalLang, finalCode) = unwrapStyleOnlyCss(language: resolved, code: rawCode)
            segments.append(.codeBlock(id: "\(messageId)_code_\(segIndex)", language: finalLang, code: finalCode, isClosed: false))
        } else {
            flushText()
        }

        return segments
    }

    static func resolveLanguage(explicit: String, code: String) -> String {
        let norm = explicit.trimmingCharacters(in: .whitespacesAndNewlines).lowercased()
        if !norm.isEmpty {
            switch norm {
            case "htm", "xhtml": return "html"
            case "scss", "sass": return "css"
            case "js", "mjs", "jsx": return "javascript"
            case "kt", "kts": return "kotlin"
            case "py": return "python"
            default: return norm
            }
        }
        let lower = code.lowercased()
        if code.contains("public class ") || code.contains("System.out.print") {
            return "java"
        }
        if lower.contains("<!doctype") || lower.contains("<html") || lower.contains("<body") || lower.contains("<div") {
            return "html"
        }
        if lower.contains("@keyframes") || lower.contains(":root") || (lower.contains("{") && (lower.contains("background:") || lower.contains("color:") || lower.contains("border-radius:"))) {
            return "css"
        }
        if lower.contains("console.log(") || lower.contains("document.queryselector") {
            return "javascript"
        }
        return "código"
    }

    private static func unwrapStyleOnlyCss(language: String, code: String) -> (String, String) {
        guard language == "html" || language == "código" else { return (language, code) }
        guard let styleRegex = try? NSRegularExpression(pattern: "<style[^>]*>([\\s\\S]*?)</style>", options: [.caseInsensitive]) else {
            return (language, code)
        }
        let matches = styleRegex.matches(in: code, range: NSRange(code.startIndex..., in: code))
        guard !matches.isEmpty else { return (language, code) }

        var stripped = styleRegex.stringByReplacingMatches(in: code, range: NSRange(code.startIndex..., in: code), withTemplate: "")
        for tagPattern in ["<!DOCTYPE[^>]*>", "</?(?:html|head|meta|title|body)[^>]*>"] {
            if let r = try? NSRegularExpression(pattern: tagPattern, options: [.caseInsensitive]) {
                stripped = r.stringByReplacingMatches(in: stripped, range: NSRange(stripped.startIndex..., in: stripped), withTemplate: "")
            }
        }
        if stripped.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
            let pureCss = matches.compactMap { m -> String? in
                guard m.numberOfRanges >= 2, let r = Range(m.range(at: 1), in: code) else { return nil }
                return String(code[r]).trimmingCharacters(in: .whitespacesAndNewlines)
            }.joined(separator: "\n\n")
            return ("css", pureCss)
        }
        return (language, code)
    }

    static func isPreviewable(language: String) -> Bool {
        ["html", "htm", "css", "scss", "java", "svg", "javascript", "js"].contains(language.lowercased())
    }

    static func buildHtmlDocument(
        code: String,
        language: String,
        companionHtml: String = "",
        companionCss: String = "",
        companionJs: String = "",
        darkCanvas: Bool = false,
        useCompanionHtml: Bool = false
    ) -> String {
        let lang = language.lowercased()
        let bg = darkCanvas ? "#0F1117" : "#FFFFFF"
        let fg = darkCanvas ? "#F3F4F6" : "#0D0D0D"
        let stageBg = darkCanvas ? "#171B24" : "#F8FAFC"
        let stageBorder = darkCanvas ? "#2B3242" : "#E2E8F0"
        let muted = darkCanvas ? "#9CA3AF" : "#6B7280"

        let bridge = """
        <script>
        (function(){
          ['log','warn','error','info'].forEach(function(lvl){
            var orig = console[lvl];
            console[lvl] = function(){
              var msg = Array.prototype.slice.call(arguments).map(function(a){
                if (typeof a === 'object') { try { return JSON.stringify(a); } catch(e){ return String(a); } }
                return String(a);
              }).join(' ');
              if (window.webkit && window.webkit.messageHandlers && window.webkit.messageHandlers.lumenConsole) {
                window.webkit.messageHandlers.lumenConsole.postMessage({level: lvl, message: msg});
              }
              if (orig) orig.apply(console, arguments);
            };
          });
          window.addEventListener('error', function(e){
            if (window.webkit && window.webkit.messageHandlers && window.webkit.messageHandlers.lumenConsole) {
              window.webkit.messageHandlers.lumenConsole.postMessage({level: 'error', message: e.message || 'Error'});
            }
          });
        })();
        </script>
        """

        if lang == "css" || lang == "scss" {
            let css = (!code.contains("{") && code.contains(":")) ? ".cuadrado {\n\(code)\n}" : code
            if useCompanionHtml && !companionHtml.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
                return injectIntoHtml(html: companionHtml, css: css, js: companionJs, bridge: bridge, bg: bg, fg: fg)
            }

            let classNames = extractSelectors(pattern: "\\.([a-zA-Z_-][a-zA-Z0-9_-]*)", from: css).filter { !$0.hasPrefix("lumen-") }.prefix(10)
            let idNames = extractSelectors(pattern: "#([a-zA-Z_-][a-zA-Z0-9_-]*)(?=\\s*[:.\\[{,>~+\\s])", from: css).prefix(6)

            let idSamples = idNames.map { idName in
                "<div class=\"lumen-stage-item\"><span class=\"lumen-chip-label\">#\(idName)</span><div id=\"\(idName)\"></div></div>"
            }.joined(separator: "\n")

            let classSamples = classNames.map { cls in
                let isBtn = cls.lowercased().contains("btn") || cls.lowercased().contains("boton")
                let tag = isBtn ? "button" : "div"
                let inner = isBtn ? "Botón .\(cls)" : (css.lowercased().contains("height") ? "" : ".\(cls)")
                return "<div class=\"lumen-stage-item\"><span class=\"lumen-chip-label\">.\(cls)</span><\(tag) class=\"\(cls)\">\(inner)</\(tag)></div>"
            }.joined(separator: "\n")

            let fallback = (idSamples.isEmpty && classSamples.isEmpty)
                ? "<div class=\"lumen-stage-item\"><span class=\"lumen-chip-label\">CSS activo</span><div class=\"cuadrado\" style=\"width:96px;height:96px;border-radius:16px;border:1px dashed currentColor;display:flex;align-items:center;justify-content:center;font-size:12px;\">CSS</div></div>"
                : ""

            return """
            <!DOCTYPE html><html lang="es"><head><meta charset="utf-8" />
            <meta name="viewport" content="width=device-width, initial-scale=1.0" />
            \(bridge)
            <style>
              * { box-sizing: border-box; }
              html, body { margin: 0; padding: 0; min-height: 100%; background: \(bg); color: \(fg); font-family: -apple-system, sans-serif; }
              .lumen-stage-root { padding: 18px; display: flex; flex-direction: column; gap: 16px; }
              .lumen-stage-item { padding: 14px; border-radius: 14px; background: \(stageBg); border: 1px solid \(stageBorder); display: flex; flex-direction: column; align-items: center; gap: 12px; }
              .lumen-chip-label { align-self: flex-start; font-family: Menlo, monospace; font-size: 11px; font-weight: 600; color: \(muted); background: \(bg); border: 1px solid \(stageBorder); padding: 2px 8px; border-radius: 999px; }
            </style>
            <style>\(css)</style>
            </head><body><div class="lumen-stage-root">\(idSamples)\n\(classSamples)\n\(fallback)</div></body></html>
            """
        }

        if lang == "javascript" || lang == "js" {
            if !companionHtml.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
                return injectIntoHtml(html: companionHtml, css: companionCss, js: code, bridge: bridge, bg: bg, fg: fg)
            }
            return """
            <!DOCTYPE html><html lang="es"><head><meta charset="utf-8" />
            <meta name="viewport" content="width=device-width, initial-scale=1.0" />
            \(bridge)
            <style>body { font-family: Menlo, monospace; padding: 16px; margin: 0; background: \(bg); color: \(fg); } .log { padding: 8px 0; border-bottom: 1px solid \(stageBorder); font-size: 13px; }</style>
            </head><body><div id="out"></div><script>
            (function(){
              var o = document.getElementById('out');
              var orig = console.log;
              console.log = function(){
                var s = Array.prototype.slice.call(arguments).map(String).join(' ');
                var d = document.createElement('div'); d.className='log'; d.textContent='> '+s; o.appendChild(d);
                if (orig) orig.apply(console, arguments);
              };
              try { \(code) } catch(e){ console.log('Error: ' + e.message); }
            })();
            </script></body></html>
            """
        }

        return injectIntoHtml(html: code, css: companionCss, js: companionJs, bridge: bridge, bg: bg, fg: fg)
    }

    private static func extractSelectors(pattern: String, from css: String) -> [String] {
        guard let regex = try? NSRegularExpression(pattern: pattern) else { return [] }
        let matches = regex.matches(in: css, range: NSRange(css.startIndex..., in: css))
        var seen = Set<String>()
        var result: [String] = []
        for match in matches where match.numberOfRanges >= 2 {
            if let r = Range(match.range(at: 1), in: css) {
                let value = String(css[r])
                if seen.insert(value).inserted { result.append(value) }
            }
        }
        return result
    }

    private static func injectIntoHtml(html: String, css: String, js: String, bridge: String, bg: String, fg: String) -> String {
        let styleBlock = css.isEmpty ? "" : "<style>\(css)</style>"
        let scriptBlock = js.isEmpty ? "" : "<script>\(js)</script>"
        let themeStyle = "<style>html, body { background-color: \(bg); color: \(fg); }</style>"
        return """
        <!DOCTYPE html><html lang="es"><head><meta charset="utf-8" />
        <meta name="viewport" content="width=device-width, initial-scale=1.0" />
        \(bridge)\n\(themeStyle)\n\(styleBlock)</head><body>\(html)\n\(scriptBlock)</body></html>
        """
    }

    static func inspectJavaCode(_ code: String) -> JavaInspectionResult {
        let classes = extractSelectors(pattern: "\\b(?:public\\s+|final\\s+|abstract\\s+)*(?:class|interface|enum)\\s+([A-Za-z_][A-Za-z0-9_]*)", from: code)
        let methods = extractSelectors(pattern: "\\b(?:public|private|protected)?\\s*(?:static\\s+)?[A-Za-z0-9_<>\\[\\]]+\\s+([A-Za-z_][A-Za-z0-9_]*)\\s*\\([^)]*\\)", from: code)
            .filter { !["if", "for", "while", "switch", "catch"].contains($0) }

        var vars: [String: String] = [:]
        var console: [String] = []
        for rawLine in code.components(separatedBy: .newlines) {
            let line = rawLine.trimmingCharacters(in: .whitespaces).replacingOccurrences(of: ";", with: "")
            if let declRegex = try? NSRegularExpression(pattern: "^(?:String|int|long|double|boolean|var)\\s+(\\w+)\\s*=\\s*(.+)$"),
               let m = declRegex.firstMatch(in: line, range: NSRange(line.startIndex..., in: line)),
               let kRange = Range(m.range(at: 1), in: line),
               let vRange = Range(m.range(at: 2), in: line) {
                let rawVal = String(line[vRange]).trimmingCharacters(in: .whitespaces)
                vars[String(line[kRange])] = rawVal.trimmingCharacters(in: CharacterSet(charactersIn: "\""))
            } else if let printRegex = try? NSRegularExpression(pattern: "System\\.out\\.println\\((.*)\\)$"),
                      let m = printRegex.firstMatch(in: line, range: NSRange(line.startIndex..., in: line)),
                      let argRange = Range(m.range(at: 1), in: line) {
                let arg = String(line[argRange]).trimmingCharacters(in: .whitespaces)
                let resolved = arg.split(separator: "+").map { part -> String in
                    let p = part.trimmingCharacters(in: .whitespaces)
                    if p.hasPrefix("\"") && p.hasSuffix("\"") && p.count >= 2 {
                        return String(p.dropFirst().dropLast())
                    }
                    return vars[p] ?? p
                }.joined()
                console.append(resolved)
            }
        }
        let note = console.isEmpty ? "Estructura Java lista. Agrega System.out.println(...) para ver la salida en consola." : nil
        return JavaInspectionResult(classNames: classes, methodSignatures: methods, consoleLines: console, note: note)
    }
}
