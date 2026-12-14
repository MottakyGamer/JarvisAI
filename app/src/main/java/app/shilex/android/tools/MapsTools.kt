package app.shilex.android.tools

import android.content.Intent
import android.net.Uri
import org.json.JSONObject

object MapsTools {
    fun all(): List<PhoneTool> = listOf(MapsNavigate)

    private object MapsNavigate : PhoneTool {
        override val name = "maps_navigate"

        override fun declaration() = Schema.function(
            name,
            "Open Google Maps turn-by-turn navigation to a destination place or address.",
            Schema.string("destination", "Destination place name or address.", required = true),
            Schema.string("mode", "Travel mode: d=driving, w=walking, b=bicycling, l=two-wheeler.", choices = listOf("d", "w", "b", "l")),
        )

        override suspend fun run(args: JSONObject, host: ToolHost): JSONObject {
            val destination = args.text("destination")
            if (destination.isBlank()) return Results.failed("no_destination", "গন্তব্য বলুন।")
            val mode = args.optString("mode", "d").ifBlank { "d" }
            val uri = Uri.parse("google.navigation:q=${Uri.encode(destination)}&mode=${Uri.encode(mode)}")
            val intent = Intent(Intent.ACTION_VIEW, uri).apply { setPackage("com.google.android.apps.maps") }
            val fallback = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/maps/dir/?api=1&destination=${Uri.encode(destination)}&travelmode=${travelMode(mode)}"))
            val result = runCatching { host.context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            return if (result.isSuccess) {
                Results.done("Google Maps-এ $destination এর দিকে নেভিগেশন শুরু করা হচ্ছে।")
            } else {
                runCatching { host.context.startActivity(fallback.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                    .fold(
                        onSuccess = { Results.done("Google Maps-এ $destination খুলেছি।") },
                        onFailure = { Results.failed("no_maps", "Google Maps খোলা যায়নি।") },
                    )
            }
        }

        private fun travelMode(mode: String): String = when (mode) {
            "w" -> "walking"
            "b" -> "bicycling"
            "l" -> "two_wheeler"
            else -> "driving"
        }
    }
}
