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

    private lateinit var repo: AppRepository
    private lateinit var prefs: Prefs
    private lateinit var launcherApps: LauncherApps

    private val apps = mutableStateOf<List<AppEntry>>(emptyList())
    private val background = mutableStateOf<ImageBitmap?>(null)
    private val session = mutableIntStateOf(0)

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
        reload()
    }

    override fun onResume() {
        super.onResume()
        reload()
        updateBackground {}  // picks up a newly granted wallpaper access
    }

    override fun onStop() {
        super.onStop()
        session.intValue++
    }

    override fun onDestroy() {
        launcherApps.unregisterCallback(packageCallback)
        super.onDestroy()
    }

    private fun reload() {
        lifecycleScope.launch {
            apps.value = withContext(Dispatchers.Default) { repo.load(prefs.renames) }
        }
    }

    private fun updateBackground(change: () -> Unit) {
        lifecycleScope.launch {
            background.value = withContext(Dispatchers.IO) {
                runCatching { change(); Background.load(this@MainActivity)?.asImageBitmap() }.getOrNull()
            }
        }
    }

    private fun launch(app: AppEntry) {
        launcherApps.startMainActivity(app.component, app.user, null, null)
        finish()
    }
}
