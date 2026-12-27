// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.editor

import coil3.compose.AsyncImage
import app.sheaf.core.model.CoverLook
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ViewCarousel
import androidx.compose.material.icons.rounded.AutoAwesomeMosaic
import androidx.compose.material.icons.outlined.AddPhotoAlternate
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.key
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.ui.geometry.Offset
import androidx.compose.foundation.Canvas
import androidx.compose.material3.LocalContentColor
import androidx.compose.animation.AnimatedVisibility
import app.sheaf.core.designsystem.motion.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Colorize
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FormatColorReset
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import app.sheaf.core.designsystem.FolderColor
import app.sheaf.core.designsystem.PLAIN_NOTE
import app.sheaf.core.designsystem.SheafSheet
import app.sheaf.core.designsystem.SheafTheme
import app.sheaf.core.designsystem.noteColor
import app.sheaf.core.designsystem.noteColorOfHue
import app.sheaf.core.designsystem.noteHue
import app.sheaf.core.designsystem.noteSeed
import app.sheaf.core.designsystem.motion.fadeIn
import app.sheaf.core.designsystem.motion.fadeOut
import app.sheaf.core.designsystem.motion.expandVertically
import app.sheaf.core.designsystem.motion.shrinkVertically
import app.sheaf.core.model.AppSettings
import app.sheaf.core.model.Block
import app.sheaf.core.model.BlockKind
import app.sheaf.core.model.NoteDetails
import app.sheaf.core.model.NoteFont
import app.sheaf.core.model.PaperStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import app.sheaf.core.designsystem.motion.squish
import app.sheaf.core.designsystem.family


/** [settings] with what the note chose for itself in place of the app's typeface and paper. */
internal fun NoteDetails.over(settings: AppSettings): AppSettings = settings.copy(
    font = if (font == null) settings.font else NoteFont.of(font),
    paper = PaperStyle.entries.firstOrNull { it.name == paper } ?: settings.paper,
)

/** The colours of the pictures in [blocks], the first few, each once. */
internal suspend fun pictureColors(blocks: List<Block>, attachmentPath: suspend (String) -> String?): List<String> = withContext(Dispatchers.Default) {
    blocks.mapNotNull { (it.kind as? BlockKind.Image)?.attachment }.distinct().take(3)
        .mapNotNull { hash -> attachmentPath(hash)?.let { loadPicture(it, 96, 96) }?.noteColor() }
        .distinct()
}

