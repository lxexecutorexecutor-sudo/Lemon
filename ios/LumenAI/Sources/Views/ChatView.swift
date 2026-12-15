import PhotosUI
import SwiftUI
import UniformTypeIdentifiers

struct ChatView: View {
    @ObservedObject var store: ConversationStore
    @ObservedObject var llmService: OfflineLlmService

    @State private var composerText = ""
    @State private var pendingAttachments: [ChatAttachment] = []
    @State private var showDrawer = false
    @State private var showModelsSheet = false
    @State private var showSettingsSheet = false
    @State private var showAttachMenu = false
    @State private var showPhotoPicker = false
    @State private var showFileImporter = false
    @State private var selectedPhotoItem: PhotosPickerItem?
    @State private var previewingCode: CodePreviewRequest?
    @State private var expandedCodeIds: Set<String> = []
    @State private var streamingMessageId: String?
    @State private var autoFollowBottom = true

    private let emerald = Color(red: 0.06, green: 0.64, blue: 0.50)

    private var messages: [ChatMessage] {
        store.activeConversation?.messages ?? []
    }

    var body: some View {
        ZStack(alignment: .leading) {
            Color.white.ignoresSafeArea()

            VStack(spacing: 0) {
                topBar
                Divider().overlay(Color(white: 0.90))

                if messages.isEmpty {
                    emptyState
                } else {
                    messageList
                }

                composerBar
            }

            if showDrawer {
                Color.black.opacity(0.28)
                    .ignoresSafeArea()
                    .onTapGesture {
                        withAnimation(.easeOut(duration: 0.2)) { showDrawer = false }
                    }
                drawerSidebar
                    .transition(.move(edge: .leading))
            }
        }
        .sheet(isPresented: $showModelsSheet) {
            ModelsSheet(llmService: llmService)
        }
        .sheet(isPresented: $showSettingsSheet) {
            SettingsSheet(store: store)
        }
        .sheet(item: $previewingCode) { req in
            CodePreviewSheet(request: req)
        }
        .confirmationDialog("Adjuntar", isPresented: $showAttachMenu, titleVisibility: .visible) {
            Button("Imagen") { showPhotoPicker = true }
            Button("Archivo") { showFileImporter = true }
            Button("Cancelar", role: .cancel) {}
        }
        .photosPicker(isPresented: $showPhotoPicker, selection: $selectedPhotoItem, matching: .images)
        .onChange(of: selectedPhotoItem) { _, item in
            guard let item else { return }
            Task {
                if let data = try? await item.loadTransferable(type: Data.self) {
                    let fileName = "imagen_\(Int(Date().timeIntervalSince1970)).jpg"
                    let url = saveTempAttachment(data: data, name: fileName)
                    pendingAttachments.append(
                        ChatAttachment(
                            id: UUID().uuidString,
                            displayName: fileName,
                            mimeType: "image/jpeg",
                            sizeBytes: Int64(data.count),
                            localPath: url.path,
                            kind: .image,
                            summary: "Imagen · \(ByteCountFormatter.string(fromByteCount: Int64(data.count), countStyle: .file))"
                        )
                    )
                }
                selectedPhotoItem = nil
            }
        }
        .fileImporter(isPresented: $showFileImporter, allowedContentTypes: [.item], allowsMultipleSelection: false) { result in
            if case .success(let urls) = result, let url = urls.first {
                let accessed = url.startAccessingSecurityScopedResource()
                defer { if accessed { url.stopAccessingSecurityScopedResource() } }
                if let data = try? Data(contentsOf: url) {
                    let savedUrl = saveTempAttachment(data: data, name: url.lastPathComponent)
                    let ext = url.pathExtension.lowercased()
                    let kind: AttachmentKind = ["mp4", "mov", "m4v"].contains(ext) ? .video : .file
                    let excerpt = ["txt", "md", "html", "css", "java", "js", "swift", "json"].contains(ext)
                        ? String(data: data.prefix(2000), encoding: .utf8)
                        : nil
                    pendingAttachments.append(
                        ChatAttachment(
                            id: UUID().uuidString,
                            displayName: url.lastPathComponent,
                            mimeType: "application/octet-stream",
                            sizeBytes: Int64(data.count),
                            localPath: savedUrl.path,
                            kind: kind,
                            summary: "Archivo · \(ByteCountFormatter.string(fromByteCount: Int64(data.count), countStyle: .file))",
                            textExcerpt: excerpt
                        )
                    )
                }
            }
        }
    }

