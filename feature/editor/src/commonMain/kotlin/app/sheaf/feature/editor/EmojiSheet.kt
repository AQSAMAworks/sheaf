// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.editor

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.sheaf.core.designsystem.SheafSheet
import app.sheaf.core.designsystem.SheafTheme
import app.sheaf.core.designsystem.motion.squish
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics

/**
 * Faces for how a day went first, then what notes are often about, a kind at a time: the kinds are named, in this order,
 * by `emojiKinds`. Any other comes from the keyboard.
 */
internal val EmojiKinds: List<List<String>> = listOf(
    "😊 😄 🥰 😌 🤩 😎 😇 🙂 😂 🥳 🤗 🤔 😴 😮 😬 😕 😢 😭 😡 🤒 🤯 🙈 👍 🙏 💪 👏 👋 🫶",
    "🌙 ☀️ 🌧️ ⛅ ❄️ 🌈 🌿 🌸 🌻 🌵 🌳 🍂 🌊 🔥 🌍 ⭐ 🐱 🐶 🐦 🦋 🐝 🐟",
    "☕ 🍵 🥐 🍞 🍳 🥗 🍲 🍕 🍔 🍚 🍽️ 🍰 🍪 🍫 🍎 🍓 🍋 🥑 🥕 🧄",
    "📚 📝 📌 💡 🎯 ✅ ⏰ 📅 💼 💻 📞 ✉️ 🗂️ 📎 📐 🔬 🎓 🧪 📖 🖊️",
    "🏠 🛒 🧹 🧺 🛏️ 🛁 🔑 🔧 💊 🩺 🦷 👶 👕 🎁 💰 🧾 📈 📦",
    "✈️ 🚗 🚲 🚆 ⛵ 🗺️ 🧭 🏖️ ⛰️ ⛺ 🏨 🏛️ 🕌 🎫 📷",
    "🎉 🎵 🎬 🎮 🎨 🎸 🏃 🧘 ⚽ 🏀 🎾 🏊 🚴 ♟️ 🧩 🏆",
    "❤️ 🧡 💛 💚 💙 💜 🖤 🤍 ✨ ⚡ ❗ ❓ 💬 🔔 🔒 ♻️ 🚩 🌀",
).map { it.split(' ') }

/**
 * [text] as the one emoji a keyboard just put in, or null for letters. A keyboard gives an emoji whole, and the first
 * one closes the sheet, so there is never a second to tell apart.
 */
internal fun typedEmoji(text: String): String? {
    val emoji = text.trim().takeIf { it.isNotEmpty() && it.length <= 16 } ?: return null
    return emoji.takeIf { it[0].isHighSurrogate() || it[0].code in 0x2190..0x2BFF || KEYCAP in it }
}

/** Closes a digit into a key: a 1 and this make the key 1. */
private const val KEYCAP = '\u20E3'

/** Picks the note's emoji: a tap takes it. [chosen] can be taken away again. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun EmojiSheet(chosen: String?, onPick: (String?) -> Unit, onDismiss: () -> Unit) {
    val strings = SheafTheme.strings
    SheafSheet(onDismissRequest = onDismiss, tall = true) {
        Column(Modifier.fillMaxSize().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(Modifier.fillMaxWidth().padding(start = 8.dp).heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(strings.emoji, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                if (chosen != null) TextButton(onClick = { onPick(null) }) { Text(strings.removeEmoji) }
            }
            var typed by remember { mutableStateOf("") }
            OutlinedTextField(
                value = typed,
                onValueChange = {
                    typed = it
                    typedEmoji(it)?.let(onPick)
                },
                singleLine = true,
                placeholder = { Text(strings.anyEmoji) },
                shape = MaterialTheme.shapes.large,
                modifier = Modifier.fillMaxWidth(),
            )
            LazyVerticalGrid(
                GridCells.Adaptive(52.dp),
                Modifier.weight(1f),
                contentPadding = PaddingValues(bottom = 12.dp + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()),
            ) {
                EmojiKinds.forEachIndexed { kind, emojis ->
                    item(key = "kind:$kind", span = { GridItemSpan(maxLineSpan) }, contentType = "kind") {
                        Text(
                            strings.emojiKinds[kind],
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(start = 8.dp, top = if (kind == 0) 0.dp else 12.dp, bottom = 4.dp).semantics { heading() },
                        )
                    }
                    items(emojis, contentType = { "emoji" }) { emoji ->
                        Box(
                            Modifier.size(52.dp).squish(depth = 5.dp).clip(MaterialTheme.shapes.medium).clickable(role = Role.Button) { onPick(emoji) },
                            contentAlignment = Alignment.Center,
                        ) { Text(emoji, fontSize = 26.sp) }
                    }
                }
            }
        }
    }
}
