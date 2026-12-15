package app.shilex.android.live

import org.json.JSONObject
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Base64

class LiveProtocolTest {
    private val setup = LiveProtocol.Setup(
        model = "gemini-3.1-flash-live-preview",
        systemInstruction = "Be brief.",
        voice = "Puck",
        languages = listOf("en-IN", "hi-IN"),
        resumeHandle = null,
    )

    @Test
    fun setupMatchesDesktopSession() {
        val body = JSONObject(LiveProtocol.setupMessage(setup)).getJSONObject("setup")
        assertEquals("models/gemini-3.1-flash-live-preview", body.getString("model"))
        val generation = body.getJSONObject("generationConfig")
        assertEquals("AUDIO", generation.getJSONArray("responseModalities").getString(0))
        assertEquals(
            "Puck",
            generation.getJSONObject("speechConfig").getJSONObject("voiceConfig")
                .getJSONObject("prebuiltVoiceConfig").getString("voiceName"),
        )
        assertEquals("Be brief.", body.getJSONObject("systemInstruction").getJSONArray("parts").getJSONObject(0).getString("text"))
        assertEquals(2, body.getJSONObject("inputAudioTranscription").getJSONArray("languageCodes").length())
        assertTrue(body.has("outputAudioTranscription"))
        assertFalse(body.getJSONObject("sessionResumption").has("handle"))
        val detection = body.getJSONObject("realtimeInputConfig").getJSONObject("automaticActivityDetection")
        assertEquals(850, detection.getInt("silenceDurationMs"))
    }

    @Test
    fun setupCarriesResumeHandle() {
        val body = JSONObject(LiveProtocol.setupMessage(setup.copy(resumeHandle = "abc"))).getJSONObject("setup")
        assertEquals("abc", body.getJSONObject("sessionResumption").getString("handle"))
    }

    @Test
    fun audioIsBase64Pcm16k() {
        val pcm = byteArrayOf(1, 2, 3, 4)
        val audio = JSONObject(LiveProtocol.audioMessage(pcm)).getJSONObject("realtimeInput").getJSONObject("audio")
        assertEquals("audio/pcm;rate=16000", audio.getString("mimeType"))
        assertArrayEquals(pcm, Base64.getDecoder().decode(audio.getString("data")))
    }

    @Test
    fun cameraInstructionAndPhotoAreSentInTheSameRealtimeTurn() {
        val photo = byteArrayOf(4, 5, 6)
        val body = JSONObject(LiveProtocol.imageMessage(photo, "Look only at this photo."))
            .getJSONObject("realtimeInput").getJSONArray("mediaChunks")
        assertEquals(2, body.length())
        assertEquals("text/plain", body.getJSONObject(0).getString("mimeType"))
        assertEquals("Look only at this photo.", body.getJSONObject(0).getString("data"))
        assertEquals("image/jpeg", body.getJSONObject(1).getString("mimeType"))
        assertArrayEquals(photo, Base64.getDecoder().decode(body.getJSONObject(1).getString("data")))
    }

    @Test
    fun parsesServerContentInOrder() {
        val data = Base64.getEncoder().encodeToString(byteArrayOf(9, 9))
        val message = """
            {"serverContent": {
              "inputTranscription": {"text": "namaste"},
              "modelTurn": {"parts": [{"inlineData": {"mimeType": "audio/pcm;rate=24000", "data": "$data"}}]},
              "outputTranscription": {"text": "Hello!"},
              "turnComplete": true
            }}
        """.trimIndent()
        val events = LiveProtocol.parse(message)
        assertEquals(LiveEvent.UserText("namaste"), events[0])
        val audio = events[1] as LiveEvent.Audio
        assertEquals(24000, audio.sampleRate)
        assertArrayEquals(byteArrayOf(9, 9), audio.pcm)
        assertEquals(LiveEvent.AssistantText("Hello!"), events[2])
        assertEquals(LiveEvent.TurnComplete, events[3])
    }

    @Test
    fun keepsSpeakerAndLanguageMetadataOnInputTranscription() {
        val events = LiveProtocol.parse(
            """{"serverContent":{"inputTranscription":{"text":"সুপ্রভাত","speaker_id":"2","language_code":"bn-BD"}}}""",
        )
        assertEquals(listOf(LiveEvent.UserText("সুপ্রভাত", "2", "bn-BD")), events)
    }

    @Test
    fun parsesControlMessages() {
        assertEquals(listOf(LiveEvent.SetupComplete), LiveProtocol.parse("""{"setupComplete": {}}"""))
        assertEquals(listOf(LiveEvent.GoAway), LiveProtocol.parse("""{"goAway": {"timeLeft": "10s"}}"""))
        assertEquals(
            listOf(LiveEvent.ResumeHandle("h1")),
            LiveProtocol.parse("""{"sessionResumptionUpdate": {"newHandle": "h1", "resumable": true}}"""),
        )
        assertTrue(LiveProtocol.parse("""{"sessionResumptionUpdate": {"resumable": false}}""").isEmpty())
        assertEquals(
            listOf(LiveEvent.Interrupted),
            LiveProtocol.parse("""{"serverContent": {"interrupted": true}}"""),
        )
    }

    @Test
    fun ignoresGarbage() {
        assertTrue(LiveProtocol.parse("not json").isEmpty())
    }

    @Test
    fun closeReasonsAreFriendly() {
        assertTrue("key" in LiveProtocol.describeClose(1007, "API key not valid. Please pass a valid API key."))
        assertTrue("rate limit" in LiveProtocol.describeClose(1011, "You exceeded your current quota"))
        assertEquals("Lost the connection to Gemini.", LiveProtocol.describeClose(-1, ""))
    }
}
