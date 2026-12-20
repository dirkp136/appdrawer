package de.appdrawer.ui

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.appdrawer.AppEntry
import de.appdrawer.AppStore
import androidx.compose.ui.unit.Dp
import de.appdrawer.Prefs
import de.appdrawer.fold
import kotlinx.coroutines.launch

private sealed interface Row_ { val id: String }
private data class Header(val letter: Char) : Row_ { override val id = "h$letter" }
private data class Item(val app: AppEntry) : Row_ { override val id = app.key }

private val Accent = Color(0xFF8FC9E6)
private val Ink = Color.White
private val Faint = Color.White.copy(alpha = 0.15f)

@Composable
fun DrawerScreen(
    apps: List<AppEntry>,
    prefs: Prefs,
    background: ImageBitmap?,
    canReadWallpaper: Boolean,
    hasPickedImage: Boolean,
    onLaunch: (AppEntry) -> Unit,
    onAppInfo: (AppEntry) -> Unit,
    canPinToHome: (AppEntry) -> Boolean,
    onPinToHome: (AppEntry) -> Unit,
    onUninstall: (AppEntry) -> Unit,
    onRenamed: () -> Unit,
    onPickedImage: (Uri) -> Unit,
    onResetImage: () -> Unit,
    onRequestWallpaperAccess: () -> Unit,
    onClose: () -> Unit,
) {
    BackHandler(onBack = onClose)

    var query by rememberSaveable { mutableStateOf("") }
    var active by remember { mutableStateOf<Char?>(null) }
    var fingerY by remember { mutableFloatStateOf(0f) }
    // While dragging only this letter's apps are shown; on release the full list returns
    var group by remember { mutableStateOf<Char?>(null) }
    var jump by remember { mutableStateOf<Pair<Char, Int>?>(null) }
    var menuFor by remember { mutableStateOf<AppEntry?>(null) }
    var renameFor by remember { mutableStateOf<AppEntry?>(null) }
    var settings by remember { mutableStateOf(false) }

    val visible = remember(apps, prefs.hidden, query) {
        val q = fold(query.trim())
        apps.filter { it.key !in prefs.hidden && (q.isEmpty() || fold(it.label).contains(q)) }
    }
    val rows = remember(visible) {
        buildList<Row_> {
            var last: Char? = null
            for (a in visible) {
                if (a.letter != last) { add(Header(a.letter)); last = a.letter }
                add(Item(a))
            }
        }
    }
    val headerIndex = remember(rows) {
        rows.withIndex().filter { it.value is Header }.associate { (it.value as Header).letter to it.index }
    }
    val shownRows = remember(rows, headerIndex, group) {
        val start = group?.let { headerIndex[it] } ?: return@remember rows
        val end = rows.withIndex().firstOrNull { it.index > start && it.value is Header }?.index ?: rows.size
        rows.subList(start, end)
    }
    val favApps = remember(apps, prefs.favorites) {
        prefs.favorites.mapNotNull { k -> apps.firstOrNull { it.key == k } }
    }

    val listState = rememberLazyListState()
    val gridState = rememberLazyGridState()
    // While dragging: the single group starts at the top
    LaunchedEffect(group) {
        if (group == null) return@LaunchedEffect
        launch { listState.scrollToItem(0) }
        launch { gridState.scrollToItem(0) }
    }
    // After release: full list, positioned at the last letter
    LaunchedEffect(jump, headerIndex) {
        val idx = jump?.first?.let { headerIndex[it] } ?: return@LaunchedEffect
        // Only the visible one is attached; the other would wait for its first layout
        launch { listState.scrollToItem(idx) }
        launch { gridState.scrollToItem(idx) }
    }

    // Lighter scrim when the background is blurred, darker on the sharp wallpaper
    val scrim = if (background != null && prefs.blurDp > 0) Color(0x590E121C) else Color(0x990E121C)
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) onPickedImage(uri)
    }

    MaterialTheme(colorScheme = darkColorScheme(primary = Accent)) {
        Box(Modifier.fillMaxSize()) {
            background?.let {
                Image(
                    it, null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize().blur(prefs.blurDp.dp, BlurredEdgeTreatment.Rectangle),
                )
            }
            Box(Modifier.fillMaxSize().background(scrim))
            BoxWithConstraints(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
                // Unfolded Fold screen (and landscape) gets an icon grid instead of a list
                val expanded = maxWidth >= 600.dp
                val barWidth = 36.dp
                val barLeft = prefs.barLeft

                Column(Modifier.fillMaxSize()) {
                    if (favApps.isNotEmpty() && query.isEmpty()) {
                        Favorites(favApps, expanded, onLaunch) { menuFor = it }
                        HorizontalDivider(color = Faint)
                    }
                    Box(Modifier.weight(1f).fillMaxWidth()) {
                        val pad = if (barLeft) PaddingValues(start = barWidth, bottom = 8.dp)
                                  else PaddingValues(end = barWidth, bottom = 8.dp)

                        if (rows.isEmpty()) {
                            Text(
                                if (query.isEmpty()) "" else "Keine App gefunden.",
                                color = Ink.copy(alpha = 0.6f),
                                modifier = Modifier.padding(24.dp),
                            )
                        } else if (expanded) {
                            LazyVerticalGrid(
                                columns = GridCells.Adaptive(104.dp),
                                state = gridState,
                                contentPadding = pad,
                                modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
                            ) {
                                items(shownRows.size, key = { shownRows[it].id },
                                    span = { GridItemSpan(if (shownRows[it] is Header) maxLineSpan else 1) }) { i ->
                                    when (val r = shownRows[i]) {
                                        is Header -> GroupHeader(r.letter)
                                        is Item -> AppTile(r.app, false, { onLaunch(r.app) }, { menuFor = r.app })
                                    }
                                }
                            }
                        } else {
                            LazyColumn(state = listState, contentPadding = pad, modifier = Modifier.fillMaxSize()) {
                                items(shownRows.size, key = { shownRows[it].id }) { i ->
                                    when (val r = shownRows[i]) {
                                        is Header -> GroupHeader(r.letter)
                                        is Item -> AppRow(r.app, false, { onLaunch(r.app) }, { menuFor = r.app })
                                    }
                                }
                            }
                        }

                        AlphabetBar(
                            available = headerIndex.keys,
                            active = active,
                            fingerY = fingerY,
                            barLeft = barLeft,
                            onDrag = { c, y ->
                                active = c; fingerY = y
                                if (c in headerIndex) group = c
                            },
                            onRelease = {
                                group?.let { jump = it to (jump?.second ?: 0) + 1 }
                                group = null; active = null
                            },
                            modifier = Modifier
                                .align(if (barLeft) Alignment.CenterStart else Alignment.CenterEnd)
                                .fillMaxHeight()
                                .width(barWidth),
                        )

                        active?.let { c ->
                            Bubble(
                                letter = c,
                                enabled = c in headerIndex,
                                y = fingerY,
                                modifier = Modifier
                                    .align(if (barLeft) Alignment.TopStart else Alignment.TopEnd)
                                    // Clear of the wave, which bulges up to 56dp into the screen
                                    .padding(start = if (barLeft) barWidth + 72.dp else 0.dp,
                                             end = if (barLeft) 0.dp else barWidth + 72.dp),
                            )
                        }
                    }
                    SearchRow(
                        query = query,
                        onQuery = { query = it },
                        onGo = { visible.singleOrNull()?.let(onLaunch) },
                        onSettings = { settings = true },
                        modifier = if (expanded) Modifier.align(Alignment.CenterHorizontally).widthIn(max = 560.dp) else Modifier,
                    )
                }
            }
        }

        menuFor?.let { app ->
            AppMenu(
                app = app,
                isFavorite = app.key in prefs.favorites,
                onDismiss = { menuFor = null },
                onFavorite = { prefs.toggleFavorite(app.key); menuFor = null },
                onRename = { renameFor = app; menuFor = null },
                onHide = { prefs.setHidden(app.key, true); menuFor = null },
                onInfo = { onAppInfo(app); menuFor = null },
                onPinToHome = if (canPinToHome(app)) ({ onPinToHome(app); menuFor = null }) else null,
                onUninstall = { onUninstall(app); menuFor = null },
            )
        }
        renameFor?.let { app ->
            RenameDialog(app, onDismiss = { renameFor = null }) { name ->
                prefs.rename(app.key, name); renameFor = null; onRenamed()
            }
        }
        if (settings) {
            SettingsDialog(
                prefs = prefs,
                hiddenApps = apps.filter { it.key in prefs.hidden },
                hasBackground = background != null,
                canReadWallpaper = canReadWallpaper,
                hasPickedImage = hasPickedImage,
                onPick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                onReset = onResetImage,
                onRequestWallpaperAccess = onRequestWallpaperAccess,
            ) { settings = false }
        }
    }
}