/**
 * The note's look: its colour, typeface and paper. Each choice shows at once in the note above, which stays bright
 * and in view, so there is nothing to apply.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun NoteLookSheet(
    details: NoteDetails,
    folderColor: String?,
    settings: AppSettings,
    pictures: suspend () -> List<String>,
    attachmentPath: suspend (String) -> String?,
    onAddCover: (() -> Unit)?,
    onChange: ((NoteDetails) -> NoteDetails) -> Unit,
    onDismiss: () -> Unit,
) {
    val strings = SheafTheme.strings
    val fromPictures by produceState(emptyList<String>()) { value = pictures() }
    fun change(to: (NoteDetails) -> NoteDetails) {
        onChange(to)
    }
    SheafSheet(
        onDismissRequest = onDismiss,
        sheetMaxWidth = 520.dp,
        containerColor = SheafTheme.extras.paperFloat,
        scrimColor = Color.Transparent,
    ) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = 16.dp).navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (onAddCover != null || details.covers.isNotEmpty()) CoverChoices(details, attachmentPath, onAddCover, ::change)
            SheetHeading(strings.lookColor)
            val worn = noteColor(details.color, null)
            // Which kind of colour is on: one of the named ones, a picture's, or one picked by its hue.
            val custom = worn != null && FolderColor.of(worn) == null && worn !in fromPictures
            var picking by remember { mutableStateOf(false) }
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp).selectableGroup(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (noteSeed(folderColor) != null) {
                    ColorDot(noteSeed(folderColor), strings.lookColorFolder, details.color == null, Icons.Rounded.Folder) {
                        picking = false
                        change { it.copy(color = null) }
                    }
                }
                ColorDot(null, strings.lookColorPlain, worn == null && (details.color == PLAIN_NOTE || noteSeed(folderColor) == null), Icons.Rounded.FormatColorReset) {
                    picking = false
                    change { it.copy(color = if (noteSeed(folderColor) != null) PLAIN_NOTE else null) }
                }
                for (color in fromPictures) {
                    ColorDot(noteSeed(color), strings.lookColorPicture, worn == color, Icons.Rounded.Image) {
                        picking = false
                        change { it.copy(color = color) }
                    }
                }
                for (color in FolderColor.entries) {
                    ColorDot(noteSeed(color.key), strings.folderColorName(color.key), worn == color.key) {
                        picking = false
                        change { it.copy(color = color.key) }
                    }
                }
                ColorDot(if (custom) noteSeed(worn) else null, strings.lookColorCustom, custom || picking, Icons.Rounded.Colorize) { picking = !picking }
            }
            AnimatedVisibility(picking || custom, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
                HueSlider(noteHue(worn) ?: 220f) { hue -> onChange { it.copy(color = noteColorOfHue(hue)) } }
            }

            SheetHeading(strings.lookFont)
            val font = NoteFont.of(details.font ?: settings.font.name)
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp).height(IntrinsicSize.Min).selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (choice in NoteFont.entries) {
                    ChoiceCard(font == choice, { change { it.copy(font = if (choice == settings.font) null else choice.name) } }, Modifier.weight(1f).fillMaxHeight()) {
                        Text(if (strings.rightToLeft) "أبجد" else "Aa", style = MaterialTheme.typography.titleLarge, fontFamily = choice.family, maxLines = 1)
                        Text(fontName(choice), style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center, maxLines = 1, autoSize = TextAutoSize.StepBased(minFontSize = 9.sp, maxFontSize = MaterialTheme.typography.labelMedium.fontSize))
                    }
                }
            }

            SheetHeading(strings.paper)
            val paper = PaperStyle.entries.firstOrNull { it.name == details.paper } ?: settings.paper
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp).height(IntrinsicSize.Min).selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (choice in PaperStyle.entries) {
                    ChoiceCard(paper == choice, { change { it.copy(paper = if (choice == settings.paper) null else choice.name) } }, Modifier.weight(1f).fillMaxHeight()) {
                        PaperSample(choice)
                        Text(
                            when (choice) {
                                PaperStyle.Plain -> strings.paperPlain
                                PaperStyle.Lines -> strings.paperLines
                                PaperStyle.Grid -> strings.paperGrid
                            },
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

/** The pictures on the cover, a way to add some, and, with several, how the note shows them. */
@Composable
private fun CoverChoices(details: NoteDetails, attachmentPath: suspend (String) -> String?, onAdd: (() -> Unit)?, change: ((NoteDetails) -> NoteDetails) -> Unit) {
    val strings = SheafTheme.strings
    SheetHeading(strings.cover)
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 24.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        details.covers.forEachIndexed { i, hash ->
            key(hash) {
                val path by produceState<String?>(null, hash) { value = attachmentPath(hash) }
                Box(Modifier.size(64.dp).squish().clip(MaterialTheme.shapes.medium).background(MaterialTheme.colorScheme.surfaceContainerHighest)) {
                    AsyncImage(model = path, contentDescription = strings.coverPicture(i + 1, details.covers.size), contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                    Box(
                        Modifier.align(Alignment.TopEnd).padding(2.dp).size(28.dp).clip(CircleShape).background(Color.Black.copy(alpha = .55f))
                            .clickable(role = Role.Button) { change { it.copy(covers = it.covers - hash) } }
                            .semantics { contentDescription = strings.removeFromCover },
                        contentAlignment = Alignment.Center,
                    ) { Icon(Icons.Rounded.Close, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp)) }
                }
            }
        }
        if (onAdd != null && details.covers.size < NoteDetails.MAX_COVERS) {
            Box(
                Modifier.size(64.dp).squish().clip(MaterialTheme.shapes.medium).background(MaterialTheme.colorScheme.secondaryContainer).clickable(role = Role.Button, onClick = onAdd)
                    .semantics { contentDescription = if (details.covers.isEmpty()) strings.addCover else strings.addToCover },
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Outlined.AddPhotoAlternate, contentDescription = null, tint = MaterialTheme.colorScheme.onSecondaryContainer) }
        }
    }
    if (details.covers.size > 1) {
        val look = CoverLook.of(details.coverLook)
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp).height(IntrinsicSize.Min).selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for ((choice, label, icon) in listOf(
                Triple(CoverLook.Collage, strings.coverCollage, Icons.Rounded.AutoAwesomeMosaic),
                Triple(CoverLook.Pages, strings.coverPages, Icons.Rounded.ViewCarousel),
            )) {
                ChoiceCard(look == choice, { change { it.copy(coverLook = choice.name.takeIf { choice != CoverLook.Collage }) } }, Modifier.weight(1f).fillMaxHeight()) {
                    Icon(icon, contentDescription = null)
                    Text(label, style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center)
                }
            }
        }
    }
}

