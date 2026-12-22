package com.jarvis.pad6

import com.jarvis.pad6.ai.MultiAiRouter
import com.jarvis.pad6.model.AiProvider
import com.jarvis.pad6.model.ConnectionMode
import com.jarvis.pad6.model.OpenTargetPreference
import com.jarvis.pad6.model.ProviderStatusSnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class MultiAiRouterTest {

    @Test
    fun switchesProviderAndModelFromNaturalCommands() {
        val c1 = MultiAiRouter.parseSwitchCommand("switch to Claude Opus")
        assertNotNull(c1)
        assertEquals(AiProvider.CLAUDE, c1?.targetProvider)
        assertEquals("claude-opus-5-6", c1?.targetModel)
        assertNull(c1?.trailingPrompt)

        val c2 = MultiAiRouter.parseSwitchCommand("use gpt-6.3-astra")
        assertNotNull(c2)
        assertEquals(AiProvider.CHATGPT, c2?.targetProvider)
        assertEquals("gpt-6.3-astra", c2?.targetModel)

        val c3 = MultiAiRouter.parseSwitchCommand("Hey Jarvis, switch to anti-gravity carbon")
        assertNotNull(c3)
        assertEquals(AiProvider.ANTIGRAVITY, c3?.targetProvider)
        assertEquals("gemini-4-carbon", c3?.targetModel)

        val c4 = MultiAiRouter.parseSwitchCommand("council mode")
        assertEquals(AiProvider.COUNCIL, c4?.targetProvider)

        val c5 = MultiAiRouter.parseSwitchCommand("ask Gemini Neon explain quantum tunneling")
        assertEquals(AiProvider.GEMINI, c5?.targetProvider)
        assertEquals("gemini-4-neon", c5?.targetModel)
        assertEquals("explain quantum tunneling", c5?.trailingPrompt)
    }

    @Test
    fun autoRouterPrefersConnectedAndTaskMatchedProvider() {
        val statuses = AiProvider.coreProviders.associateWith { p ->
            ProviderStatusSnapshot(
                provider = p,
                mode = if (p == AiProvider.ANTIGRAVITY) ConnectionMode.API_KEY_POWER else ConnectionMode.SIGN_IN_PORTAL,
                selectedModel = p.defaultModel,
                openTarget = OpenTargetPreference.CUSTOM_TAB,
                hasApiKey = (p == AiProvider.ANTIGRAVITY),
                isSignInMarked = (p == AiProvider.CLAUDE),
                isNativeAppInstalled = false,
                customBaseUrl = "",
                customModels = p.curatedModels
            )
        }
        assertEquals(
            AiProvider.ANTIGRAVITY,
            MultiAiRouter.chooseAutoProvider("build an app in a sandbox with autonomous code execution", statuses, false)
        )
        assertEquals(
            AiProvider.COUNCIL,
            MultiAiRouter.chooseAutoProvider("compare all 4 AIs on this architecture", statuses, false)
        )
    }
}
