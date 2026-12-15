import SwiftUI

@main
struct LumenAIApp: App {
    @StateObject private var store = ConversationStore()
    @StateObject private var llmService = OfflineLlmService()

    var body: some Scene {
        WindowGroup {
            Group {
                if store.hasCompletedWelcome {
                    ChatView(store: store, llmService: llmService)
                } else {
                    WelcomeView {
                        store.completeWelcome()
                    }
                }
            }
            .preferredColorScheme(.light)
            .task {
                await llmService.restoreLastModelIfPossible()
            }
        }
    }
}
