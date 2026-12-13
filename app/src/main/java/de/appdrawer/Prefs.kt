package de.appdrawer

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit

/** Small persisted settings, exposed as Compose state. */
class Prefs(context: Context) {
    private val sp = context.getSharedPreferences("drawer", Context.MODE_PRIVATE)

    var favorites by mutableStateOf(sp.getString("fav", "")!!.split('\n').filter { it.isNotEmpty() })
        private set
    var hidden by mutableStateOf(sp.getStringSet("hidden", emptySet())!!.toSet())
        private set
    var renames by mutableStateOf(
        sp.getStringSet("renames", emptySet())!!.mapNotNull {
            val i = it.indexOf('\t'); if (i < 0) null else it.substring(0, i) to it.substring(i + 1)
        }.toMap()
    )
        private set
    var barLeft by mutableStateOf(sp.getBoolean("barLeft", false))
        private set
    var blurDp by mutableStateOf(sp.getInt("blurDp", 24))
        private set

    fun updateBlur(dp: Int) {
        blurDp = dp
        sp.edit { putInt("blurDp", dp) }
    }

    fun toggleFavorite(key: String) {
        favorites = if (key in favorites) favorites - key
                    else (favorites + key).takeLast(MAX_FAVORITES)
        sp.edit { putString("fav", favorites.joinToString("\n")) }
    }

    fun setHidden(key: String, hide: Boolean) {
        hidden = if (hide) hidden + key else hidden - key
        sp.edit { putStringSet("hidden", hidden) }
    }

    fun rename(key: String, name: String?) {
        renames = if (name.isNullOrBlank()) renames - key else renames + (key to name.trim())
        sp.edit { putStringSet("renames", renames.map { "${it.key}\t${it.value}" }.toSet()) }
    }

    fun updateBarLeft(left: Boolean) {
        barLeft = left
        sp.edit { putBoolean("barLeft", left) }
    }

    companion object { const val MAX_FAVORITES = 5 }
}
