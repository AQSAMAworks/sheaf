// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.sync

import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/**
 * The WebDAV folders a pasted [address] may mean, the likeliest first. People paste what is in front of them: a site
 * without `https://`, the page Nextcloud's Files shows, or the exact DAV address. Nextcloud and ownCloud keep a
 * person's files at `remote.php/dav/files/<user>/`, and older ones at `remote.php/webdav/`.
 *
 * Fails with [SyncProblem.BadAddress], or [SyncProblem.NotSecure] for plain http outside the home network.
 */
internal fun webDavCandidates(address: String, user: String): List<HttpUrl> {
    // Copying from a right-to-left page can bring invisible direction marks along.
    val text = address.filterNot { it.isISOControl() || it.category == CharCategory.FORMAT }.trim()
    val scheme = Regex("^([A-Za-z][A-Za-z0-9+.-]*)://").find(text)?.groupValues?.get(1)?.lowercase()
    val rest = if (scheme == null) text else text.substring(scheme.length + 3)
    val secure = parse("https://$rest")
    val schemes = when (scheme) {
        "https", "davs", "webdavs" -> listOf("https")
        "http", "dav", "webdav" -> when {
            isHomeHost(secure.host) -> listOf("http")
            // A public site named by habit with http:// nearly always answers on https as well. With a port of its
            // own there is no telling.
            Regex("^[^/]*:\\d+").containsMatchIn(rest.substringAfterLast('@')) -> throw SyncException(SyncProblem.NotSecure)
            else -> listOf("https")
        }
        null -> if (isHomeHost(secure.host)) listOf("https", "http") else listOf("https")
        else -> throw SyncException(SyncProblem.BadAddress)
    }
    return schemes.flatMap { completed(parse("$it://$rest"), user) }.distinct()
}

private fun parse(text: String): HttpUrl {
    val url = text.toHttpUrlOrNull() ?: throw SyncException(SyncProblem.BadAddress)
    // A name or password inside the address would end up in settings.
    return url.newBuilder().username("").password("").query(null).fragment(null).build().asFolder()
}

/** This address with one slash at its end, so names resolve inside it. */
internal fun HttpUrl.asFolder(): HttpUrl {
    val segments = pathSegments.filter { it.isNotEmpty() }
    return newBuilder().encodedPath("/").apply { segments.forEach { addPathSegment(it) } }.addPathSegment("").build()
}

/** [url] itself, and where Nextcloud or ownCloud would have the files if it is their site or one of their pages. */
private fun completed(url: HttpUrl, user: String): List<HttpUrl> {
    val segments = url.pathSegments.filter { it.isNotEmpty() }
    fun at(root: List<String>, vararg more: String) =
        url.newBuilder().encodedPath("/").apply { (root + more).forEach { addPathSegment(it) } }.addPathSegment("").build()
    fun filesOf(root: List<String>) = listOfNotNull(if (user.isEmpty()) null else at(root, "remote.php", "dav", "files", user), at(root, "remote.php", "webdav"))
    val dav = segments.indexOf("remote.php")
    if (dav >= 0) {
        val root = segments.take(dav)
        return when (segments.drop(dav + 1)) {
            emptyList<String>(), listOf("dav"), listOf("dav", "files") -> filesOf(root)
            else -> listOf(url)
        }
    }
    // The part of a page's address that comes after the site: /index.php/apps/files/…, /apps/files/…, /login, /settings/user.
    val page = segments.indexOfFirst { it == "index.php" || it == "apps" || it == "login" || it == "settings" }
    return if (page >= 0) filesOf(segments.take(page)) else listOf(url) + filesOf(segments)
}
