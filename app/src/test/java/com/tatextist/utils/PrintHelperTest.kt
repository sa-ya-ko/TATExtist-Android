package com.tatextist.utils

import com.tatextist.ui.EditorMargins
import com.tatextist.ui.PaperSize
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class PrintHelperTest {

    @Test
    fun `getMediaSizeId for A4 should return ISO_A4`() {
        val id = PrintHelper.getMediaSizeId(PaperSize.A4)
        assertEquals("ISO_A4", id)
    }

    @Test
    fun `getMediaSizeId for B5 should return JIS_B5`() {
        val id = PrintHelper.getMediaSizeId(PaperSize.B5)
        assertEquals("JIS_B5", id)
    }

    @Test
    fun `getMediaSizeId for FIT should return UNKNOWN_LANDSCAPE`() {
        val id = PrintHelper.getMediaSizeId(PaperSize.FIT)
        assertEquals("UNKNOWN_LANDSCAPE", id)
    }

    @Test
    fun `buildPrintCss should allow page breaks inside paragraphs and protect headings and rubies`() {
        val css = PrintHelper.buildPrintCss(
            printPageSizeCss = "297mm 210mm",
            margins = EditorMargins(top = 30, right = 20, bottom = 30, left = 20),
            fontFamilyCss = "'Noto Serif JP', serif",
            fontSize = 20
        )

        // 用紙サイズと上下30px・左右20pxの余白が含まれること
        assertTrue(css.contains("@page { size: 297mm 210mm; margin: 0; }"))
        assertTrue(css.contains("padding: 30px 20px 30px 20px;"))

        // 本文段落は途中改ページを許可し、大きな左側空白を防ぐこと
        assertTrue(css.contains("#editor > div, #editor > p { break-inside: auto; orphans: 1; widows: 1; }"))
        assertFalse(css.contains("#editor > div, #editor > p, #editor > h1"))

        // 見出しとルビは途中で分断されないよう保護すること
        assertTrue(css.contains("#editor > h1, #editor > h2, #editor > h3, #editor > h4 { break-inside: avoid; break-after: avoid; }"))
        assertTrue(css.contains("#editor ruby { break-inside: avoid; }"))

        // 非推奨の page-break-inside を使用しないこと
        assertFalse(css.contains("page-break-inside"))
    }
}