@Composable
private fun GroupHeader(letter: Char) {
    Text(
        letter.toString(),
        color = Accent,
        fontSize = 13.sp,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(start = 20.dp, top = 14.dp, bottom = 2.dp),
    )
}

@Composable
private fun dimAlpha(dim: Boolean): Float =
    animateFloatAsState(if (dim) 0.25f else 1f, label = "dim").value

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AppRow(app: AppEntry, dim: Boolean, onClick: () -> Unit, onLongClick: () -> Unit) {
    val a = dimAlpha(dim)
    Row(
        Modifier
            .fillMaxWidth()
            .graphicsLayer { alpha = a }
            .padding(horizontal = 4.dp)
            .clip(RoundedCornerShape(12.dp))
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .heightIn(min = 52.dp)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AppIcon(app, 40.dp)
        Spacer(Modifier.width(14.dp))
        Text(app.label, color = Ink, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AppTile(app: AppEntry, dim: Boolean, onClick: () -> Unit, onLongClick: () -> Unit) {
    val a = dimAlpha(dim)
    Column(
        Modifier
            .graphicsLayer { alpha = a }
            .padding(4.dp)
            .clip(RoundedCornerShape(16.dp))
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(vertical = 10.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        AppIcon(app, 56.dp)
        Spacer(Modifier.size(6.dp))
        Text(
            app.label, color = Ink, fontSize = 13.sp, maxLines = 2, textAlign = TextAlign.Center,
            overflow = TextOverflow.Ellipsis, lineHeight = 16.sp,
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Favorites(apps: List<AppEntry>, expanded: Boolean, onLaunch: (AppEntry) -> Unit, onLongClick: (AppEntry) -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalArrangement = if (expanded) Arrangement.spacedBy(32.dp, Alignment.CenterHorizontally)
                                else Arrangement.SpaceEvenly,
    ) {
        apps.forEach { app ->
            Column(
                Modifier
                    .clip(RoundedCornerShape(16.dp))
                    .combinedClickable(onClick = { onLaunch(app) }, onLongClick = { onLongClick(app) })
                    .padding(6.dp)
                    .width(64.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                AppIcon(app, 52.dp)
                Text(app.label, color = Ink, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun Bubble(letter: Char, enabled: Boolean, y: Float, modifier: Modifier) {
    val half = with(LocalDensity.current) { 42.dp.toPx() }
    Box(
        modifier
            .offset { IntOffset(0, (y - half).toInt().coerceAtLeast(0)) }
            .size(84.dp)
            .clip(CircleShape)
            .background(if (enabled) Color.White else Color.White.copy(alpha = 0.5f)),
        contentAlignment = Alignment.Center,
    ) {
        Text(letter.toString(), color = Color(0xFF16324A), fontSize = 44.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun SearchRow(
    query: String,
    onQuery: (String) -> Unit,
    onGo: () -> Unit,
    onSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
        TextField(
            value = query,
            onValueChange = onQuery,
            singleLine = true,
            placeholder = { Text("Apps suchen") },
            leadingIcon = { Icon(Icons.Default.Search, null) },
            trailingIcon = {
                if (query.isNotEmpty()) IconButton(onClick = { onQuery("") }) { Icon(Icons.Default.Clear, "Leeren") }
            },
            // Enter starts the app if exactly one matches
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
            keyboardActions = KeyboardActions(onGo = { onGo() }),
            shape = RoundedCornerShape(28.dp),
            colors = TextFieldDefaults.colors(
                focusedContainerColor = Color.White.copy(alpha = 0.16f),
                unfocusedContainerColor = Color.White.copy(alpha = 0.12f),
                focusedIndicatorColor = Color.Transparent,
                unfocusedIndicatorColor = Color.Transparent,
                focusedTextColor = Ink,
                unfocusedTextColor = Ink,
                focusedPlaceholderColor = Ink.copy(alpha = 0.7f),
                unfocusedPlaceholderColor = Ink.copy(alpha = 0.7f),
                focusedLeadingIconColor = Ink.copy(alpha = 0.8f),
                unfocusedLeadingIconColor = Ink.copy(alpha = 0.8f),
                focusedTrailingIconColor = Ink,
                unfocusedTrailingIconColor = Ink,
                cursorColor = Accent,
            ),
            modifier = Modifier.weight(1f),
        )
        IconButton(onClick = onSettings) { Icon(Icons.Default.Settings, "Einstellungen", tint = Ink.copy(alpha = 0.8f)) }
    }
}

@Composable
private fun AppMenu(
    app: AppEntry,
    isFavorite: Boolean,
    onDismiss: () -> Unit,
    onFavorite: () -> Unit,
    onRename: () -> Unit,
    onHide: () -> Unit,
    onInfo: () -> Unit,
    onPinToHome: (() -> Unit)?,
    onUninstall: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { AppIcon(app, 48.dp) },
        title = { Text(app.label) },
        text = {
            Column {
                MenuEntry(if (isFavorite) "Aus Favoriten entfernen" else "Zu Favoriten", onFavorite)
                MenuEntry("Umbenennen", onRename)
                MenuEntry("Ausblenden", onHide)
                onPinToHome?.let { MenuEntry("Zum Startbildschirm hinzufügen", it) }
                MenuEntry("App-Info", onInfo)
                MenuEntry("Deinstallieren", onUninstall)
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Schließen") } },
    )
}

@Composable
private fun MenuEntry(text: String, onClick: () -> Unit) {
    TextButton(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Text(text, modifier = Modifier.fillMaxWidth(), fontSize = 16.sp)
    }
}

@Composable
private fun RenameDialog(app: AppEntry, onDismiss: () -> Unit, onSave: (String?) -> Unit) {
    var text by remember { mutableStateOf(app.label) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Umbenennen") },
        text = { OutlinedTextField(text, { text = it }, singleLine = true) },
        confirmButton = { TextButton(onClick = { onSave(text) }) { Text("Speichern") } },
        dismissButton = { TextButton(onClick = { onSave(null) }) { Text("Original") } },
    )
}

@Composable
private fun SettingsDialog(
    prefs: Prefs,
    hiddenApps: List<AppEntry>,
    hasBackground: Boolean,
    canReadWallpaper: Boolean,
    hasPickedImage: Boolean,
    onPick: () -> Unit,
    onReset: () -> Unit,
    onRequestWallpaperAccess: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Einstellungen") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Text("Leiste links", modifier = Modifier.weight(1f))
                    Switch(checked = prefs.barLeft, onCheckedChange = prefs::updateBarLeft)
                }
                Spacer(Modifier.size(16.dp))
                Text("Hintergrund", fontWeight = FontWeight.SemiBold)
                if (!canReadWallpaper && !hasPickedImage) {
                    Text(
                        "Zum Weichzeichnen braucht die App eine Kopie des Hintergrundbilds. " +
                            "Android gibt sie nur mit Zugriff auf alle Dateien heraus. Alternativ ein Bild wählen.",
                        fontSize = 14.sp,
                    )
                    TextButton(onClick = onRequestWallpaperAccess) { Text("Hintergrundbild übernehmen") }
                }
                Row {
                    TextButton(onClick = onPick) { Text("Bild wählen") }
                    if (hasPickedImage) TextButton(onClick = onReset) { Text("Eigenes Bild entfernen") }
                }
                if (hasBackground) {
                    Text("Unschärfe", fontSize = 14.sp)
                    Slider(
                        value = prefs.blurDp.toFloat(),
                        onValueChange = { prefs.updateBlur(it.toInt()) },
                        valueRange = 0f..60f,
                    )
                }
                if (hiddenApps.isNotEmpty()) {
                    Spacer(Modifier.size(16.dp))
                    Text("Ausgeblendete Apps", fontWeight = FontWeight.SemiBold)
                    hiddenApps.forEach { app ->
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                            Text(app.label, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            TextButton(onClick = { prefs.setHidden(app.key, false) }) { Text("Einblenden") }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Fertig") } },
    )
}

/** Icon from the store, or a faint placeholder while it is still loading. */
@Composable
private fun AppIcon(app: AppEntry, size: Dp) {
    val icon = AppStore.icons[app.key]
    if (icon != null) Image(icon, null, Modifier.size(size))
    else Box(Modifier.size(size).clip(RoundedCornerShape(size / 3)).background(Color.White.copy(alpha = 0.1f)))
}
