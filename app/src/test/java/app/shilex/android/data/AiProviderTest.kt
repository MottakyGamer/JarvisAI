package app.shilex.android.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AiProviderTest {
    @Test fun everyProviderHasHttpsEndpointAndUniqueVaultSlot() {
        assertTrue(AiProvider.entries.isNotEmpty())
        assertTrue(AiProvider.entries.all { it.endpoint.startsWith("https://") })
        assertEquals(AiProvider.entries.size, AiProvider.entries.map { it.keySlot }.toSet().size)
    }

    @Test fun nvidiaNimIsRegisteredAsAnOpenAiCompatibleProvider() {
        assertEquals("https://integrate.api.nvidia.com/v1/chat/completions", AiProvider.NVIDIA_NIM.endpoint)
        assertFalse(AiProvider.NVIDIA_NIM.anthropic)
    }

    @Test fun anthropicUsesItsOwnMessagesApi() {
        assertTrue(AiProvider.ANTHROPIC.anthropic)
        assertFalse(AiProvider.OPENAI.anthropic)
    }

    @Test fun defaultsAreNonEmptyAndKeySlotsDoNotContainProviderSecrets() {
        assertTrue(AiProvider.entries.all { it.defaultModel.isNotBlank() })
        assertTrue(AiProvider.entries.none { it.keySlot.contains("sk-") })
    }
}
