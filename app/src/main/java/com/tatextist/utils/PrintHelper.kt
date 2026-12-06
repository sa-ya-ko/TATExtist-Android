package com.tatextist.utils

import android.content.Context
import android.print.PrintAttributes
import android.print.PrintManager
import android.webkit.WebView
import com.tatextist.ui.EditorMargins
import com.tatextist.ui.PaperSize

object PrintHelper {

    /**
     * 印刷・PDF出力用の @media print CSS を構築する
     * 本文段落はページ境界で自然な列単位の改ページを許可し、見出しとルビのみ分断を防止する
     */
    fun buildPrintCss(
        printPageSizeCss: String,
        margins: EditorMargins,
        fontFamilyCss: String,
        fontSize: Int
    ): String {
        return "@media print { " +
            "@page { size: $printPageSizeCss; margin: 0; } " +
            "html, body { display: block; writing-mode: vertical-rl; direction: ltr; margin: 0; padding: 0; background-color: #ffffff; overflow: visible; } " +
            "#editor { display: block; writing-mode: vertical-rl; direction: ltr; box-sizing: border-box; margin: 0; padding: ${margins.top}px ${margins.right}px ${margins.bottom}px ${margins.left}px; background-color: #ffffff; color: #000000; font-family: $fontFamilyCss; font-size: ${fontSize}px; line-height: 2; outline: none; border: none; border-radius: 0; box-shadow: none; overflow: visible; word-break: break-all; white-space: pre-wrap; -webkit-print-color-adjust: exact; print-color-adjust: exact; } " +
            "#editor > div, #editor > p { break-inside: auto; orphans: 1; widows: 1; } " +
            "#editor > h1, #editor > h2, #editor > h3, #editor > h4 { break-inside: avoid; break-after: avoid; } " +
            "#editor ruby { break-inside: avoid; } " +
            ".highlight-all-rubies ruby { background-color: transparent; box-shadow: none; } " +
            "#editor ruby rt { color: #000000; } " +
            "#editor u { text-decoration-color: #000000; } " +
            "#editor .bullet-line { padding-top: 2.5em; text-indent: -1em; } " +
            "#editor h1, #editor h2, #editor h3, #editor h4 { margin: 0; padding: 0; font-weight: bold; display: block; } " +
            "#editor h1 { font-size: 1.75em; line-height: 1.6; } " +
            "#editor h2 { font-size: 1.4em; line-height: 1.6; } " +
            "#editor h3 { font-size: 1.2em; line-height: 1.7; } " +
            "#editor h4 { font-size: 1.1em; line-height: 1.8; } " +
            "#editor h1 ruby, #editor h2 ruby, #editor h3 ruby, #editor h4 ruby { font-size: inherit; } " +
            "}"
    }

    /**
     * PaperSizeに対応するMediaSizeの識別子（テストおよびCSS照合用）
     */
    fun getMediaSizeId(paperSize: PaperSize): String {
        return when (paperSize) {
            PaperSize.A4 -> "ISO_A4"
            PaperSize.B5 -> "JIS_B5"
            PaperSize.FIT -> "UNKNOWN_LANDSCAPE"
        }
    }

    /**
     * PaperSizeに対応するMediaSizeを取得する
     */
    fun getMediaSizeForPaper(paperSize: PaperSize): PrintAttributes.MediaSize {
        return when (paperSize) {
            PaperSize.A4 -> PrintAttributes.MediaSize.ISO_A4.asLandscape()
            PaperSize.B5 -> PrintAttributes.MediaSize.JIS_B5.asLandscape()
            PaperSize.FIT -> PrintAttributes.MediaSize.UNKNOWN_LANDSCAPE
        }
    }

    /**
     * 用紙サイズに応じたPrintAttributesを構築する
     */
    fun buildPrintAttributes(
        paperSize: PaperSize,
        builder: PrintAttributes.Builder = PrintAttributes.Builder()
    ): PrintAttributes {
        val mediaSize = getMediaSizeForPaper(paperSize)

        return builder
            .setMediaSize(mediaSize)
            .setColorMode(PrintAttributes.COLOR_MODE_COLOR)
            .setMinMargins(PrintAttributes.Margins.NO_MARGINS)
            .build()
    }

    /**
     * WebViewの縦書き原稿をシステム印刷ダイアログ（PDF出力）へ送信する
     */
    fun print(
        context: Context,
        webView: WebView,
        documentTitle: String,
        paperSize: PaperSize
    ): Boolean {
        val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager ?: return false
        val jobName = if (documentTitle.isNotBlank() && documentTitle != "名称未定") {
            "TATExtist - $documentTitle"
        } else {
            "TATExtist - 原稿"
        }

        val printAdapter = webView.createPrintDocumentAdapter(jobName)
        val printAttributes = buildPrintAttributes(paperSize)

        printManager.print(jobName, printAdapter, printAttributes)
        return true
    }
}
