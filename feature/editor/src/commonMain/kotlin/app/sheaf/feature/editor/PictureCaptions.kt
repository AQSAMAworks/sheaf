// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.editor

import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.sheaf.core.designsystem.SheafSheet
import app.sheaf.core.designsystem.SheafTheme
import app.sheaf.core.designsystem.motion.squish
import app.sheaf.core.designsystem.step
import app.sheaf.core.model.BlockId
import app.sheaf.core.model.BlockKind
import app.sheaf.core.model.CaptionLook
import app.sheaf.core.model.CaptionPlace
import app.sheaf.core.model.CaptionStyle
import app.sheaf.core.model.InkColor
import coil3.compose.AsyncImage

/** The letters of a caption's three sizes: under a picture, and on it, where they are read against it. */
internal val CaptionSizes = listOf(12f, 16f, 22f)
internal val CaptionSizesOn = listOf(14f, 19f, 27f)

/**
 * The colour a caption is written in on a picture, where white is white and black black whatever the theme; the others take
 * their lighter tones, which more pictures leave readable.
 */
internal fun CaptionStyle.colorOn(): Color = when (color) {
    InkColor.Ink -> Color.Black
    InkColor.Paper -> Color.White
    else -> Color(Ink.argb(color, darkPaper = true))
}

/** What sets letters of this colour off: dark round light ones, light round dark ones. */
internal val Color.against: Color get() = if (luminance() > .4f) Color.Black else Color.White

/**
 * A picture's caption in the [look][CaptionLook] it was given. [onPicture] its colours are those of the picture, elsewhere
 * those of the note's page.
 */
@Composable
internal fun CaptionWords(text: String, look: CaptionStyle, modifier: Modifier = Modifier, onPicture: Boolean = false, centred: Boolean = true, most: Float = Float.MAX_VALUE, maxLines: Int = Int.MAX_VALUE) {
    val colors = MaterialTheme.colorScheme
    val dark = SheafTheme.extras.paper.luminance() < .4f
    val ink = when {
        onPicture -> look.colorOn()
        look.color == InkColor.Ink && look.look != CaptionLook.Band && look.size == 0 -> colors.onSurfaceVariant
        look.color == InkColor.Ink -> colors.onSurface
        look.color == InkColor.Paper -> if (look.look == CaptionLook.Plain) colors.onSurfaceVariant else SheafTheme.extras.paper
        else -> Color(Ink.argb(look.color, dark))
    }
    val size = minOf((if (onPicture) CaptionSizesOn else CaptionSizes)[look.size.coerceIn(0, 2)], most).sp
    val style = MaterialTheme.typography.bodyMedium.let {
        it.copy(
            fontSize = size,
            lineHeight = size * 1.35f,
            fontWeight = if (look.size == 2) FontWeight.Bold else if (onPicture || look.size == 1) FontWeight.SemiBold else it.fontWeight,
            textAlign = if (centred) TextAlign.Center else TextAlign.Start,
            textDirection = directionOf(text) ?: it.textDirection,
        )
    }
    val radius = with(LocalDensity.current) { 1.dp.toPx() }
    @Composable
    fun words(style: TextStyle, color: Color, place: Modifier = Modifier) = Text(text, style = style, color = color, maxLines = maxLines, overflow = TextOverflow.Ellipsis, modifier = place)
    when (look.look) {
        CaptionLook.Plain -> words(style, ink, modifier)
        CaptionLook.Shadow -> words(style.copy(shadow = Shadow(ink.against.copy(alpha = .7f), Offset(0f, 1.5f * radius), 5 * radius)), ink, modifier)
        CaptionLook.Halo -> Box(modifier) {
            // One glow is too faint to read by over a busy picture.
            val glow = style.copy(shadow = Shadow(ink.against.copy(alpha = .85f), Offset.Zero, 9 * radius))
            words(glow, ink, Modifier.clearAndSetSemantics { })
            words(glow, ink, Modifier.clearAndSetSemantics { })
            words(style.copy(shadow = Shadow(ink.against.copy(alpha = .6f), Offset.Zero, 3 * radius)), ink)
        }
        CaptionLook.Band -> Box(modifier.clip(RoundedCornerShape(8.dp)).background(ink.copy(alpha = if (onPicture) .88f else 1f)).padding(horizontal = 10.dp, vertical = 4.dp)) {
            words(style, ink.against)
        }
    }
}

