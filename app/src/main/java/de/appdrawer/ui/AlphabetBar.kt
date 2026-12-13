package de.appdrawer.ui

import android.view.HapticFeedbackConstants
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.appdrawer.LETTERS

/**
 * Vertical A–Z bar. Reports the letter under the finger and the finger's y position
 * (px, relative to the bar) while dragging. Letters without apps are drawn pale.
 */
@Composable
fun AlphabetBar(
    available: Set<Char>,
    active: Char?,
    onDrag: (letter: Char, y: Float) -> Unit,
    onRelease: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val view = LocalView.current
    val padPx = with(LocalDensity.current) { 8.dp.toPx() }
    val currentAvailable by rememberUpdatedState(available)
    val currentDrag by rememberUpdatedState(onDrag)
    val currentRelease by rememberUpdatedState(onRelease)

    Column(
        modifier = modifier
            .pointerInput(Unit) {
                awaitEachGesture {
                    var last: Char? = null
                    fun handle(y: Float) {
                        val h = (size.height - 2 * padPx).coerceAtLeast(1f)
                        val i = (((y - padPx) / h) * LETTERS.size).toInt().coerceIn(0, LETTERS.lastIndex)
                        val c = LETTERS[i]
                        if (c != last) {
                            last = c
                            // One light tick per letter change, only where apps exist
                            if (c in currentAvailable) view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        }
                        currentDrag(c, y.coerceIn(0f, size.height.toFloat()))
                    }
                    val down = awaitFirstDown()
                    down.consume()
                    handle(down.position.y)
                    while (true) {
                        val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) break
                        change.consume()
                        handle(change.position.y)
                    }
                    currentRelease()
                }
            }
            .padding(vertical = 8.dp),
        verticalArrangement = Arrangement.SpaceBetween,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        LETTERS.forEach { c ->
            val on = c == active
            Text(
                text = c.toString(),
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                color = when {
                    on -> MaterialTheme.colorScheme.primary
                    c in available -> Color.White
                    else -> Color.White.copy(alpha = 0.3f)
                },
                modifier = Modifier.graphicsLayer {
                    val s = if (on) 1.6f else 1f
                    scaleX = s; scaleY = s
                },
            )
        }
    }
}
