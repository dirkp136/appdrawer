package de.appdrawer

import android.content.Intent
import android.content.pm.LauncherApps
import android.net.Uri
import android.os.Bundle
import android.os.UserHandle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.lifecycle.lifecycleScope
import de.appdrawer.ui.DrawerScreen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.function.Consumer

class MainActivity : ComponentActivity() {

    private lateinit var repo: AppRepository
    private lateinit var prefs: Prefs
    private lateinit var launcherApps: LauncherApps

    private val apps = mutableStateOf<List<AppEntry>>(emptyList())
    private val blur = mutableStateOf(true)
    private val session = mutableIntStateOf(0)

    private val blurListener = Consumer<Boolean> { applyBackground(it) }

    private val packageCallback = object : LauncherApps.Callback() {
        override fun onPackageAdded(p: String, u: UserHandle) = reload()
        override fun onPackageRemoved(p: String, u: UserHandle) = reload()
        override fun onPackageChanged(p: String, u: UserHandle) { repo.invalidateIcons(p); reload() }
        override fun onPackagesAvailable(p: Array<out String>, u: UserHandle, r: Boolean) = reload()
        override fun onPackagesUnavailable(p: Array<out String>, u: UserHandle, r: Boolean) = reload()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        repo = AppRepository(this)
        prefs = Prefs(this)
        launcherApps = getSystemService(LauncherApps::class.java)
        launcherApps.registerCallback(packageCallback)

        setContent {
          // New session key after each stop: search and scroll position start fresh
          key(session.intValue) {
            DrawerScreen(
                apps = apps.value,
                prefs = prefs,
                blur = blur.value,
                onLaunch = ::launch,
                onAppInfo = { launcherApps.startAppDetailsActivity(it.component, it.user, null, null) },
                onUninstall = {
                    startActivity(Intent(Intent.ACTION_DELETE, Uri.parse("package:${it.component.packageName}")))
                },
                onRenamed = { reload() },
                onClose = { finish() },
            )
          }
        }
        // Called immediately with the current state, and again whenever the
        // system toggles blur (e.g. battery saver).
        windowManager.addCrossWindowBlurEnabledListener(mainExecutor, blurListener)
        reload()
    }

    override fun onResume() {
        super.onResume()
        reload()
    }

    override fun onStop() {
        super.onStop()
        session.intValue++
    }

    override fun onDestroy() {
        windowManager.removeCrossWindowBlurEnabledListener(blurListener)
        launcherApps.unregisterCallback(packageCallback)
        super.onDestroy()
    }

    /**
     * Blur available: translucent window, system blurs the home screen behind it.
     * Fallback: opaque window that shows only the wallpaper (no home screen icons).
     */
    private fun applyBackground(blurEnabled: Boolean) {
        blur.value = blurEnabled
        if (blurEnabled) {
            setTranslucent(true)
            window.clearFlags(WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER)
            window.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
            window.attributes = window.attributes.apply {
                blurBehindRadius = (40 * resources.displayMetrics.density).toInt()
            }
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
            window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER)
            setTranslucent(false)
        }
    }

    private fun reload() {
        lifecycleScope.launch {
            apps.value = withContext(Dispatchers.Default) { repo.load(prefs.renames) }
        }
    }

    private fun launch(app: AppEntry) {
        launcherApps.startMainActivity(app.component, app.user, null, null)
        finish()
    }
}
