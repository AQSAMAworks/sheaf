// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.viewModel

/**
 * One ViewModel store per detail entry (an open note, settings), kept in a ViewModel of the screen's own, so a
 * note's ViewModel outlives rotation but is cleared once the note is closed. Whatever a screen inside an entry
 * gets from `viewModel()` lives exactly as long as the entry.
 */
internal class EntryStores : ViewModel() {
    private val stores = HashMap<String, ViewModelStore>()

    fun storeFor(key: String): ViewModelStore = stores.getOrPut(key) { ViewModelStore() }

    /** Clears every entry not in [keys]. */
    fun retainOnly(keys: Set<String>) {
        stores.keys.filter { it !in keys }.forEach { stores.remove(it)?.clear() }
    }

    public override fun onCleared() {
        stores.values.forEach(ViewModelStore::clear)
        stores.clear()
    }
}

/** The entry stores, in the platform's ViewModel store when it has one (Android) and in the composition otherwise. */
@Composable
internal fun rememberEntryStores(): EntryStores {
    val owner = LocalViewModelStoreOwner.current
    if (owner != null) return viewModel(viewModelStoreOwner = owner) { EntryStores() }
    val stores = remember { EntryStores() }
    DisposableEffect(stores) { onDispose { stores.onCleared() } }
    return stores
}

/** Runs [content] with the ViewModel store of the entry named [key]. */
@Composable
internal fun EntryScope(stores: EntryStores, key: String, content: @Composable () -> Unit) {
    val owner = remember(stores, key) {
        object : ViewModelStoreOwner {
            override val viewModelStore: ViewModelStore = stores.storeFor(key)
        }
    }
    CompositionLocalProvider(LocalViewModelStoreOwner provides owner, content = content)
}
