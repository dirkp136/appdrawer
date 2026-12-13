package de.appdrawer

import android.content.ComponentName
import android.os.UserHandle
import androidx.compose.ui.graphics.ImageBitmap
import java.text.Normalizer
import java.util.Locale

/** Letters shown in the bar. '#' collects digits and symbols and sits at the end. */
val LETTERS: List<Char> = ('A'..'Z').toList() + '#'

data class AppEntry(
    val key: String,          // component + user serial, stable across restarts
    val label: String,        // label shown (custom name if renamed)
    val letter: Char,
    val component: ComponentName,
    val user: UserHandle,
    val icon: ImageBitmap,
)

/** Strips diacritics so Ä/Ö/Ü sort and match like A/O/U (DIN 5007-1). */
fun fold(s: String): String =
    Normalizer.normalize(s, Normalizer.Form.NFD)
        .replace(Regex("\\p{Mn}+"), "")
        .lowercase(Locale.GERMAN)

fun letterOf(label: String): Char {
    val c = fold(label.trim()).firstOrNull()?.uppercaseChar() ?: return '#'
    return if (c in 'A'..'Z') c else '#'
}