    private var topBar: some View {
        HStack {
            Button {
                withAnimation(.easeOut(duration: 0.22)) { showDrawer = true }
            } label: {
                Image(systemName: "line.3.horizontal")
                    .font(.title3.weight(.medium))
                    .foregroundStyle(.primary)
                    .frame(width: 44, height: 44)
            }

            Spacer()

            Button {
                showModelsSheet = true
            } label: {
                HStack(spacing: 6) {
                    Text("Modelos")
                        .font(.headline)
                        .foregroundStyle(.primary)
                    Image(systemName: "chevron.down")
                        .font(.caption.weight(.semibold))
                        .foregroundStyle(.secondary)

                    statusBadge
                }
                .padding(.horizontal, 10)
                .padding(.vertical, 6)
            }

            Spacer()

            Button {
                store.createNewConversation()
            } label: {
                Image(systemName: "square.and.pencil")
                    .font(.title3)
                    .foregroundStyle(.primary)
                    .frame(width: 44, height: 44)
            }
        }
        .padding(.horizontal, 10)
        .frame(height: 54)
        .background(Color.white)
    }

    @ViewBuilder
    private var statusBadge: some View {
        switch llmService.downloadState {
        case .downloading(_, let progress):
            Text("\(Int(progress * 100))%")
                .font(.caption2.weight(.semibold))
                .foregroundStyle(emerald)
                .padding(.horizontal, 8)
                .padding(.vertical, 3)
                .background(emerald.opacity(0.12))
                .clipShape(Capsule())
        case .ready(let name):
            Text(name.contains("Qwen") ? "Qwen2.5-0.5B" : "Offline")
                .font(.caption2.weight(.semibold))
                .foregroundStyle(emerald)
                .padding(.horizontal, 8)
                .padding(.vertical, 3)
                .background(emerald.opacity(0.12))
                .clipShape(Capsule())
        default:
            Text("Qwen2.5 · 491 MB")
                .font(.caption2.weight(.medium))
                .foregroundStyle(.secondary)
                .padding(.horizontal, 8)
                .padding(.vertical, 3)
                .background(Color(white: 0.94))
                .clipShape(Capsule())
        }
    }

    private var emptyState: some View {
        ScrollView {
            VStack(spacing: 18) {
                Spacer(minLength: 40)

                Image("WelcomeEmblem")
                    .resizable()
                    .scaledToFill()
                    .frame(width: 58, height: 58)
                    .clipShape(Circle())
                    .overlay(Circle().stroke(Color(white: 0.88), lineWidth: 1))

                Text(llmService.isReady ? "¿En qué te puedo ayudar?" : "Descarga el modelo para chatear")
                    .font(.title2.weight(.semibold))
                    .multilineTextAlignment(.center)

                if llmService.isReady {
                    HStack(spacing: 6) {
                        Image(systemName: "wifi.slash")
                        Text("IA sin internet activa · \(llmService.activePreset?.displayName ?? "")")
                    }
                    .font(.caption.weight(.medium))
                    .foregroundStyle(emerald)
                    .padding(.horizontal, 12)
                    .padding(.vertical, 7)
                    .background(emerald.opacity(0.12))
                    .clipShape(Capsule())

                    LazyVGrid(columns: [GridItem(.flexible()), GridItem(.flexible())], spacing: 10) {
                        suggestionCard("Diseño HTML + CSS", "Tarjeta moderna lista para ver", "Crea una tarjeta moderna con botón usando HTML y CSS completo.")
                        suggestionCard("Código en Java", "Clase ejecutable con consola", "Escribe un programa completo en Java con bucle for y System.out.println.")
                        suggestionCard("Solo CSS", "Cuadrado animado en CSS", "Crea un cuadrado animado con degradado usando únicamente CSS puro.")
                        suggestionCard("Redacta un texto", "Mensajes claros y directos", "Ayúdame a redactar un mensaje breve y profesional.")
                    }
                    .padding(.top, 8)
                } else {
                    modelGateCard
                }
            }
            .padding(20)
        }
    }

