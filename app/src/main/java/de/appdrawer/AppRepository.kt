package de.appdrawer

import android.content.Context
import android.content.pm.LauncherApps
import android.os.UserManager
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import java.text.Collator
import java.util.Locale

/** Reads launchable apps of all profiles this app may see, via LauncherApps. */
class AppRepository(private val context: Context) {
    private val launcherApps = context.getSystemService(LauncherApps::class.java)
    private val userManager = context.getSystemService(UserManager::class.java)
    private val iconPx = (48 * context.resources.displayMetrics.density).toInt()
    private val iconCache = HashMap<String, androidx.compose.ui.graphics.ImageBitmap>()

    /** Blocking; call from a background dispatcher. */
    @Synchronized
    fun load(renames: Map<String, String>): List<AppEntry> {
        val collator = Collator.getInstance(Locale.GERMAN).apply { strength = Collator.SECONDARY }
        val result = mutableListOf<AppEntry>()
        for (user in launcherApps.profiles) {
            val serial = userManager.getSerialNumberForUser(user)
            for (info in launcherApps.getActivityList(null, user)) {
                if (info.componentName.packageName == context.packageName) continue
                val key = "${info.componentName.flattenToShortString()}#$serial"
                val label = renames[key] ?: info.label.toString()
                val icon = iconCache.getOrPut(key) {
                    info.getBadgedIcon(0).toBitmap(iconPx, iconPx).asImageBitmap()
                }
                result += AppEntry(key, label, letterOf(label), info.componentName, user, icon)
            }
        }
        return result.sortedWith(
            compareBy<AppEntry> { LETTERS.indexOf(it.letter) }
                .thenComparator { a, b -> collator.compare(a.label, b.label) }
        )
    }

    fun invalidateIcons(packageName: String) {
        iconCache.keys.removeAll { it.startsWith("$packageName/") }
    }
}
