// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.designsystem

import app.sheaf.core.model.CaptionLook
import app.sheaf.core.model.CaptionPlace
import app.sheaf.core.model.PictureLayout

/** The words of how pictures lie in a note, and of what is written on and beside them. */
interface PictureStrings {
    val pictureOptions: String
    val editPicture: String
    val duplicatePicture: String
    val coverOptions: String

    /** Starts a line of text next to the picture. */
    val writeBeside: String

    /** In the empty room beside a picture, short. */
    val writeHere: String

    /** Pictures that follow each other. */
    val picturesTogether: String
    fun pictureLayout(layout: PictureLayout): String
    val nextCard: String
    val previousCard: String
    fun cardOf(at: Int, count: Int): String

    val caption: String
    val captionHint: String
    val captionPlace: String
    val captionLook: String
    val captionColor: String
    val captionSize: String
    fun captionPlace(place: CaptionPlace): String
    fun captionLook(look: CaptionLook): String

    /** The three sizes, from 0. */
    fun captionSize(size: Int): String
    val removeCaption: String

    /** Two letters that show how letters look. */
    val letters: String
}

object EnglishPictureStrings : PictureStrings {
    override val pictureOptions = "Picture options"
    override val editPicture = "Crop, turn and draw"
    override val duplicatePicture = "Duplicate picture"
    override val coverOptions = "Cover options"
    override val writeBeside = "Write beside it"
    override val writeHere = "Write here"
    override val picturesTogether = "These pictures"
    override fun pictureLayout(layout: PictureLayout) = when (layout) {
        PictureLayout.Grid -> "Grid"
        PictureLayout.Row -> "Side by side"
        PictureLayout.Column -> "One under another"
        PictureLayout.Stack -> "Stack of cards"
    }
    override val nextCard = "Next card"
    override val previousCard = "Previous card"
    override fun cardOf(at: Int, count: Int) = "$at / $count"
    override val caption = "Caption"
    override val captionHint = "Write a caption"
    override val captionPlace = "Place"
    override val captionLook = "Look"
    override val captionColor = "Colour"
    override val captionSize = "Size"
    override fun captionPlace(place: CaptionPlace) = when (place) {
        CaptionPlace.Below -> "Under"
        CaptionPlace.Above -> "Above"
        CaptionPlace.Beside -> "Beside"
        CaptionPlace.Top -> "On it, top"
        CaptionPlace.Middle -> "On it, middle"
        CaptionPlace.Bottom -> "On it, bottom"
    }
    override fun captionLook(look: CaptionLook) = when (look) {
        CaptionLook.Plain -> "Plain"
        CaptionLook.Halo -> "Halo"
        CaptionLook.Shadow -> "Shadow"
        CaptionLook.Band -> "Band"
    }
    override fun captionSize(size: Int) = listOf("Small", "Medium", "Large")[size]
    override val removeCaption = "Remove the caption"
    override val letters = "Aa"
}

object ArabicPictureStrings : PictureStrings {
    override val pictureOptions = "خيارات الصورة"
    override val editPicture = "قص وتدوير ورسم"
    override val duplicatePicture = "تكرار الصورة"
    override val coverOptions = "خيارات الغلاف"
    override val writeBeside = "اكتب بجانبها"
    override val writeHere = "اكتب هنا"
    override val picturesTogether = "هذه الصور"
    override fun pictureLayout(layout: PictureLayout) = when (layout) {
        PictureLayout.Grid -> "شبكة"
        PictureLayout.Row -> "متجاورة"
        PictureLayout.Column -> "تحت بعضها"
        PictureLayout.Stack -> "رزمة بطاقات"
    }
    override val nextCard = "البطاقة التالية"
    override val previousCard = "البطاقة السابقة"
    override fun cardOf(at: Int, count: Int) = "$at / $count"
    override val caption = "التعليق"
    override val captionHint = "اكتب تعليقًا"
    override val captionPlace = "الموضع"
    override val captionLook = "المظهر"
    override val captionColor = "اللون"
    override val captionSize = "الحجم"
    override fun captionPlace(place: CaptionPlace) = when (place) {
        CaptionPlace.Below -> "تحتها"
        CaptionPlace.Above -> "فوقها"
        CaptionPlace.Beside -> "بجانبها"
        CaptionPlace.Top -> "عليها، أعلى"
        CaptionPlace.Middle -> "عليها، وسط"
        CaptionPlace.Bottom -> "عليها، أسفل"
    }
    override fun captionLook(look: CaptionLook) = when (look) {
        CaptionLook.Plain -> "عادي"
        CaptionLook.Halo -> "هالة"
        CaptionLook.Shadow -> "ظل"
        CaptionLook.Band -> "شريط"
    }
    override fun captionSize(size: Int) = listOf("صغير", "متوسط", "كبير")[size]
    override val removeCaption = "إزالة التعليق"
    override val letters = "أب"
}
