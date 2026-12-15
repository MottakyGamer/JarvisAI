package app.shilex.android.tools

import android.Manifest
import app.shilex.android.vision.CameraVision
import app.shilex.android.data.Settings
import org.json.JSONObject

object VisionTools {
    fun all(): List<PhoneTool> = listOf(CameraLook)

    private object CameraLook : PhoneTool {
        override val name = "camera_look"

        override fun declaration() = Schema.function(
            name,
            "Capture ONE fresh photo from the selected phone camera after the user asks. Let auto-focus and auto-exposure settle first; use the camera's auto-flash when available in low light. Send the actual captured JPEG to the live Gemini session and confirm the image frame was accepted. This is not continuous camera streaming. Answer strictly from visible pixels in this exact photo; never hallucinate objects, text, people, books, rooms or activities that are not clearly visible. Call it dark only when the photo itself is truly underexposed; if the target is absent, blurred, or occluded, say so. Use for reading a paper or identifying an object.",
            Schema.string("camera", "Which camera to use: back or front.", choices = listOf("back", "front")),
            Schema.string("question", "What the user wants to know about what the camera sees."),
        )

        override suspend fun run(args: JSONObject, host: ToolHost): JSONObject {
            if (!Settings(host.context).cameraVision) {
                return Results.failed("vision_mode_off", "Vision Mode (Camera) is OFF. Ask the user to turn it ON on the JARVIS Home screen before taking a camera snapshot.")
            }
            if (!host.hasPermission(Manifest.permission.CAMERA)) {
                return Results.failed("needs_permission", "ক্যামেরা পারমিশন দরকার। ব্যবহারকারীকে ক্যামেরা পারমিশন দিতে বলুন।")
            }
            val back = args.optString("camera", "back") != "front"
            val question = args.optString("question", "")
            val shot = CameraVision.capture(host.context, backCamera = back)
                ?: return Results.failed("camera_error", "ক্যামেরা থেকে ছবি নেওয়া যায়নি। ক্যামেরা পারমিশন/ক্যামেরা চেক করুন।")
            val context = "The attached image is a fresh one-time camera snapshot captured now for this exact user request. " +
                "User question: ${question.ifBlank { "Describe only what is clearly visible." }}. " +
                "Inspect the attached image in this same input. Ground every claim only in visible pixels. " +
                "Do not infer from earlier turns, app state, expected objects, or context. " +
                "If the requested subject is absent, blurred, dark, blocked, too small or unreadable, explicitly say you cannot see or verify it. " +
                "Do not claim to see anything outside this photograph."
            val sent = host.sendImageToSession(shot.jpeg, context)
            return if (sent) {
                val msg = if (question.isBlank()) {
                    "A fresh camera snapshot was captured and sent. Inspect ONLY this image. State only clearly visible facts. If the requested subject is not visibly present or legible, say that clearly; do not guess or invent anything. This is a one-time snapshot, not continuous vision."
                } else {
                    "A fresh camera snapshot was captured and sent. User question: $question. Inspect ONLY this exact image. Mention only visible details; if the subject/text is not clearly visible, say you cannot verify it. Never guess or invent objects. This is a one-time snapshot, not continuous vision."
                }
                Results.done(msg).apply {
                    put("image_sent", true)
                    put("width", shot.width)
                    put("height", shot.height)
                    put("bytes", shot.jpeg.size)
                }
            } else {
                Results.failed("no_live_session", "লাইভ ভয়েস সেশন চালু নেই। ব্যবহারকারীকে আগে ভয়েস সেশন চালু করতে বলুন, তারপর ক্যামেরা দেখতে বলুন।")
            }
        }
    }
}
