package de.appdrawer

import android.content.Intent
import android.content.pm.LauncherApps
import android.net.Uri
import android.os.Bundle
import android.os.UserHandle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.lifecycle.lifecycleScope
import de.appdrawer.ui.DrawerScreen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {

    private lateinit var prefs: Prefs
    private lateinit var launcherApps: LauncherApps

    private val session = mutableIntStateOf(0)

    private val packageCallback = object : LauncherApps.Callback() {
        override fun onPackageAdded(p: String, u: UserHandle) = reload()
        override fun onPackageRemoved(p: String, u: UserHandle) = reload()
        override fun onPackageChanged(p: String, u: UserHandle) { AppStore.invalidate(p); reload() }
        override fun onPackagesAvailable(p: Array<out String>, u: UserHandle, r: Boolean) = reload()
        override fun onPackagesUnavailable(p: Array<out String>, u: UserHandle, r: Boolean) = reload()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        prefs = Prefs(this)
        AppStore.readCache(this)  // cached list shows in the first frame
        launcherApps = getSystemService(LauncherApps::class.java)
        launcherApps.registerCallback(packageCallback)

        setContent {
            // New session key after each stop: search and scroll position start fresh
            key(session.intValue) {
                DrawerScreen(
                    apps = AppStore.apps.value,
                    prefs = prefs,
                    background = background.value,
                    canReadWallpaper = Background.canReadWallpaper(),
                    hasPickedImage = Background.hasPicked(this),
                    onLaunch = ::launch,
                    onAppInfo = { launcherApps.startAppDetailsActivity(it.component, it.user, null, null) },
                    onUninstall = {
                        startActivity(Intent(Intent.ACTION_DELETE, Uri.parse("package:${it.component.packageName}")))
                    },
                    onRenamed = { reload() },
                    onPickedImage = { uri -> updateBackground { Background.savePicked(this, uri) } },
                    onResetImage = { updateBackground { Background.clearPicked(this) } },
                    onRequestWallpaperAccess = {
                        startActivity(
                            Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:$packageName"))
                        )
                    },
                    onClose = { finish() },
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        reload()
        // Decode the background once per process, or when wallpaper access was just granted
        if (background.value == null && (Background.hasPicked(this) || Background.canReadWallpaper())) updateBackground {}
    }

    override fun onStop() {
        super.onStop()
        session.intValue++
    }

    override fun onDestroy() {
        launcherApps.unregisterCallback(packageCallback)
        super.onDestroy()
    }

    private fun reload() = AppStore.refresh(this, prefs.renames)

    private fun updateBackground(change: () -> Unit) {
        lifecycleScope.launch {
            background.value = withContext(Dispatchers.IO) {
                runCatching { change(); Background.load(this@MainActivity)?.asImageBitmap() }.getOrNull()
            }
        }
    }

    companion object {
        // Survives activity recreation; the process usually stays alive between opens
        private val background = mutableStateOf<ImageBitmap?>(null)
    }

    private fun launch(app: AppEntry) {
        launcherApps.startMainActivity(app.component, app.user, null, null)
        finish()
    }
}