/** A caption written on its picture. One that has its place under the picture lies along its foot, where there is no room under it. */
@Composable
internal fun CaptionOver(text: String, style: CaptionStyle, modifier: Modifier = Modifier) {
    if (!style.place.isOnPicture && style.look == CaptionLook.Plain) {
        Box(modifier, contentAlignment = Alignment.BottomStart) {
            Text(
                text,
                style = MaterialTheme.typography.labelMedium.copy(textDirection = directionOf(text) ?: MaterialTheme.typography.labelMedium.textDirection),
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = .62f))))
                    .padding(start = 10.dp, end = 10.dp, top = 20.dp, bottom = 8.dp),
            )
        }
        return
    }
    BoxWithConstraints(modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
        val place = when (style.place) {
            CaptionPlace.Top, CaptionPlace.Above -> Alignment.TopCenter
            CaptionPlace.Middle -> Alignment.Center
            else -> Alignment.BottomCenter
        }
        // On a small picture large letters would leave nothing of it to see.
        val most = maxOf(10f, minOf(maxWidth.value / 7, maxHeight.value / 4))
        CaptionWords(text, style, Modifier.align(place), onPicture = true, most = most, maxLines = 4)
    }
}

/** What a caption is given as it goes from [this] to [place]: on a picture white with a shadow, and off it the note's own again, unless it was made otherwise. */
internal fun CaptionStyle.movedTo(place: CaptionPlace): CaptionStyle {
    val on = CaptionStyle(this.place, CaptionLook.Shadow, InkColor.Paper, size)
    val off = CaptionStyle(this.place, CaptionLook.Plain, InkColor.Ink, size)
    return when {
        place.isOnPicture && this == off -> on.copy(place = place)
        !place.isOnPicture && this == on -> off.copy(place = place)
        else -> copy(place = place)
    }
}

/** The caption of the picture [id]: its words, where they stand and how they look, seen on the picture as they change. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CaptionSheet(controller: EditorController, id: BlockId, attachmentPath: suspend (String) -> String?, onDismiss: () -> Unit) {
    val strings = SheafTheme.strings
    val haptics = LocalHapticFeedback.current
    val focus = LocalFocusManager.current
    val content by controller.content.collectAsState()
    val block = content.blocks.firstOrNull { it.id == id }
    val kind = block?.kind as? BlockKind.Image
    if (block == null || kind == null) {
        LaunchedEffect(Unit) { onDismiss() }
        return
    }
    val style = kind.caption
    fun give(new: CaptionStyle) {
        if (new == style) return
        haptics.step()
        controller.styleCaption(id, new)
    }
    var words by remember(id) { mutableStateOf(block.text) }
    SheafSheet(onDismissRequest = onDismiss) {
        val requester = remember { FocusRequester() }
        LaunchedEffect(Unit) {
            if (words.isNotEmpty()) return@LaunchedEffect
            withFrameNanos { }
            runCatching { requester.requestFocus() }
        }
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            CaptionPreview(kind, words, attachmentPath, Modifier.padding(horizontal = 24.dp))
            OutlinedTextField(
                value = words,
                onValueChange = {
                    words = it.replace('\n', ' ')
                    controller.rename(id, words)
                },
                placeholder = { Text(strings.captionHint) },
                textStyle = MaterialTheme.typography.bodyLarge.let { it.copy(textDirection = directionOf(words) ?: it.textDirection) },
                maxLines = 3,
                shape = MaterialTheme.shapes.large,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp).focusRequester(requester),
            )
            Choices(strings.captionPlace) {
                for (place in CaptionPlace.entries) Choice(strings.captionPlace(place), style.place == place, { give(style.movedTo(place)) }) { ink -> PlaceSketch(place, ink) }
            }
            Choices(strings.captionLook) {
                for (look in CaptionLook.entries) Choice(strings.captionLook(look), style.look == look, { give(style.copy(look = look)) }, wide = true) {
                    // Over a little sky, so that what sets the letters off is seen.
                    Box(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(Color(0xFF7FA7C9), Color(0xFFE7C39A), Color(0xFF4E6A57)))), contentAlignment = Alignment.Center) {
                        CaptionWords(strings.letters, CaptionStyle(CaptionPlace.Middle, look, style.color.takeIf { it != InkColor.Ink || style.place.isOnPicture } ?: InkColor.Paper, 0), onPicture = true)
                    }
                }
            }
            Choices(strings.captionColor) {
                for (color in InkColor.entries) {
                    val on = style.color == color
                    val fill = if (style.place.isOnPicture || style.look == CaptionLook.Band) style.copy(color = color).colorOn() else if (color == InkColor.Paper) SheafTheme.extras.paper else Color(Ink.argb(color, SheafTheme.extras.paper.luminance() < .4f))
                    Box(
                        Modifier
                            .size(44.dp)
                            .squish()
                            .clip(CircleShape)
                            .selectable(on, role = Role.RadioButton) { give(style.copy(color = color)) }
                            .semantics { contentDescription = colorName(strings, color) },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (on) Box(Modifier.size(40.dp).border(2.dp, MaterialTheme.colorScheme.primary, CircleShape))
                        Box(Modifier.size(28.dp).clip(CircleShape).background(fill).border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape))
                    }
                }
            }
            Choices(strings.captionSize) {
                for (size in 0..2) Choice(strings.captionSize(size), style.size == size, { give(style.copy(size = size)) }) { ink ->
                    Text(strings.letters, color = ink, fontSize = CaptionSizes[size].sp, fontWeight = if (size == 2) FontWeight.Bold else FontWeight.Medium)
                }
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp), verticalAlignment = Alignment.CenterVertically) {
                if (block.text.isNotBlank()) {
                    TextButton(onClick = {
                        controller.rename(id, "")
                        onDismiss()
                    }) { Text(strings.removeCaption) }
                }
                Box(Modifier.weight(1f))
                Button(onClick = onDismiss) { Text(strings.done) }
            }
        }
    }
}

/** The picture with its caption as the note will show it, small. */
@Composable
private fun CaptionPreview(kind: BlockKind.Image, words: String, attachmentPath: suspend (String) -> String?, modifier: Modifier) {
    val path by produceState<String?>(null, kind.attachment) { value = attachmentPath(kind.attachment) }
    val style = kind.caption
    val shown = words.ifBlank { SheafTheme.strings.captionHint }
    Box(modifier.fillMaxWidth().height(208.dp).clip(MaterialTheme.shapes.large).background(SheafTheme.extras.paper).padding(12.dp), contentAlignment = Alignment.Center) {
        val picture = @Composable { place: Modifier ->
            Box(place) {
                AsyncImage(model = path, contentDescription = null, contentScale = ContentScale.Fit, modifier = Modifier.clip(RoundedCornerShape(12.dp)))
                if (style.place.isOnPicture) CaptionOver(shown, style, Modifier.matchParentSize())
            }
        }
        if (style.place == CaptionPlace.Beside) {
            Row(horizontalArrangement = Arrangement.spacedBy(BesideGap.dp), verticalAlignment = Alignment.Top) {
                picture(Modifier.weight(1f, fill = false))
                CaptionWords(shown, style, Modifier.weight(1f), centred = false, maxLines = 6)
            }
        } else {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (style.place == CaptionPlace.Above) CaptionWords(shown, style, maxLines = 2)
                picture(Modifier.weight(1f, fill = false))
                if (style.place == CaptionPlace.Below) CaptionWords(shown, style, maxLines = 2)
            }
        }
    }
}