    private func suggestionCard(_ title: String, _ subtitle: String, _ prompt: String) -> some View {
        Button {
            sendPrompt(prompt)
        } label: {
            VStack(alignment: .leading, spacing: 4) {
                Text(title).font(.subheadline.weight(.semibold)).foregroundStyle(.primary)
                Text(subtitle).font(.caption).foregroundStyle(.secondary).lineLimit(1)
            }
            .frame(maxWidth: .infinity, alignment: .leading)
            .padding(12)
            .background(Color(red: 0.96, green: 0.97, blue: 0.98))
            .clipShape(RoundedRectangle(cornerRadius: 14))
            .overlay(RoundedRectangle(cornerRadius: 14).stroke(Color(white: 0.88), lineWidth: 1))
        }
        .buttonStyle(.plain)
    }

    private var modelGateCard: some View {
        VStack(alignment: .leading, spacing: 12) {
            Text("Qwen2.5-0.5B-Instruct")
                .font(.headline)
            Text("491 MB · Q4_K_M · Funciona 100 % sin internet en tu iPhone")
                .font(.caption)
                .foregroundStyle(.secondary)

            switch llmService.downloadState {
            case .downloading(let name, let progress):
                ProgressView(value: progress)
                    .tint(emerald)
                Text("Descargando \(name): \(Int(progress * 100))%")
                    .font(.caption)
                    .foregroundStyle(.secondary)

            case .error(let msg):
                Text(msg).font(.caption).foregroundStyle(.red)
                Button {
                    Task { await llmService.downloadAndActivate(preset: CuratedGgufPreset.all[0]) }
                } label: {
                    Text("Reintentar descarga")
                        .font(.subheadline.weight(.semibold))
                        .foregroundStyle(.white)
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 12)
                        .background(emerald)
                        .clipShape(Capsule())
                }

            default:
                Button {
                    Task { await llmService.downloadAndActivate(preset: CuratedGgufPreset.all[0]) }
                } label: {
                    HStack {
                        Image(systemName: "icloud.and.arrow.down")
                        Text("Descargar Qwen2.5-0.5B (491 MB)")
                    }
                    .font(.subheadline.weight(.semibold))
                    .foregroundStyle(.white)
                    .frame(maxWidth: .infinity)
                    .padding(.vertical, 12)
                    .background(emerald)
                    .clipShape(Capsule())
                }
            }

            Button("Ver todos los modelos") {
                showModelsSheet = true
            }
            .font(.caption.weight(.medium))
            .frame(maxWidth: .infinity)
        }
        .padding(16)
        .background(Color(red: 0.96, green: 0.97, blue: 0.98))
        .clipShape(RoundedRectangle(cornerRadius: 18))
        .overlay(RoundedRectangle(cornerRadius: 18).stroke(Color(white: 0.88), lineWidth: 1))
    }

    private var messageList: some View {
        ScrollViewReader { proxy in
            ZStack(alignment: .bottom) {
                ScrollView {
                    LazyVStack(spacing: 18) {
                        ForEach(messages) { message in
                            if message.role == "user" {
                                HStack {
                                    Spacer(minLength: 48)
                                    VStack(alignment: .trailing, spacing: 6) {
                                        ForEach(message.attachments) { att in
                                            HStack(spacing: 6) {
                                                Image(systemName: att.kind == .image ? "photo" : "doc")
                                                Text(att.displayName).lineLimit(1)
                                            }
                                            .font(.caption)
                                            .padding(.horizontal, 10)
                                            .padding(.vertical, 6)
                                            .background(Color.white)
                                            .clipShape(RoundedRectangle(cornerRadius: 10))
                                        }
                                        if !message.content.isEmpty {
                                            Text(message.content)
                                                .font(.body)
                                                .textSelection(.enabled)
                                        }
                                    }
                                    .padding(.horizontal, 14)
                                    .padding(.vertical, 10)
                                    .background(Color(red: 0.95, green: 0.96, blue: 0.97))
                                    .clipShape(RoundedRectangle(cornerRadius: 20, style: .continuous))
                                }
                            } else {
                                HStack(alignment: .top, spacing: 10) {
                                    Image("WelcomeEmblem")
                                        .resizable()
                                        .scaledToFill()
                                        .frame(width: 28, height: 28)
                                        .clipShape(Circle())

                                    RichAssistantMessageView(
                                        messageId: message.id,
                                        rawContent: message.content,
                                        isStreaming: message.id == streamingMessageId,
                                        expandedCodeIds: $expandedCodeIds,
                                        onPreviewCode: { previewingCode = $0 }
                                    )
                                    .frame(maxWidth: .infinity, alignment: .leading)
                                }
                            }
                        }

                        Color.clear
                            .frame(height: 10)
                            .id("bottom_anchor")
                    }
                    .padding(16)
                }
                .simultaneousGesture(
                    DragGesture(minimumDistance: 8).onChanged { _ in
                        autoFollowBottom = false
                    }
                )
                .onChange(of: messages.last?.content) { _, _ in
                    if autoFollowBottom {
                        proxy.scrollTo("bottom_anchor", anchor: .bottom)
                    }
                }
                .onChange(of: messages.count) { _, _ in
                    if autoFollowBottom {
                        withAnimation(.easeOut(duration: 0.2)) {
                            proxy.scrollTo("bottom_anchor", anchor: .bottom)
                        }
                    }
                }

                if !autoFollowBottom {
                    Button {
                        autoFollowBottom = true
                        withAnimation(.easeOut(duration: 0.25)) {
                            proxy.scrollTo("bottom_anchor", anchor: .bottom)
                        }
                    } label: {
                        HStack(spacing: 6) {
                            Image(systemName: "arrow.down")
                            Text("Ir al final")
                        }
                        .font(.caption.weight(.semibold))
                        .foregroundStyle(.primary)
                        .padding(.horizontal, 14)
                        .padding(.vertical, 8)
                        .background(.white)
                        .clipShape(Capsule())
                        .shadow(color: .black.opacity(0.12), radius: 6, y: 2)
                    }
                    .padding(.bottom, 12)
                }
            }
        }
    }

    private var composerBar: some View {
        VStack(spacing: 8) {
            if !pendingAttachments.isEmpty {
                ScrollView(.horizontal, showsIndicators: false) {
                    HStack(spacing: 8) {
                        ForEach(pendingAttachments) { att in
                            HStack(spacing: 6) {
                                Image(systemName: att.kind == .image ? "photo" : "doc")
                                Text(att.displayName).lineLimit(1)
                                Button {
                                    pendingAttachments.removeAll(where: { $0.id == att.id })
                                } label: {
                                    Image(systemName: "xmark.circle.fill")
                                }
                            }
                            .font(.caption)
                            .padding(.horizontal, 10)
                            .padding(.vertical, 6)
                            .background(Color(white: 0.94))
                            .clipShape(Capsule())
                        }
                    }
                    .padding(.horizontal, 16)
                }
            }

            HStack(alignment: .bottom, spacing: 8) {
                Button {
                    showAttachMenu = true
                } label: {
                    Image(systemName: "plus")
                        .font(.title3.weight(.medium))
                        .foregroundStyle(.primary)
                        .frame(width: 40, height: 40)
                }

                TextField(
                    llmService.isReady ? "Pregunta lo que quieras" : "Descarga Qwen2.5-0.5B para chatear",
                    text: $composerText,
                    axis: .vertical
                )
                .lineLimit(1...5)
                .disabled(!llmService.isReady)
                .padding(.vertical, 8)
                .onTapGesture {
                    if !llmService.isReady { showModelsSheet = true }
                }

                Button {
                    if llmService.isGenerating {
                        llmService.stopGeneration()
                    } else {
                        sendPrompt(nil)
                    }
                } label: {
                    Image(systemName: llmService.isGenerating ? "stop.fill" : "arrow.up")
                        .font(.subheadline.weight(.bold))
                        .foregroundStyle(.white)
                        .frame(width: 36, height: 36)
                        .background((llmService.isReady && (!composerText.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty || !pendingAttachments.isEmpty || llmService.isGenerating)) ? emerald : Color(white: 0.78))
                        .clipShape(Circle())
                }
                .disabled(!llmService.isReady && !llmService.isGenerating)
            }
            .padding(.horizontal, 10)
            .padding(.vertical, 6)
            .background(Color(red: 0.95, green: 0.96, blue: 0.97))
            .clipShape(RoundedRectangle(cornerRadius: 26, style: .continuous))
            .overlay(RoundedRectangle(cornerRadius: 26, style: .continuous).stroke(Color(white: 0.88), lineWidth: 1))
            .padding(.horizontal, 14)
            .padding(.vertical, 10)
        }
        .background(Color.white)
    }

    private var drawerSidebar: some View {
        VStack(alignment: .leading, spacing: 12) {
            Button {
                store.createNewConversation()
                withAnimation { showDrawer = false }
            } label: {
                Label("Nuevo chat", systemImage: "square.and.pencil")
                    .font(.subheadline.weight(.semibold))
                    .foregroundStyle(.primary)
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .padding(10)
            }

            Button {
                withAnimation { showDrawer = false }
                showModelsSheet = true
            } label: {
                Label("Modelos", systemImage: "cpu")
                    .font(.subheadline.weight(.semibold))
                    .foregroundStyle(.primary)
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .padding(10)
            }

            Divider()

            ScrollView {
                LazyVStack(spacing: 4) {
                    ForEach(store.conversations) { conv in
                        HStack {
                            Button {
                                store.selectConversation(conv.id)
                                withAnimation { showDrawer = false }
                            } label: {
                                Text(conv.title)
                                    .font(.subheadline)
                                    .lineLimit(1)
                                    .foregroundStyle(.primary)
                                    .frame(maxWidth: .infinity, alignment: .leading)
                            }
                            Button(role: .destructive) {
                                store.deleteConversation(conv.id)
                            } label: {
                                Image(systemName: "trash")
                                    .font(.caption)
                                    .foregroundStyle(.secondary)
                            }
                        }
                        .padding(.horizontal, 10)
                        .padding(.vertical, 8)
                        .background(conv.id == store.activeConversationId ? Color(white: 0.94) : .clear)
                        .clipShape(RoundedRectangle(cornerRadius: 10))
                    }
                }
            }

            Divider()

            Button {
                withAnimation { showDrawer = false }
                showSettingsSheet = true
            } label: {
                HStack(spacing: 10) {
                    Circle()
                        .fill(emerald)
                        .frame(width: 34, height: 34)
                        .overlay(
                            Text(String(store.displayName.prefix(1)).uppercased())
                                .font(.subheadline.weight(.bold))
                                .foregroundStyle(.white)
                        )
                    VStack(alignment: .leading) {
                        Text(store.displayName).font(.subheadline.weight(.semibold)).foregroundStyle(.primary)
                        Text("Lumen AI · Perfil activo").font(.caption).foregroundStyle(.secondary)
                    }
                    Spacer()
                    Image(systemName: "gearshape").foregroundStyle(.secondary)
                }
                .padding(10)
                .background(Color(white: 0.96))
                .clipShape(RoundedRectangle(cornerRadius: 14))
            }
        }
        .padding(14)
        .frame(width: 290)
        .frame(maxHeight: .infinity)
        .background(Color.white)
    }

    private func sendPrompt(_ overridePrompt: String?) {
        guard llmService.isReady else {
            showModelsSheet = true
            return
        }
        guard let convId = store.activeConversationId else { return }
        let rawText = (overridePrompt ?? composerText).trimmingCharacters(in: .whitespacesAndNewlines)
        guard !rawText.isEmpty || !pendingAttachments.isEmpty else { return }

        let attachmentsToSend = pendingAttachments
        if overridePrompt == nil {
            composerText = ""
            pendingAttachments = []
        }

        let attachmentContext = attachmentsToSend.map { att in
            var line = "- \(att.displayName) (\(att.summary))"
            if let excerpt = att.textExcerpt, !excerpt.isEmpty {
                line += "\nContenido:\n\(excerpt)"
            }
            return line
        }.joined(separator: "\n")

        let promptForModel = attachmentContext.isEmpty ? rawText : "\(rawText)\n\n[Archivos adjuntos]\n\(attachmentContext)"
        let priorHistory = store.activeConversation?.messages ?? []

        let userMsg = ChatMessage(
            id: UUID().uuidString,
            role: "user",
            content: rawText.isEmpty ? "Archivo adjunto" : rawText,
            attachments: attachmentsToSend
        )
        autoFollowBottom = true
        store.appendMessage(userMsg, to: convId)

        let assistantId = UUID().uuidString
        let placeholder = ChatMessage(id: assistantId, role: "assistant", content: "")
        store.appendMessage(placeholder, to: convId)
        streamingMessageId = assistantId

        llmService.streamResponse(
            history: priorHistory,
            userPrompt: promptForModel,
            onChunk: { partial in
                store.updateMessageContent(conversationId: convId, messageId: assistantId, content: partial)
            },
            onCompleted: { final in
                store.updateMessageContent(conversationId: convId, messageId: assistantId, content: final)
                streamingMessageId = nil
            },
            onError: { err in
                store.updateMessageContent(conversationId: convId, messageId: assistantId, content: "Error: \(err)")
                streamingMessageId = nil
            }
        )
    }

    private func saveTempAttachment(data: Data, name: String) -> URL {
        let dir = FileManager.default.urls(for: .cachesDirectory, in: .userDomainMask).first!
        let url = dir.appendingPathComponent("\(UUID().uuidString)_\(name)")
        try? data.write(to: url)
        return url
    }
}

