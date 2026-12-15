package app.shilex.android.orb

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.PixelFormat
import android.provider.Settings as AndroidSettings
import android.view.Gravity
import android.view.WindowManager
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.shilex.android.Branding
import app.shilex.android.Diag
import app.shilex.android.MainActivity
import app.shilex.android.assistant.Phase
import app.shilex.android.assistant.VoiceSession
import app.shilex.android.data.Settings
import app.shilex.android.ui.Orb
import app.shilex.android.ui.ShilexTheme
import kotlin.math.roundToInt

/**
 * JARVIS's orb floating over every app, so it can be used without opening JARVIS: tap to talk
 * (tap again to stop, or to cut in while it speaks), double-tap to type, drag to move; it
 * settles at the nearest side. Hidden while JARVIS's own screen is open, which has the big orb.
 */
object FloatingOrb {
    private var host: OverlayHost? = null
    private var params: WindowManager.LayoutParams? = null

    /** True while JARVIS's own screen is in front. */
    @Volatile var appVisible = false

    fun allowed(context: Context) = AndroidSettings.canDrawOverlays(context)

    /** Shows or hides the orb to match the setting, the permission and whether the app is open. */
    fun sync(context: Context) {
        val app = context.applicationContext
        val want = Settings(app).floatingOrb && allowed(app) && !appVisible
        if (want && host == null) show(app) else if (!want && host != null) hide(app)
    }

    private fun show(context: Context) {
        val windows = context.getSystemService(WindowManager::class.java)
        val density = context.resources.displayMetrics.density
        val width = (WINDOW_WIDTH_DP * density).roundToInt()
        val height = (WINDOW_HEIGHT_DP * density).roundToInt()
        val settings = Settings(context)
        val screen = context.resources.displayMetrics
        val p = WindowManager.LayoutParams(
            width,
            height,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = settings.orbX.takeIf { it >= 0 } ?: (screen.widthPixels - width)
            y = settings.orbY.takeIf { it >= 0 } ?: (screen.heightPixels * 0.6f).roundToInt()
        }
        val orb = OverlayHost(context)
        orb.open {
            val session = VoiceSession.get(context)
            val state by session.state.collectAsStateWithLifecycle()
            val level by session.level.collectAsStateWithLifecycle()
            val status = when (state.phase) {
                Phase.Off -> if (state.problem != null) "OFFLINE" else "ONLINE"
                Phase.Connecting -> "CONNECTING"
                Phase.Listening -> "LISTENING"
                Phase.Speaking -> "SPEAKING"
            }
            val detail = when {
                state.problem != null -> state.problem ?: ""
                state.phase == Phase.Listening -> "বলুন..."
                state.phase == Phase.Speaking -> "JARVIS বলছে..."
                state.phase == Phase.Connecting -> "লিংক হচ্ছে..."
                else -> "ট্যাপ করে বলুন"
            }
            ShilexTheme {
                Column(
                    Modifier
                        .fillMaxSize()
                        .semantics { contentDescription = "${Branding.ASSISTANT_NAME}: tap to talk, double-tap to type" }
                        .pointerInput(Unit) {
                            detectTapGestures(onTap = { tap(context) }, onDoubleTap = { TypeBox.show(context) })
                        }
                        .pointerInput(Unit) {
                            detectDragGestures(
                                onDragEnd = { settle(context) },
                                onDrag = { change, delta ->
                                    change.consume()
                                    move(context, delta.x.roundToInt(), delta.y.roundToInt())
                                },
                            )
                        },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Top,
                ) {
                    Orb(state.phase, Modifier.size(ORB_DP.dp), level)
                    Box(
                        Modifier
                            .padding(top = 2.dp)
                            .width((WINDOW_WIDTH_DP - 8).dp)
                            .background(Color(0xCC08131A), RoundedCornerShape(10.dp))
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxSize()) {
                            Text(
                                status,
                                color = when (state.phase) {
                                    Phase.Listening -> Color(0xFF00E5FF)
                                    Phase.Speaking -> Color(0xFFFFB300)
                                    Phase.Connecting -> Color(0xFFFFB300)
                                    Phase.Off -> Color(0xFF8FB7C2)
                                },
                                fontSize = 8.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 1.sp,
                            )
                            Text(
                                detail,
                                color = Color(0xFFD7EDF2),
                                fontSize = 8.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
        runCatching { windows.addView(orb.view, p) }
            .onSuccess {
                host = orb
                params = p
                Diag.i("orb: shown")
            }
            .onFailure { Diag.w("orb: couldn't show (${it.javaClass.simpleName})") }
    }

    private fun hide(context: Context) {
        val orb = host ?: return
        runCatching { context.getSystemService(WindowManager::class.java).removeView(orb.view) }
        orb.close()
        host = null
        params = null
        TypeBox.hide(context)
        Diag.i("orb: hidden")
    }

    private fun tap(context: Context) {
        val session = VoiceSession.get(context)
        val micAllowed = context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        when {
            !micAllowed || !session.state.value.hasKey -> openApp(context)
            !session.active -> session.start()
            session.state.value.phase == Phase.Speaking -> session.interrupt("orb")
            else -> session.stop("orb tap")
        }
    }

    private fun move(context: Context, dx: Int, dy: Int) {
        val p = params ?: return
        val screen = context.resources.displayMetrics
        p.x = (p.x + dx).coerceIn(0, screen.widthPixels - p.width)
        p.y = (p.y + dy).coerceIn(0, screen.heightPixels - p.height)
        update(context, p)
    }

    /** Slides to the nearest side and remembers the spot. */
    private fun settle(context: Context) {
        val p = params ?: return
        val width = context.resources.displayMetrics.widthPixels
        p.x = if (p.x + p.width / 2 < width / 2) 0 else width - p.width
        update(context, p)
        Settings(context).apply {
            orbX = p.x
            orbY = p.y
        }
    }

    private fun update(context: Context, p: WindowManager.LayoutParams) {
        val view = host?.view ?: return
        runCatching { context.getSystemService(WindowManager::class.java).updateViewLayout(view, p) }
    }

    /** The app asks for the mic or the key; the orb can't. */
    fun openApp(context: Context) {
        context.startActivity(Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    private const val ORB_DP = 64
    private const val WINDOW_WIDTH_DP = 96
    private const val WINDOW_HEIGHT_DP = 104
}
