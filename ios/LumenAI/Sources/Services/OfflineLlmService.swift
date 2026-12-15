import Combine
import Foundation
import LocalLLMClient
import LocalLLMClientLlama

enum LlmDownloadState: Equatable {
    case idle
    case downloading(presetName: String, progress: Double)
    case ready(presetName: String)
    case error(String)
}

@MainActor
final class OfflineLlmService: ObservableObject {
    @Published var downloadState: LlmDownloadState = .idle
    @Published var isGenerating: Bool = false
    @Published var activePreset: CuratedGgufPreset?

    private var session: LLMSession?
    private var generationTask: Task<Void, Never>?
    private let activeModelDefaultsKey = "lumen_ios_active_preset_id"

    var isReady: Bool {
        session != nil && activePreset != nil
    }

    func downloadAndActivate(preset: CuratedGgufPreset) async {
        downloadState = .downloading(presetName: preset.displayName, progress: 0.0)
        do {
            let model = LLMSession.DownloadModel.llama(
                id: preset.repoId,
                model: preset.fileName,
                parameter: .init(
                    context: 4096,
                    temperature: 0.7,
                    topK: 40,
                    topP: 0.9
                )
            )
            try await model.downloadModel { [weak self] progress in
                Task { @MainActor in
                    self?.downloadState = .downloading(presetName: preset.displayName, progress: progress)
                }
            }
            let newSession = LLMSession(model: model)
            newSession.messages = [.system(LumenConstants.defaultSystemPrompt)]
            self.session = newSession
            self.activePreset = preset
            self.downloadState = .ready(presetName: preset.displayName)
            UserDefaults.standard.set(preset.id, forKey: activeModelDefaultsKey)
        } catch {
            downloadState = .error("No se pudo descargar o cargar el modelo: \(error.localizedDescription)")
        }
    }

    func restoreLastModelIfPossible() async {
        guard session == nil,
              let savedId = UserDefaults.standard.string(forKey: activeModelDefaultsKey),
              let preset = CuratedGgufPreset.all.first(where: { $0.id == savedId }) else { return }
        await downloadAndActivate(preset: preset)
    }

    func streamResponse(
        history: [ChatMessage],
        userPrompt: String,
        onChunk: @escaping (String) -> Void,
        onCompleted: @escaping (String) -> Void,
        onError: @escaping (String) -> Void
    ) {
        guard let session else {
            onError("Descarga y activa un modelo sin internet primero.")
            return
        }

        generationTask?.cancel()
        isGenerating = true

        generationTask = Task {
            var inputMessages: [LLMInput.Message] = [.system(LumenConstants.defaultSystemPrompt)]
            for msg in history.suffix(6) where !msg.content.isEmpty {
                if msg.role == "user" {
                    inputMessages.append(.user(msg.content))
                } else {
                    inputMessages.append(.assistant(msg.content))
                }
            }
            session.messages = inputMessages

            var accumulated = ""
            do {
                for try await chunk in session.streamResponse(to: userPrompt) {
                    if Task.isCancelled { break }
                    accumulated += chunk
                    onChunk(accumulated)
                }
                isGenerating = false
                onCompleted(accumulated.isEmpty ? "Listo." : accumulated)
            } catch {
                isGenerating = false
                if !Task.isCancelled {
                    onError(error.localizedDescription)
                }
            }
        }
    }

    func stopGeneration() {
        generationTask?.cancel()
        generationTask = nil
        isGenerating = false
    }
}
