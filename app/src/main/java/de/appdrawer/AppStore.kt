package de.appdrawer

import android.content.ComponentName
import android.content.Context
import android.content.pm.LauncherApps
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.UserManager
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File
import java.text.Collator
import java.util.Locale

/**
 * Process-wide app list with a disk cache, so the drawer opens instantly:
 * 1. cached list (labels) is read synchronously on first open,
 * 2. cached icons are decoded in the background and appear one by one,
 * 3. the live list from LauncherApps replaces the cache; only new or updated
 *    apps need their icon rendered again.
 */
object AppStore {
    val apps = mutableStateOf<List<AppEntry>>(emptyList())
    val icons = mutableStateMapOf<String, ImageBitmap>()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val refreshLock = Mutex()
    private var cacheRead = false

    private fun listFile(ctx: Context) = File(ctx.filesDir, "apps.tsv")
    private fun iconDir(ctx: Context) = File(ctx.cacheDir, "icons").apply { mkdirs() }
    private fun iconFile(ctx: Context, key: String, version: Long) =
        File(iconDir(ctx), "${Integer.toHexString(key.hashCode())}_$version.png")

    /** Cache line: key, label, component, user serial, package version stamp. */
    private data class Cached(val entry: AppEntry, val version: Long)

    private var versions = emptyMap<String, Long>()

    /** Fast: reads the small list file on the calling thread. Icons follow asynchronously. */
    fun readCache(ctx: Context) {
        if (cacheRead) return
        cacheRead = true
        val f = listFile(ctx)
        if (!f.exists()) return
        val um = ctx.getSystemService(UserManager::class.java)
        val cached = runCatching {
            f.readLines().mapNotNull { line ->
                val p = line.split('\t')
                if (p.size < 5) return@mapNotNull null
                val user = um.getUserForSerialNumber(p[3].toLong()) ?: return@mapNotNull null
                val cn = ComponentName.unflattenFromString(p[2]) ?: return@mapNotNull null
                Cached(AppEntry(p[0], p[1], letterOf(p[1]), cn, user), p[4].toLong())
            }
        }.getOrDefault(emptyList())
        if (apps.value.isEmpty()) apps.value = cached.map { it.entry }
        versions = cached.associate { it.entry.key to it.version }
        scope.launch {
            for (c in cached) {
                if (c.entry.key in icons) continue
                val file = iconFile(ctx, c.entry.key, c.version)
                if (file.exists()) BitmapFactory.decodeFile(file.path)?.let { icons[c.entry.key] = it.asImageBitmap() }
            }
        }
    }

    fun refresh(ctx: Context, renames: Map<String, String>) {
        scope.launch {
            refreshLock.withLock { doRefresh(ctx.applicationContext, renames) }
        }
    }

    fun invalidate(packageName: String) {
        icons.keys.filter { it.startsWith("$packageName/") }.forEach { icons.remove(it) }
    }

    private fun doRefresh(ctx: Context, renames: Map<String, String>) {
        val la = ctx.getSystemService(LauncherApps::class.java)
        val um = ctx.getSystemService(UserManager::class.java)
        val pm = ctx.packageManager
        val collator = Collator.getInstance(Locale.GERMAN).apply { strength = Collator.SECONDARY }

        val infos = mutableListOf<Pair<Cached, android.content.pm.LauncherActivityInfo>>()
        for (user in la.profiles) {
            val serial = um.getSerialNumberForUser(user)
            for (info in la.getActivityList(null, user)) {
                val pkg = info.componentName.packageName
                if (pkg == ctx.packageName) continue
                val key = "${info.componentName.flattenToShortString()}#$serial"
                val label = renames[key] ?: info.label.toString()
                val version = runCatching { pm.getPackageInfo(pkg, 0).lastUpdateTime }
                    .getOrDefault(info.firstInstallTime)
                infos += Cached(AppEntry(key, label, letterOf(label), info.componentName, user), version) to info
            }
        }
        val sorted = infos.sortedWith(
            compareBy<Pair<Cached, *>> { LETTERS.indexOf(it.first.entry.letter) }
                .thenComparator { a, b -> collator.compare(a.first.entry.label, b.first.entry.label) }
        )
        apps.value = sorted.map { it.first.entry }

        // Persist the list for the next cold start
        listFile(ctx).writeText(sorted.joinToString("\n") { (c, _) ->
            val e = c.entry
            listOf(e.key, e.label.replace('\t', ' ').replace('\n', ' '), e.component.flattenToString(),
                um.getSerialNumberForUser(e.user), c.version).joinToString("\t")
        })

        // Render only missing or outdated icons
        val px = (48 * ctx.resources.displayMetrics.density).toInt()
        for ((c, info) in sorted) {
            val key = c.entry.key
            val file = iconFile(ctx, key, c.version)
            if (key in icons && versions[key] == c.version && file.exists()) continue
            val bmp = if (file.exists()) BitmapFactory.decodeFile(file.path)
                      else info.getBadgedIcon(0).toBitmap(px, px).also { b ->
                          runCatching { file.outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) } }
                      }
            if (bmp != null) icons[key] = bmp.asImageBitmap()
        }
        versions = sorted.associate { it.first.entry.key to it.first.version }

        // Drop icon files of removed or updated apps
        val keep = sorted.map { iconFile(ctx, it.first.entry.key, it.first.version).name }.toSet()
        iconDir(ctx).listFiles()?.forEach { if (it.name !in keep) it.delete() }
    }
}
