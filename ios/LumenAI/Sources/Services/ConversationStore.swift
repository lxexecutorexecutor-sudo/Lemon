import Foundation
import SwiftUI

@MainActor
final class ConversationStore: ObservableObject {
    @Published var conversations: [ChatConversation] = []
    @Published var activeConversationId: String?
    @Published var hasCompletedWelcome: Bool
    @Published var displayName: String

    private let defaults = UserDefaults.standard
    private let welcomeKey = "lumen_has_completed_welcome"
    private let nameKey = "lumen_display_name"

    private var fileURL: URL {
        let dir = FileManager.default.urls(for: .applicationSupportDirectory, in: .userDomainMask).first!
        try? FileManager.default.createDirectory(at: dir, withIntermediateDirectories: true)
        return dir.appendingPathComponent("lumen_conversations.json")
    }

    init() {
        self.hasCompletedWelcome = defaults.bool(forKey: welcomeKey)
        self.displayName = defaults.string(forKey: nameKey) ?? "Mi perfil"
        load()
        if activeConversationId == nil {
            createNewConversation()
        }
    }

    var activeConversation: ChatConversation? {
        conversations.first(where: { $0.id == activeConversationId })
    }

    func completeWelcome() {
        hasCompletedWelcome = true
        defaults.set(true, forKey: welcomeKey)
    }

    func reopenWelcome() {
        hasCompletedWelcome = false
        defaults.set(false, forKey: welcomeKey)
    }

    func updateDisplayName(_ name: String) {
        let trimmed = name.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmed.isEmpty else { return }
        displayName = trimmed
        defaults.set(trimmed, forKey: nameKey)
    }

    func createNewConversation() {
        let conv = ChatConversation(
            id: UUID().uuidString,
            title: "Nuevo chat",
            messages: [],
            updatedAt: Date()
        )
        conversations.insert(conv, at: 0)
        activeConversationId = conv.id
        save()
    }

    func selectConversation(_ id: String) {
        activeConversationId = id
    }

    func deleteConversation(_ id: String) {
        conversations.removeAll(where: { $0.id == id })
        if activeConversationId == id {
            activeConversationId = conversations.first?.id
            if activeConversationId == nil {
                createNewConversation()
            }
        }
        save()
    }

    func clearAllHistory() {
        conversations.removeAll()
        createNewConversation()
    }

    func appendMessage(_ message: ChatMessage, to conversationId: String) {
        guard let idx = conversations.firstIndex(where: { $0.id == conversationId }) else { return }
        conversations[idx].messages.append(message)
        if conversations[idx].title == "Nuevo chat", message.role == "user", !message.content.isEmpty {
            conversations[idx].title = String(message.content.prefix(42))
        }
        conversations[idx].updatedAt = Date()
        let updated = conversations.remove(at: idx)
        conversations.insert(updated, at: 0)
        save()
    }

    func updateMessageContent(conversationId: String, messageId: String, content: String) {
        guard let cIdx = conversations.firstIndex(where: { $0.id == conversationId }),
              let mIdx = conversations[cIdx].messages.firstIndex(where: { $0.id == messageId }) else { return }
        conversations[cIdx].messages[mIdx].content = content
        conversations[cIdx].updatedAt = Date()
        save()
    }

    private func load() {
        guard let data = try? Data(contentsOf: fileURL),
              let decoded = try? JSONDecoder().decode([ChatConversation].self, from: data) else { return }
        conversations = decoded.sorted(by: { $0.updatedAt > $1.updatedAt })
        activeConversationId = conversations.first?.id
    }

    private func save() {
        guard let data = try? JSONEncoder().encode(conversations) else { return }
        try? data.write(to: fileURL, options: .atomic)
    }
}
