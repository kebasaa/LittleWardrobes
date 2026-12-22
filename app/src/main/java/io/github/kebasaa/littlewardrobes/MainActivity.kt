package io.github.kebasaa.littlewardrobes

import android.app.UiModeManager
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.toArgb
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kebasaa.littlewardrobes.notifications.PhotoReminderNotification
import io.github.kebasaa.littlewardrobes.notifications.SizeReminderNotification
import io.github.kebasaa.littlewardrobes.notifications.SizeRequest
import io.github.kebasaa.littlewardrobes.notifications.SyncNotification
import io.github.kebasaa.littlewardrobes.ui.children.AppHome
import io.github.kebasaa.littlewardrobes.ui.common.LocalCanChange
import io.github.kebasaa.littlewardrobes.ui.theme.LittleWardrobesTheme
import io.github.kebasaa.littlewardrobes.ui.theme.ThemeMode
import io.github.kebasaa.littlewardrobes.ui.theme.colorSchemeFor
import io.github.kebasaa.littlewardrobes.ui.theme.systemPrefersDark
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking

/** The single activity: the app shell in the theme the user chose (work_plan.md GEN-09). */
class MainActivity : ComponentActivity() {

    /** The child of a photo reminder that was tapped, until its form is open. */
    private var photoRequest: String? by mutableStateOf(null)

    /** The size of a size reminder that was tapped, until the wardrobe opens for it. */
    private var sizeRequest: SizeRequest? by mutableStateOf(null)

    /** The notification that there is something to review after a sync was tapped, until the review opens. */
    private var reviewRequest: Boolean by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // The intent stays: neither a rotation nor opening the app again from the recent apps is a tap.
        val isFromRecents = intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0
        if (savedInstanceState == null && !isFromRecents) {
            photoRequest = PhotoReminderNotification.childIdOf(intent)
            sizeRequest = SizeReminderNotification.requestOf(intent)
            reviewRequest = SyncNotification.isReview(intent)
        }
        val container = (application as LittleWardrobesApp).container
        val appearanceStore = container.appearanceStore
        // Read the stored theme before the first frame (a few-byte file), so the app never
        // starts in the wrong theme and then flips.
        val initial = runBlocking { appearanceStore.settings.first() }
        applyNightModeToSystem(initial.themeMode)

        setContent {
            val settings by appearanceStore.settings.collectAsStateWithLifecycle(initialValue = initial)
            val canChange by container.access.canChange.collectAsStateWithLifecycle(initialValue = true)
            val darkTheme = settings.themeMode.isDark(systemPrefersDark())

            // System bar icons and the window behind Compose follow the app's theme, not only
            // the system's.
            val background = colorSchemeFor(darkTheme, settings.dynamicColor, this).background.toArgb()
            DisposableEffect(darkTheme, background) {
                enableEdgeToEdge(
                    statusBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { darkTheme },
                    navigationBarStyle = SystemBarStyle.auto(LightScrim, DarkScrim) { darkTheme },
                )
                window.setBackgroundDrawable(ColorDrawable(background))
                onDispose {}
            }
            LaunchedEffect(settings.themeMode) { applyNightModeToSystem(settings.themeMode) }

            LittleWardrobesTheme(themeMode = settings.themeMode, dynamicColor = settings.dynamicColor) {
                CompositionLocalProvider(LocalCanChange provides canChange) {
                    AppHome(
                        photoRequest = photoRequest,
                        onPhotoRequestHandled = { photoRequest = null },
                        sizeRequest = sizeRequest,
                        onSizeRequestHandled = { sizeRequest = null },
                        reviewRequest = reviewRequest,
                        onReviewRequestHandled = { reviewRequest = false },
                    )
                }
            }
        }
    }

    /** A notification was tapped while the app was open. */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        PhotoReminderNotification.childIdOf(intent)?.let { photoRequest = it }
        SizeReminderNotification.requestOf(intent)?.let { sizeRequest = it }
        if (SyncNotification.isReview(intent)) reviewRequest = true
    }

    /**
     * Android 12+: tells the system the app's night mode, so the system splash screen at the
     * next start already matches the chosen theme (work_plan.md B2). Android 8-11 have no such
     * setting; there the starting window follows the system's light/dark until the first frame.
     */
    private fun applyNightModeToSystem(mode: ThemeMode) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val uiModeManager = getSystemService(UiModeManager::class.java) ?: return
            uiModeManager.setApplicationNightMode(
                when (mode) {
                    // AUTO = no override: the app follows the system setting.
                    ThemeMode.SYSTEM -> UiModeManager.MODE_NIGHT_AUTO
                    ThemeMode.LIGHT -> UiModeManager.MODE_NIGHT_NO
                    ThemeMode.DARK -> UiModeManager.MODE_NIGHT_YES
                },
            )
        }
    }

    private companion object {
        // The navigation bar scrims of androidx.activity's default edge-to-edge style.
        val LightScrim = Color.argb(0xe6, 0xFF, 0xFF, 0xFF)
        val DarkScrim = Color.argb(0x80, 0x1b, 0x1b, 0x1b)
    }
}