struct ModelsSheet: View {
    @ObservedObject var llmService: OfflineLlmService
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        NavigationStack {
            List {
                Section("Modelos GGUF sin internet") {
                    ForEach(CuratedGgufPreset.all) { preset in
                        VStack(alignment: .leading, spacing: 8) {
                            HStack {
                                VStack(alignment: .leading, spacing: 2) {
                                    Text(preset.displayName).font(.headline)
                                    Text(preset.subtitle).font(.caption).foregroundStyle(.secondary)
                                    Text(preset.sizeLabel).font(.caption2).foregroundStyle(.secondary)
                                }
                                Spacer()
                                if llmService.activePreset?.id == preset.id {
                                    Text("Activo")
                                        .font(.caption.weight(.semibold))
                                        .foregroundStyle(Color(red: 0.06, green: 0.64, blue: 0.50))
                                }
                            }

                            if case .downloading(let name, let progress) = llmService.downloadState, name == preset.displayName {
                                ProgressView(value: progress)
                                Text("Descargando \(Int(progress * 100))%…").font(.caption).foregroundStyle(.secondary)
                            } else {
                                Button(llmService.activePreset?.id == preset.id ? "Recargar modelo" : "Descargar y activar") {
                                    Task { await llmService.downloadAndActivate(preset: preset) }
                                }
                                .buttonStyle(.borderedProminent)
                                .tint(Color(red: 0.06, green: 0.64, blue: 0.50))
                            }
                        }
                        .padding(.vertical, 6)
                    }
                }
            }
            .navigationTitle("Modelos locales")
            .toolbar {
                ToolbarItem(placement: .topBarTrailing) {
                    Button("Listo") { dismiss() }
                }
            }
        }
    }
}

struct SettingsSheet: View {
    @ObservedObject var store: ConversationStore
    @Environment(\.dismiss) private var dismiss
    @State private var nameDraft = ""

    var body: some View {
        NavigationStack {
            Form {
                Section("Tu perfil") {
                    TextField("Tu nombre", text: $nameDraft)
                    Button("Guardar nombre") {
                        store.updateDisplayName(nameDraft)
                    }
                }
                Section("Aplicación") {
                    LabeledContent("Versión", value: "v1.6 (iOS)")
                    Button("Ver bienvenida") {
                        dismiss()
                        store.reopenWelcome()
                    }
                    Button("Borrar historial", role: .destructive) {
                        store.clearAllHistory()
                    }
                }
            }
            .navigationTitle("Perfil y ajustes")
            .onAppear { nameDraft = store.displayName }
            .toolbar {
                ToolbarItem(placement: .topBarTrailing) {
                    Button("Cerrar") { dismiss() }
                }
            }
        }
    }
}
