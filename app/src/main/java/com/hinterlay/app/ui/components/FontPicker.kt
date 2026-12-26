package com.hinterlay.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hinterlay.app.editor.FontCategory
import com.hinterlay.app.cloud.privatePhoto
import com.hinterlay.app.editor.FontChoice
import com.hinterlay.app.render.Compositor

/**
 * The one font picker used everywhere (photo text, video text, depth clock), so fonts look and behave the same in every
 * screen. Each tile shows [sample] (the user's own words, or the clock's time) in that font, so you see the real result
 * before you tap. Chips filter by group; "Trending" shows the newest popular fonts.
 */
@Composable
fun FontPicker(selected: FontChoice, sample: String, onPick: (FontChoice) -> Unit, modifier: Modifier = Modifier) {
    // null = All, "" = Trending, else a FontCategory name (a String, so it survives rotation).
    var group by rememberSaveable { mutableStateOf<String?>(null) }
    val shown = remember(group) {
        FontChoice.picker.filter { f ->
            when (group) {
                null -> true
                "" -> f.trending
                else -> f.category.name == group
            }
        }
    }
    val words = remember(sample) {
        sample.lineSequence().firstOrNull { it.isNotBlank() }?.trim()?.let { if (it.length > 18) it.take(17) + "…" else it }
    }
    val list = rememberLazyListState()
    // Open on the font in use, and keep it in view when the group changes.
    LaunchedEffect(shown) { shown.indexOf(selected).takeIf { it >= 0 }?.let { list.scrollToItem((it - 1).coerceAtLeast(0)) } }

    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Chip(selected = group == null, onClick = { group = null }, label = { Text("All") })
            Chip(selected = group == "", onClick = { group = "" }, label = { Text("Trending") })
            FontCategory.entries.forEach { c -> Chip(selected = group == c.name, onClick = { group = c.name }, label = { Text(c.label) }) }
        }
        LazyRow(state = list, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(shown, key = { it.name }) { font -> FontTile(font, words ?: font.label, font == selected) { onPick(font) } }
        }
    }
}

@Composable
private fun FontTile(font: FontChoice, words: String, selected: Boolean, onClick: () -> Unit) {
    val family = remember(font) { FontFamily(Compositor.typeface(font, 700, false)) }
    val ink = MaterialTheme.colorScheme.onSurface
    Surface(
        onClick = onClick,
        shape = MaterialTheme.shapes.medium,
        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
        border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.size(width = 136.dp, height = 74.dp),
    ) {
        Column(Modifier.padding(horizontal = 8.dp, vertical = 6.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            // The user's own words in this font, shrunk to fit the tile so long text still shows whole.
            BasicText(
                words, maxLines = 1, softWrap = false, overflow = TextOverflow.Clip,
                style = TextStyle(fontFamily = family, color = ink),
                autoSize = TextAutoSize.StepBased(minFontSize = 10.sp, maxFontSize = 24.sp, stepSize = 1.sp),
                modifier = Modifier.weight(1f, fill = false).privatePhoto(), // the user's own words: hidden from Clarity
            )
            Text(font.label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        }
    }
}