@Composable
private fun Choices(label: String, choices: @Composable () -> Unit) {
    Column {
        Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 24.dp, end = 24.dp, bottom = 6.dp))
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 24.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) { choices() }
    }
}

@Composable
private fun Choice(label: String, on: Boolean, onClick: () -> Unit, wide: Boolean = false, content: @Composable (Color) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val shape = MaterialTheme.shapes.medium
    Box(
        Modifier
            .squish()
            .size(width = if (wide) 72.dp else 52.dp, height = 48.dp)
            .clip(shape)
            .background(if (on) colors.secondaryContainer else colors.surfaceContainerHigh)
            .then(if (on) Modifier.border(2.dp, colors.primary, shape) else Modifier)
            .selectable(on, role = Role.RadioButton, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) { content(if (on) colors.onSecondaryContainer else colors.onSurfaceVariant) }
}

/** A picture and its words in little: where a caption goes. */
@Composable
private fun PlaceSketch(place: CaptionPlace, ink: Color) {
    Canvas(Modifier.size(32.dp, 28.dp)) {
        val u = size.height / 28
        val line = 2.5f * u
        fun picture(x: Float, y: Float, w: Float, h: Float) = drawRoundRect(ink.copy(alpha = .28f), Offset(x * u, y * u), Size(w * u, h * u), CornerRadius(4 * u))
        fun words(from: Float, to: Float, y: Float) = drawLine(ink, Offset(from * u, y * u), Offset(to * u, y * u), line, StrokeCap.Round)
        when (place) {
            CaptionPlace.Below -> { picture(3f, 1f, 26f, 19f); words(9f, 23f, 25f) }
            CaptionPlace.Above -> { picture(3f, 8f, 26f, 19f); words(9f, 23f, 3f) }
            CaptionPlace.Beside -> { picture(0f, 3f, 17f, 22f); words(21f, 31f, 8f); words(21f, 31f, 14f); words(21f, 27f, 20f) }
            CaptionPlace.Top -> { picture(1f, 2f, 30f, 24f); words(8f, 24f, 7f) }
            CaptionPlace.Middle -> { picture(1f, 2f, 30f, 24f); words(8f, 24f, 14f) }
            CaptionPlace.Bottom -> { picture(1f, 2f, 30f, 24f); words(8f, 24f, 21f) }
        }
    }
}
