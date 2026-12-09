package com.kanjidujour.app

import android.content.Context
import android.graphics.Typeface
import androidx.core.content.res.ResourcesCompat

/**
 * The font of every kana and kanji in the app, chosen in the settings. Layouts reach it through
 * ?attr/jpFontBold and ?attr/jpFontRegular, set by the theme overlay that setScreen() applies;
 * code drawing text itself (quiz, lock wallpaper) calls [bold] / [regular].
 */
object JpFont {
    class Choice(val name: String, val regular: Int, val bold: Int, val overlay: Int)

    val choices = listOf(
        Choice("Noto Serif JP", R.font.serif_jp_regular, R.font.serif_jp_semibold, R.style.JpFont_Noto),
        Choice("Zen Maru Gothic", R.font.jp_zen_maru, R.font.jp_zen_maru, R.style.JpFont_ZenMaru),
        Choice("Klee One", R.font.jp_klee, R.font.jp_klee, R.style.JpFont_Klee),
        Choice("Yomogi", R.font.jp_yomogi, R.font.jp_yomogi, R.style.JpFont_Yomogi),
        Choice("Yuji Syuku", R.font.jp_yuji, R.font.jp_yuji, R.style.JpFont_Yuji),
    )

    /** The extra fonts, for the quiz "Polices variées" option. */
    val quizFonts = choices.drop(1).map { it.bold }

    fun current(ctx: Context) = choices.getOrElse(Settings.jpFont(ctx)) { choices[0] }
    fun bold(ctx: Context): Typeface = ResourcesCompat.getFont(ctx, current(ctx).bold)!!
    fun regular(ctx: Context): Typeface = ResourcesCompat.getFont(ctx, current(ctx).regular)!!
}
