// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.model

/**
 * The fonts that come with Sheaf, for Arabic letters. [title] is the font's own name, the same in every language, and
 * [file] what its files start with. A font's place in the settings is kept by its entry's name, so never rename one.
 */
enum class ArabicFont(val title: String, val file: String) {
    IbmPlexSansArabic("IBM Plex Sans Arabic", "ibm_plex_sans_arabic"),
    Vazirmatn("Vazirmatn", "vazirmatn"),
    ReadexPro("Readex Pro", "readex_pro"),
    Alexandria("Alexandria", "alexandria"),
    NotoNaskhArabic("Noto Naskh Arabic", "noto_naskh_arabic"),
    Amiri("Amiri", "amiri"),
    MarkaziText("Markazi Text", "markazi_text"),
    Beiruti("Beiruti", "beiruti"),
    NotoSansArabic("Noto Sans Arabic", "noto_sans_arabic"),
}

/** The same for Latin letters, each with an italic of its own. */
enum class LatinFont(val title: String, val file: String) {
    Inter("Inter", "inter"),
    SourceSans3("Source Sans 3", "source_sans_3"),
    Figtree("Figtree", "figtree"),
    DmSans("DM Sans", "dm_sans"),
    Newsreader("Newsreader", "newsreader"),
    SourceSerif4("Source Serif 4", "source_serif_4"),
    Lora("Lora", "lora"),
    Literata("Literata", "literata"),
    Roboto("Roboto", "roboto"),
}