/** [font]'s name, for people. */
@Composable
internal fun fontName(font: NoteFont): String = when (font) {
    NoteFont.Default -> SheafTheme.strings.fontDefault
    NoteFont.Serif -> SheafTheme.strings.fontSerif
    NoteFont.Mono -> SheafTheme.strings.fontMono
    NoteFont.Hand -> SheafTheme.strings.fontHand
}

@Composable
internal fun SheetHeading(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp).semantics { heading() },
    )
}

/** One colour to choose: its dot, ringed when chosen, with [icon] on those that need telling apart. */
@Composable
private fun ColorDot(color: Color?, label: String, selected: Boolean, icon: ImageVector? = null, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val inner by animateDpAsState(if (selected) 30.dp else 36.dp, MaterialTheme.motionScheme.fastSpatialSpec())
    val fill = color ?: scheme.surfaceContainerHighest
    Box(
        Modifier.size(52.dp).squish().selectable(selected, role = Role.RadioButton, onClick = onClick).semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        if (selected) Box(Modifier.size(42.dp).border(2.5.dp, scheme.primary, CircleShape))
        Box(Modifier.size(inner).background(fill, CircleShape), contentAlignment = Alignment.Center) {
            val mark = icon ?: Icons.Rounded.Check.takeIf { selected }
            // The dots are middle tones, on which white reads in either theme.
            if (mark != null) Icon(mark, contentDescription = null, tint = if (color == null) scheme.onSurfaceVariant else Color.White, modifier = Modifier.size(18.dp))
        }
    }
}

/** Every hue in a line. The note follows the finger. */
@Composable
private fun HueSlider(hue: Float, onHue: (Float) -> Unit) {
    val strings = SheafTheme.strings
    var at by remember { mutableFloatStateOf(hue) }
    val hues = remember { (0..12).map { noteSeed(noteColorOfHue(it * 30f))!! } }
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    Box(Modifier.fillMaxWidth().padding(horizontal = 24.dp), contentAlignment = Alignment.Center) {
        Box(Modifier.fillMaxWidth().height(16.dp).background(Brush.horizontalGradient(if (rtl) hues.reversed() else hues), CircleShape))
        // The slider itself draws only its thumb: the hues are its track.
        val clear = Color.Transparent
        Slider(
            value = at,
            onValueChange = {
                at = it
                onHue(it)
            },
            valueRange = 0f..360f,
            colors = SliderDefaults.colors(thumbColor = MaterialTheme.colorScheme.onSurface, activeTrackColor = clear, inactiveTrackColor = clear, activeTickColor = clear, inactiveTickColor = clear),
            modifier = Modifier.semantics { contentDescription = strings.lookHue },
        )
    }
}

/** One of a few choices side by side, filled when chosen. */
@Composable
private fun ChoiceCard(selected: Boolean, onClick: () -> Unit, modifier: Modifier, content: @Composable () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        selected = selected,
        onClick = onClick,
        shape = MaterialTheme.shapes.large,
        color = if (selected) scheme.primary else scheme.surfaceContainerLowest,
        contentColor = if (selected) scheme.onPrimary else scheme.onSurface,
        modifier = modifier.squish(),
    ) {
        Column(
            Modifier.heightIn(min = 76.dp).padding(horizontal = 4.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically),
        ) { content() }
    }
}

/** A small sheet of [paper], with the lines it has. */
@Composable
private fun PaperSample(paper: PaperStyle) {
    val line = LocalContentColor.current.copy(alpha = .45f)
    Canvas(Modifier.width(44.dp).height(28.dp).border(1.dp, line, MaterialTheme.shapes.small)) {
        val step = 7.dp.toPx()
        if (paper != PaperStyle.Plain) {
            var y = step
            while (y < size.height - 1) {
                drawLine(line, Offset(0f, y), Offset(size.width, y))
                y += step
            }
        }
        if (paper == PaperStyle.Grid) {
            var x = step
            while (x < size.width - 1) {
                drawLine(line, Offset(x, 0f), Offset(x, size.height))
                x += step
            }
        }
    }
}
