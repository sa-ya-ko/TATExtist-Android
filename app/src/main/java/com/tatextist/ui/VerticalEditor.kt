package com.tatextist.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Rect
import android.view.ActionMode
import android.view.KeyCharacterMap
import android.view.KeyEvent
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import android.view.inputmethod.InputConnectionWrapper
import android.webkit.JavascriptInterface
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.viewinterop.AndroidView
import com.tatextist.utils.HtmlTextConverter

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun VerticalEditor(
    value: TextFieldValue,
    initialHtml: String = "",
    onValueChange: (TextFieldValue, String) -> Unit,
    rubyRequest: String? = null,
    onRubyApplied: () -> Unit = {},
    formatCommand: String? = null,
    onFormatApplied: () -> Unit = {},
    fontSize: Int = 20,
    fontFamily: EditorFontFamily = EditorFontFamily.SERIF,
    fontApplyRequest: FontApplyRequest? = null,
    onFontApplyConsumed: () -> Unit = {},
    onStyleDetected: (EditorFontFamily, Int) -> Unit = { _, _ -> },
    onFormatStateDetected: (Boolean, Boolean, Boolean, Boolean) -> Unit = { _, _, _, _ -> },
    onColorDetected: (String?) -> Unit = {},
    isRubyListActive: Boolean = false,
    targetRubyIndex: Int? = null,
    onRubyJumpConsumed: () -> Unit = {},
    indentRequest: Int? = null,
    onIndentConsumed: () -> Unit = {},
    indentWidth: Float = 0.0f,
    paperSize: PaperSize = PaperSize.FIT,
    margins: EditorMargins = EditorMargins(),
    documentTitle: String = "名称未定",
    printRequest: Long? = null,
    onPrintConsumed: () -> Unit = {},
    paragraphStyleRequest: ParagraphStyle? = null,
    onParagraphStyleConsumed: () -> Unit = {},
    onParagraphStyleDetected: (String?) -> Unit = {},
    showFontSettingsBottomSheet: Boolean = false,
    showRubyBottomSheet: Boolean = false,
    modifier: Modifier = Modifier
) {

    val defaultSurface = androidx.compose.material3.MaterialTheme.colorScheme.surface
    val defaultOnSurface = androidx.compose.material3.MaterialTheme.colorScheme.onSurface

    // Android 14+ コントラスト設定に応じたエディタ色の動的調整
    val context = androidx.compose.ui.platform.LocalContext.current
    val contrastLevel = remember { com.tatextist.utils.ContrastHelper.getContrastLevel(context) }
    val isDark = androidx.compose.foundation.isSystemInDarkTheme()

    val surfaceColor = when (contrastLevel) {
        com.tatextist.utils.ContrastLevel.HIGH -> if (isDark) androidx.compose.ui.graphics.Color.Black else androidx.compose.ui.graphics.Color.White
        else -> defaultSurface
    }
    val onSurfaceColor = when (contrastLevel) {
        com.tatextist.utils.ContrastLevel.HIGH -> if (isDark) androidx.compose.ui.graphics.Color.White else androidx.compose.ui.graphics.Color.Black
        else -> defaultOnSurface
    }

    val surfaceColorCss = String.format("#%06X", 0xFFFFFF and surfaceColor.toArgb())
    val textColorCss = String.format("#%06X", 0xFFFFFF and onSurfaceColor.toArgb())
    val fontFamilyCss = if (fontFamily == EditorFontFamily.SERIF) "serif, 'Noto Serif JP'" else "sans-serif, 'Noto Sans JP'"
    val paperClass = when (paperSize) {
        PaperSize.A4 -> "paper-a4"
        PaperSize.B5 -> "paper-b5"
        PaperSize.FIT -> "paper-fit"
    }
    val printPageSizeCss = when (paperSize) {
        PaperSize.A4 -> "297mm 210mm"
        PaperSize.B5 -> "257mm 182mm"
        PaperSize.FIT -> "auto landscape"
    }

    val lastHandledPrintIdRef = remember { arrayOf<Long?>(null) }
    val lastThemeSignatureRef = remember { arrayOf<String?>(null) }
    val lastBottomSheetOpenRef = remember { arrayOf(false) }
    val lastRubySheetOpenRef = remember { arrayOf(false) }

    // WebViewとComposeのテキスト状態を同期するための変数（ループ防止用）
    // mutableStateOfを使うと不要な再描画が走り、IMEの漢字変換（コンポジション）が強制終了されるため、配列で状態を持たせます
    val lastKnownTextRef = remember { arrayOf(value.text) }
    val lastHandledRequestIdRef = remember { arrayOf<Long?>(null) }
    val lastHandledRubyRequestRef = remember { arrayOf<String?>(null) }
    val isInternalUpdateRef = remember { arrayOf(false) }

    // 3. ComposeとWebViewの通信（ブリッジ）
    val jsBridge = remember(onValueChange, onStyleDetected, onFormatStateDetected, onColorDetected) {
        object {
            // メインスレッド（UI操作担当）に処理を委譲するためのハンドラー
            private val handler = android.os.Handler(android.os.Looper.getMainLooper())
            
            @JavascriptInterface
            fun onTextChanged(newHtml: String) {
                // WebViewの裏方スレッドから呼ばれるため、handlerを使ってメインスレッドで実行させる
                handler.post {
                    val plainText = HtmlTextConverter.convertFromHtml(newHtml)
                    lastKnownTextRef[0] = plainText // WebViewからの更新を記録（再描画はトリガーしない）
                    isInternalUpdateRef[0] = true
                    onValueChange(TextFieldValue(text = plainText), newHtml)
                }
            }

            @JavascriptInterface
            fun onSelectionStyle(familyStr: String, sizePx: Int) {
                handler.post {
                    val family = if (familyStr.contains("sans-serif")) EditorFontFamily.SANS_SERIF else EditorFontFamily.SERIF
                    onStyleDetected(family, sizePx)
                }
            }

            @JavascriptInterface
            fun onFormatState(isBold: Boolean, isItalic: Boolean, isUnderline: Boolean, isBullet: Boolean) {
                handler.post {
                    onFormatStateDetected(isBold, isItalic, isUnderline, isBullet)
                }
            }

            @JavascriptInterface
            fun onSelectionColor(hexColor: String?) {
                handler.post {
                    val color = if (hexColor.isNullOrEmpty() || hexColor == "null") null else hexColor
                    onColorDetected(color)
                }
            }

            @JavascriptInterface
            fun onParagraphStyle(tagName: String?) {
                handler.post {
                    onParagraphStyleDetected(tagName)
                }
            }
        }
    }

    // 2. WebView用エディタの実装（縦書きカーソル補正・フローティングメニュー重なり防止対応）
    AndroidView(
        modifier = modifier.fillMaxSize(),
        factory = { viewContext ->
            VerticalWritingWebView(viewContext).apply {
                // デバッグビルド時のみ WebView のリモートデバッグを有効化（リリースビルドでは自動で無効）
                WebView.setWebContentsDebuggingEnabled(com.tatextist.BuildConfig.DEBUG)
                
                // 背景色をComposeのsurfaceColorと同期
                setBackgroundColor(surfaceColor.toArgb())
                
                settings.apply {
                    javaScriptEnabled = true
                    builtInZoomControls = false
                    displayZoomControls = false
                    domStorageEnabled = true
                }
                
                isFocusable = true
                isFocusableInTouchMode = true
                
                addJavascriptInterface(jsBridge, "AndroidBridge")
                webViewClient = WebViewClient()
                
                // 縦書きエディタ用のHTMLテンプレート
                val initialContent = if (initialHtml.isNotBlank()) {
                    initialHtml
                } else {
                    val converted = HtmlTextConverter.convertToHtml(value.text)
                    if (converted.isNotBlank()) converted else "<div><br></div>"
                }
                val initialPrintCss = com.tatextist.utils.PrintHelper.buildPrintCss(
                    printPageSizeCss = printPageSizeCss,
                    margins = margins,
                    fontFamilyCss = fontFamilyCss,
                    fontSize = fontSize
                )
                val html = """
                    <!DOCTYPE html>
                    <html>
                    <head>
                        <meta charset="utf-8">
                        <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no">
                        <style>
                            /* 共通スタイル: 文字装飾・ルビ */
                            rt {
                                font-weight: normal;
                                font-style: normal;
                                text-decoration: none;
                                -webkit-user-select: none;
                                user-select: none;
                                pointer-events: none;
                            }

                            /* 画面表示時のレイアウト基本設定 */
                            @media screen {
                                html, body {
                                    margin: 0;
                                    padding: 0;
                                    width: 100vw;
                                    overflow: hidden;
                                }
                                body {
                                    display: flex;
                                    justify-content: center;
                                    align-items: center;
                                    height: 100vh;
                                    box-sizing: border-box;
                                }
                                #editor {
                                    writing-mode: vertical-rl;
                                    box-sizing: border-box;
                                    font-size: 20px;
                                    line-height: 2;
                                    font-family: $fontFamilyCss;
                                    outline: none;
                                    overflow-x: auto;
                                    overflow-y: hidden;
                                    word-break: break-all;
                                    white-space: pre-wrap;
                                    transition: background-color 0.25s ease-out, color 0.25s ease-out;
                                }
                                #editor.paper-fit {
                                    width: 100vw;
                                    height: 100vh;
                                    box-shadow: none;
                                    border: none;
                                    border-radius: 0;
                                }
                                #editor.paper-a4 {
                                    height: calc(100vh - 32px);
                                    aspect-ratio: 297 / 210;
                                    border-radius: 6px;
                                    border: 1px solid rgba(128, 128, 128, 0.25);
                                    box-shadow: 0 4px 20px rgba(0, 0, 0, 0.12);
                                }
                                #editor.paper-b5 {
                                    height: calc(100vh - 32px);
                                    aspect-ratio: 257 / 182;
                                    border-radius: 6px;
                                    border: 1px solid rgba(128, 128, 128, 0.25);
                                    box-shadow: 0 4px 20px rgba(0, 0, 0, 0.12);
                                }
                                .highlight-all-rubies ruby {
                                    background-color: rgba(255, 235, 59, 0.45);
                                    border-radius: 4px;
                                    box-shadow: 0 0 0 2px rgba(255, 235, 59, 0.45);
                                }
                                #editor ruby rt {
                                    color: $textColorCss;
                                }
                                #editor u {
                                    text-decoration-color: $textColorCss;
                                }
                                #editor .bullet-line {
                                    padding-top: 2.5em;
                                    text-indent: -1em;
                                }
                                #editor h1, #editor h2, #editor h3, #editor h4 {
                                    margin: 0;
                                    padding: 0;
                                    font-weight: bold;
                                    display: block;
                                }
                                #editor h1 { font-size: 1.75em; line-height: 1.6; }
                                #editor h2 { font-size: 1.4em; line-height: 1.6; }
                                #editor h3 { font-size: 1.2em; line-height: 1.7; }
                                #editor h4 { font-size: 1.1em; line-height: 1.8; }
                                #editor h1 ruby, #editor h2 ruby, #editor h3 ruby, #editor h4 ruby {
                                    font-size: inherit;
                                }
                            }
                        </style>
                        <style id="dynamic-editor-style">
                            @media screen {
                                html, body {
                                    background-color: $surfaceColorCss;
                                }
                                #editor {
                                    background-color: $surfaceColorCss;
                                    color: $textColorCss;
                                    padding: ${margins.top}px ${margins.right}px ${margins.bottom}px ${margins.left}px;
                                }
                            }
                            $initialPrintCss
                        </style>
                    </head>
                    <body>
                        <div id="editor" class="$paperClass" contenteditable="true">$initialContent</div>
                        <script>
                            const editor = document.getElementById('editor');
                            
                            // 高さをブラウザの物理ピクセルに合わせて絶対固定する関数（Flexboxバグ回避用）
                            function setHeight() {
                                const h = window.innerHeight;
                                document.body.style.height = h + 'px';
                                if (editor.classList.contains('paper-a4') || editor.classList.contains('paper-b5')) {
                                    editor.style.height = Math.max(100, h - 32) + 'px';
                                } else {
                                    editor.style.height = h + 'px';
                                }
                            }
                            // 起動時とリサイズ（キーボード表示等）時に高さを再計算
                            setHeight();
                            window.addEventListener('resize', setHeight);

                            // カーソルが指定要素（主に <ruby>）の先頭（手前に文字がない0文字目）にあるか判定する関数
                            function isCaretAtStartOfElement(containerEl, node, offset) {
                                if (!containerEl || !node || offset !== 0) return false;
                                if (node === containerEl) return true;
                                var n = node;
                                while (n && n !== containerEl) {
                                    var prev = n.previousSibling;
                                    while (prev) {
                                        if ((prev.textContent || '').replace(/\u200B/g, '').length > 0) return false;
                                        prev = prev.previousSibling;
                                    }
                                    n = n.parentNode;
                                }
                                return n === containerEl;
                            }

                            // ルビ先頭にカーソルがある状態でスペース（インデント）を挿入する際、<ruby>の外側（直前）へ挿入する関数
                            window.insertSpacesOutsideRubyIfNeeded = function(spaces) {
                                var sel = window.getSelection();
                                if (sel && sel.rangeCount > 0 && sel.isCollapsed) {
                                    var range = sel.getRangeAt(0);
                                    var startNode = range.startContainer;
                                    var startOff = range.startOffset;
                                    var el = (startNode.nodeType === 3) ? startNode.parentElement : startNode;
                                    var insideRuby = el ? el.closest('ruby') : null;
                                    if (insideRuby && editor.contains(insideRuby) && isCaretAtStartOfElement(insideRuby, startNode, startOff)) {
                                        var prev = insideRuby.previousSibling;
                                        var targetTextNode;
                                        if (prev && prev.nodeType === 3) {
                                            prev.nodeValue = (prev.nodeValue || '') + spaces;
                                            targetTextNode = prev;
                                        } else {
                                            targetTextNode = document.createTextNode(spaces);
                                            insideRuby.parentNode.insertBefore(targetTextNode, insideRuby);
                                        }
                                        var newRange = document.createRange();
                                        newRange.setStart(targetTextNode, targetTextNode.nodeValue.length);
                                        newRange.collapse(true);
                                        sel.removeAllRanges();
                                        sel.addRange(newRange);
                                        window.lastCaretRange = newRange.cloneRange();
                                        window.savedRange = newRange.cloneRange();
                                        return true;
                                    }
                                }
                                document.execCommand('insertText', false, spaces);
                                return false;
                            };

                            editor.addEventListener('input', function(e) {
                                // ルビ（<ruby>）の親文字先頭に混入した空白（インデント等）を<ruby>の外側（直前）へ移動して、ふりがなとのズレを防ぐ
                                var selForRubySpace = window.getSelection();
                                var caretWasInMovedSpace = false;
                                var movedSpaceNode = null;
                                var rubiesForSpace = editor.querySelectorAll('ruby');
                                rubiesForSpace.forEach(function(rb) {
                                    var firstChild = rb.firstChild;
                                    while (firstChild && firstChild.nodeType === 1 && firstChild.nodeName.toUpperCase() !== 'RT') {
                                        firstChild = firstChild.firstChild;
                                    }
                                    if (firstChild && firstChild.nodeType === 3) {
                                        var val = firstChild.nodeValue || '';
                                        var m = val.match(/^[ 　]+/);
                                        if (m) {
                                            var leadingSpaces = m[0];
                                            var curSelNode = (selForRubySpace && selForRubySpace.rangeCount > 0) ? selForRubySpace.anchorNode : null;
                                            var curSelOff = (selForRubySpace && selForRubySpace.rangeCount > 0) ? selForRubySpace.anchorOffset : 0;
                                            var isCaretHere = (curSelNode === firstChild && curSelOff <= leadingSpaces.length);

                                            firstChild.nodeValue = val.substring(leadingSpaces.length);
                                            var prev = rb.previousSibling;
                                            var spaceNode;
                                            if (prev && prev.nodeType === 3) {
                                                prev.nodeValue = (prev.nodeValue || '') + leadingSpaces;
                                                spaceNode = prev;
                                            } else {
                                                spaceNode = document.createTextNode(leadingSpaces);
                                                rb.parentNode.insertBefore(spaceNode, rb);
                                            }
                                            if (isCaretHere) {
                                                caretWasInMovedSpace = true;
                                                movedSpaceNode = spaceNode;
                                            }
                                        }
                                    }
                                });
                                if (caretWasInMovedSpace && movedSpaceNode && selForRubySpace) {
                                    var fixRange = document.createRange();
                                    fixRange.setStart(movedSpaceNode, movedSpaceNode.nodeValue.length);
                                    fixRange.collapse(true);
                                    selForRubySpace.removeAllRanges();
                                    selForRubySpace.addRange(fixRange);
                                    window.lastCaretRange = fixRange.cloneRange();
                                    window.savedRange = fixRange.cloneRange();
                                }

                                // 親文字（漢字部分）が消去されて空になった孤立 ruby タグをクリーンアップ
                                var rubies = editor.querySelectorAll('ruby');
                                rubies.forEach(function(rb) {
                                    var clone = rb.cloneNode(true);
                                    var rts = clone.querySelectorAll('rt');
                                    rts.forEach(function(rt) { rt.remove(); });
                                    var baseText = clone.textContent.replace(/\u200B/g, '').trim();
                                    if (baseText.length === 0) {
                                        rb.remove();
                                    }
                                });

                                // 文字を消して中身が空になった装飾タグ（u, b, i等）をクリーンアップ
                                var emptyTags = editor.querySelectorAll('u, b, i, strong, em');
                                emptyTags.forEach(function(tag) {
                                    var text = tag.textContent.replace(/\u200B/g, '').trim();
                                    if (text.length === 0) {
                                        tag.remove();
                                    }
                                });

                                // キーボード削除等で先頭の中点「・」が消えた行から bullet-line クラスを即座に外し、余計な字下げが残らないようにする
                                var bulletLines = editor.querySelectorAll('.bullet-line');
                                bulletLines.forEach(function(bl) {
                                    var blText = (bl.textContent || '').replace(/\u200B/g, '');
                                    if (!/^[ 　]*・/.test(blText)) {
                                        bl.classList.remove('bullet-line');
                                    }
                                });

                                AndroidBridge.onTextChanged(editor.innerHTML);
                            });

                            // クリップボードへのコピー・カット処理（ルビ構造の完全保持）
                            function handleRubyCopy(e) {
                                var sel = window.getSelection();
                                if (!sel || !sel.rangeCount || sel.isCollapsed) return false;

                                var range = sel.getRangeAt(0);
                                var container = document.createElement('div');

                                // 選択範囲の開始または終了ノードが <ruby> の内側にあるかチェック
                                var startNode = range.startContainer;
                                var startEl = (startNode.nodeType === 3) ? startNode.parentElement : startNode;
                                var rubyParent = startEl ? startEl.closest('ruby') : null;

                                if (rubyParent && editor.contains(rubyParent)) {
                                    // ルビ文字そのもの（またはルビの内側の親文字・ふりがな）を選択してコピーした場合
                                    // ルビ要素全体をコピー対象にする
                                    container.appendChild(rubyParent.cloneNode(true));
                                } else {
                                    // 複数要素・通常の選択範囲
                                    container.appendChild(range.cloneContents());
                                }

                                var rubies = container.querySelectorAll('ruby');
                                if (rubies.length > 0) {
                                    var htmlData = container.innerHTML;

                                    // text/plain 用に <ruby> を青空文庫形式 |親文字《ルビ》 に置換
                                    rubies.forEach(function(rb) {
                                        var rt = rb.querySelector('rt');
                                        var rtText = rt ? rt.textContent.replace(/\u200B/g, '').trim() : '';
                                        var cloneRb = rb.cloneNode(true);
                                        var cloneRts = cloneRb.querySelectorAll('rt');
                                        cloneRts.forEach(function(r) { r.remove(); });
                                        var baseText = cloneRb.textContent.replace(/\u200B/g, '').trim();

                                        var aozoraText = (baseText.length > 0 && rtText.length > 0)
                                            ? ('|' + baseText + '《' + rtText + '》')
                                            : baseText;
                                        var textNode = document.createTextNode(aozoraText);
                                        rb.parentNode.replaceChild(textNode, rb);
                                    });

                                    var plainText = container.textContent.replace(/\u200B/g, '');

                                    if (e.clipboardData) {
                                        e.clipboardData.setData('text/html', htmlData);
                                        e.clipboardData.setData('text/plain', plainText);
                                        e.preventDefault();
                                        return true;
                                    }
                                }
                                return false;
                            }

                            editor.addEventListener('copy', function(e) {
                                handleRubyCopy(e);
                            });

                            editor.addEventListener('cut', function(e) {
                                if (handleRubyCopy(e)) {
                                    var sel = window.getSelection();
                                    if (sel && sel.rangeCount) {
                                        sel.getRangeAt(0).deleteContents();
                                        AndroidBridge.onTextChanged(editor.innerHTML);
                                    }
                                }
                            });

                            // クリップボードからの貼り付け処理（ルビの完全復元・青空文庫形式からの自動変換）
                            editor.addEventListener('paste', function(e) {
                                if (!e.clipboardData) return;

                                var htmlData = e.clipboardData.getData('text/html');
                                var plainData = e.clipboardData.getData('text/plain');

                                var rubyHtmlToInsert = null;

                                if (htmlData && /<ruby\b[^>]*>/i.test(htmlData)) {
                                    // 1. クリップボードにHTMLがあり、かつ <ruby> が含まれている場合
                                    var tempDiv = document.createElement('div');
                                    tempDiv.innerHTML = htmlData;
                                    rubyHtmlToInsert = tempDiv.innerHTML;
                                } else if (plainData && /\|.+?《.+?》/.test(plainData)) {
                                    // 2. プレーンテキスト内に青空文庫形式 |漢字《かんじ》 が含まれている場合
                                    rubyHtmlToInsert = plainData.replace(/\|(.+?)《(.+?)》/g, '<ruby>$1<rt>$2</rt></ruby>');
                                    rubyHtmlToInsert = rubyHtmlToInsert.replace(/\r?\n/g, '<br>');
                                }

                                if (rubyHtmlToInsert !== null) {
                                    e.preventDefault();
                                    document.execCommand('insertHTML', false, rubyHtmlToInsert);
                                    AndroidBridge.onTextChanged(editor.innerHTML);
                                }
                            });

                            // インデント幅に応じたスペース文字列（全角＋半角）を生成する関数
                            function getIndentSpaces(w) {
                                if (w <= 0) return '';
                                var full = Math.floor(w);
                                var hasHalf = (w - full) >= 0.4;
                                return "　".repeat(full) + (hasHalf ? " " : "");
                            }

                            // キャレットが行（editor直下のブロック要素またはdiv要素内）の絶対的な先頭（手前に空白も含めて文字が一切ない位置）にあるかを判定する関数
                            function isCaretAtLineStart(node, offset) {
                                if (!node) return false;
                                if (node === editor) {
                                    return offset === 0;
                                }
                                // 要素ノードの場合（空のdivなど）
                                if (node.nodeType === 1) {
                                    if (offset === 0) {
                                        // 手前の兄弟ノードにテキストがないかチェック
                                        var prev = node.previousSibling;
                                        while (prev) {
                                            if ((prev.textContent || '').length > 0) return false;
                                            prev = prev.previousSibling;
                                        }
                                        return true;
                                    }
                                    var textBefore = (node.textContent || '').substring(0, offset);
                                    return textBefore.length === 0;
                                }
                                // テキストノードの場合: 手前に空白も含めて一切文字がないこと（オフセットが0であること）
                                if (node.nodeType === 3) {
                                    if (offset > 0) return false;
                                    
                                    // オフセットが0の場合、親行要素までの手前の兄弟ノードにテキストが存在しないか確認
                                    var cur = node;
                                    while (cur && cur.parentElement !== editor && cur.parentElement) {
                                        var prev = cur.previousSibling;
                                        while (prev) {
                                            if ((prev.textContent || '').length > 0) return false;
                                            prev = prev.previousSibling;
                                        }
                                        cur = cur.parentElement;
                                    }
                                    if (cur && cur.parentElement === editor) {
                                        var prev = cur.previousSibling;
                                        while (prev) {
                                            var prevTag = prev.nodeName.toUpperCase();
                                            if (prevTag === 'DIV' || prevTag === 'P' || prevTag === 'BR' || prevTag.startsWith('H')) break;
                                            if ((prev.textContent || '').length > 0) return false;
                                            prev = prev.previousSibling;
                                        }
                                    }
                                    return true;
                                }
                                return false;
                            }

                            // スマホのIME（ソフトウェアキーボード）でのスペース入力および改行を捕捉
                            editor.addEventListener('beforeinput', function(e) {
                                if (e && e.inputType && e.inputType.indexOf('insert') === 0) {
                                    window.isTypingInput = true;
                                }
                                var width = (window.indentWidth !== undefined) ? window.indentWidth : 0;
                                if (width > 0 && (e.data === ' ' || e.data === '　')) {
                                    var sel = window.getSelection();
                                    if (sel.rangeCount > 0 && sel.isCollapsed) {
                                        var range = sel.getRangeAt(0);
                                        var isAtLineStart = isCaretAtLineStart(range.startContainer, range.startOffset);
                                        if (isAtLineStart) {
                                            e.preventDefault();
                                            window.isTypingInput = false;
                                            var spaces = getIndentSpaces(width);
                                            window.insertSpacesOutsideRubyIfNeeded(spaces);
                                            AndroidBridge.onTextChanged(editor.innerHTML);
                                            if (window.saveHistory) window.saveHistory();
                                        }
                                    }
                                } else if (e.inputType === 'insertParagraph' || e.inputType === 'insertLineBreak') {
                                    // スマホキーボードの改行キー（↩）押下時
                                    e.preventDefault();
                                    window.isTypingInput = false;
                                    performEnterSplit();
                                }
                            });
                            
                            // ユーザーがエディタを手動タップした時：過去に保存された古い選択範囲をクリアして別箇所への誤適用（ルビ誤爆等）を防ぐ
                            editor.addEventListener('pointerdown', function() {
                                window.frozenSelection = null;
                                window.lastSelectionRange = null;
                            });

                            // ユーザーが文字選択を終えて指を離した瞬間に最新の選択範囲を確定・保存
                            editor.addEventListener('pointerup', function() {
                                var sel = window.getSelection();
                                if (sel && sel.rangeCount > 0) {
                                    var r = sel.getRangeAt(0);
                                    window.savedRange = r.cloneRange();
                                    window.lastCaretRange = r.cloneRange();
                                    if (!sel.isCollapsed) {
                                        window.frozenSelection = r.cloneRange();
                                        window.lastSelectionRange = r.cloneRange();
                                    } else {
                                        window.frozenSelection = null;
                                        window.lastSelectionRange = null;
                                    }
                                }
                            });

                            // ボトムシート（スタイル／ルビ）を開く瞬間に現在のライブ選択状態を確定・同期する関数
                            window.snapshotSelectionForBottomSheet = function() {
                                var sel = window.getSelection();
                                if (sel && sel.rangeCount > 0) {
                                    var r = sel.getRangeAt(0);
                                    if (editor.contains(r.startContainer)) {
                                        window.savedRange = r.cloneRange();
                                        window.lastCaretRange = r.cloneRange();
                                        if (!sel.isCollapsed) {
                                            window.frozenSelection = r.cloneRange();
                                            window.lastSelectionRange = r.cloneRange();
                                        } else {
                                            window.frozenSelection = null;
                                            window.lastSelectionRange = null;
                                        }
                                    }
                                }
                                window.checkAndReportFormatState && window.checkAndReportFormatState(true);
                            };

                            window.savedRange = null;
                            window.lastSelectionRange = null;
                            window.ignoreSelectionChange = false;
                            window.isFormatting = false;
                            window.pendingTypingStyle = null;
                            window.isComposing = false;
                            window.isTypingInput = false;
                            window.lastComposingData = '';

                            // キャレット位置（範囲選択なし）で事前指定されたサイズ・書体・色を、直後に入力確定した文字へ標準DOM(<span>)で適用する関数
                            window.applyPendingTypingStyle = function(insertedText) {
                                var ps = window.pendingTypingStyle;
                                if (!ps || !insertedText || insertedText.length === 0) return false;
                                var sel = window.getSelection();
                                if (!sel || sel.rangeCount === 0 || !sel.isCollapsed) return false;

                                var range = sel.getRangeAt(0);
                                var node = range.startContainer;
                                var off = range.startOffset;
                                if (node.nodeType === 1 && off > 0 && node.childNodes[off - 1] && node.childNodes[off - 1].nodeType === 3) {
                                    node = node.childNodes[off - 1];
                                    off = (node.nodeValue || '').length;
                                }
                                if (!node || node.nodeType !== 3 || !editor.contains(node) || off <= 0) return false;

                                // 変換キャンセル等で実際には文字が増えていない場合は誤適用を防ぐ
                                if (node === ps.anchorContainer && off <= ps.anchorOffset) return false;

                                var len = insertedText.length;
                                var startOff = Math.max(0, off - len);
                                var val = node.nodeValue || '';
                                if (val.substring(startOff, off) !== insertedText) return false;

                                // 入力された区間 [startOff, off] のみを splitText で切り出して <span> で包む
                                if (off < val.length) {
                                    node.splitText(off);
                                }
                                var targetNode = (startOff > 0) ? node.splitText(startOff) : node;

                                var span = document.createElement('span');
                                if (ps.fontSize) span.style.fontSize = ps.fontSize;
                                if (ps.fontFamily) span.style.fontFamily = ps.fontFamily;
                                if (ps.color === '__RESET__') {
                                    var coloredAnc = targetNode.parentElement ? targetNode.parentElement.closest('[style*="color"], font[color]') : null;
                                    if (coloredAnc && coloredAnc !== editor) {
                                        span.style.color = window.getComputedStyle(editor).color;
                                        span.setAttribute('data-color-reset', 'true');
                                    }
                                } else if (ps.color) {
                                    span.style.color = ps.color;
                                }

                                targetNode.parentNode.insertBefore(span, targetNode);
                                span.appendChild(targetNode);

                                // キャレットを <span> の末尾内側へ移動し、続く入力も同じスタイルを引き継げるようにする
                                var newRange = document.createRange();
                                newRange.setStart(targetNode, targetNode.nodeValue.length);
                                newRange.collapse(true);
                                sel.removeAllRanges();
                                sel.addRange(newRange);
                                window.lastCaretRange = newRange.cloneRange();
                                window.savedRange = newRange.cloneRange();
                                window.pendingTypingStyle = null;

                                AndroidBridge.onTextChanged(editor.innerHTML);
                                window.checkAndReportFormatState && window.checkAndReportFormatState(true);
                                if (window.saveHistory) window.saveHistory();
                                return true;
                            };

                            window.checkAndReportFormatState = function(force) {
                                if (!force && (window.ignoreSelectionChange || window.isFormatting)) return;
                                var sel = window.getSelection();
                                var range = (sel && sel.rangeCount > 0) ? sel.getRangeAt(0) : (window.savedRange || window.lastCaretRange);
                                if (!range) return;

                                // ユーザーが別の位置へキャレットを移動した（または範囲選択した）場合のみ事前指定スタイルを解除
                                if (!force && window.pendingTypingStyle && !window.isComposing && !window.isTypingInput && sel && sel.rangeCount > 0) {
                                    var curR = sel.getRangeAt(0);
                                    var psCheck = window.pendingTypingStyle;
                                    if (!curR.collapsed || curR.startContainer !== psCheck.anchorContainer || curR.startOffset !== psCheck.anchorOffset) {
                                        window.pendingTypingStyle = null;
                                    }
                                }

                                var node = range.startContainer;
                                // 範囲選択の開始点が手前テキストノードのちょうど末尾にある場合、実際の選択先（endContainer側）を基準にする
                                if (!range.collapsed && node.nodeType === 3 && range.startOffset === node.length && range.endContainer) {
                                    node = range.endContainer;
                                }
                                var el = (node.nodeType === 3) ? node.parentElement : node;
                                if (node.nodeType === 1) {
                                    var targetChild = (range.startOffset < node.childNodes.length) ? node.childNodes[range.startOffset] : node.lastChild;
                                    if (targetChild) {
                                        el = (targetChild.nodeType === 3) ? targetChild.parentElement : targetChild;
                                    }
                                }

                                var isBold = false;
                                var isItalic = false;
                                var isUnderline = false;
                                var isBullet = false;
                                if (el && editor.contains(el)) {
                                    var comp = window.getComputedStyle(el);
                                    // 範囲選択時のみ、実際に選択された部分（cloneContents）の内部にある装飾タグを検索する（段落内の別箇所の誤爆を防ぐ）
                                    var selectedFrag = (!range.collapsed) ? range.cloneContents() : null;
                                    isBold = (comp.fontWeight === 'bold' || parseInt(comp.fontWeight, 10) >= 600) || !!el.closest('b, strong') || !!(selectedFrag && selectedFrag.querySelector('b, strong'));
                                    isItalic = (comp.fontStyle === 'italic') || !!el.closest('i, em') || !!(selectedFrag && selectedFrag.querySelector('i, em'));
                                    isUnderline = (comp.textDecorationLine && comp.textDecorationLine.indexOf('underline') !== -1) || !!el.closest('u') || !!(selectedFrag && selectedFrag.querySelector('u'));

                                    var curLine = null;
                                    if (el === editor) {
                                        var childIdx = Math.min(range.startOffset, editor.childNodes.length - 1);
                                        curLine = (childIdx >= 0) ? editor.childNodes[childIdx] : null;
                                    } else {
                                        curLine = el;
                                        while (curLine && curLine.parentElement !== editor && curLine.parentElement) {
                                            curLine = curLine.parentElement;
                                        }
                                    }

                                    var lineText = curLine ? (curLine.textContent || '') : '';
                                    isBullet = /^[ 　]*・/.test(lineText);

                                    var curTag = (curLine && curLine.tagName) ? curLine.tagName.toLowerCase() : 'p';
                                    AndroidBridge.onParagraphStyle(curTag);
                                }
                                AndroidBridge.onFormatState(isBold, isItalic, isUnderline, isBullet);

                                if (sel && sel.rangeCount > 0) {
                                    window.lastCaretRange = range.cloneRange();
                                    if (!sel.isCollapsed) {
                                        window.lastSelectionRange = range.cloneRange();
                                        window.frozenSelection = range.cloneRange();
                                    } else {
                                        window.lastSelectionRange = null;
                                        window.frozenSelection = null;
                                    }
                                    window.savedRange = range.cloneRange();
                                }

                                if (el && editor.contains(el)) {
                                    var comp = window.getComputedStyle(el);
                                    var family = (comp.fontFamily && (comp.fontFamily.toLowerCase().indexOf('sans-serif') !== -1 || comp.fontFamily.indexOf('Noto Sans') !== -1)) ? 'sans-serif' : 'serif';
                                    var size = parseInt(comp.fontSize, 10) || 20;

                                    // 文字色判定: 親要素に明示的な color 指定があるかチェック
                                    var colorEl = el.closest('[style*="color"], font[color]');
                                    var detectedHex = null;
                                    if (colorEl && colorEl !== editor && colorEl.getAttribute('data-color-reset') !== 'true') {
                                        var rawCol = colorEl.style.color || (colorEl.tagName.toLowerCase() === 'font' ? colorEl.getAttribute('color') : null);
                                        if (rawCol) {
                                            var match = rawCol.match(/^rgb\((\d+),\s*(\d+),\s*(\d+)\)$/i);
                                            if (match) {
                                                var r = parseInt(match[1], 10).toString(16).padStart(2, '0');
                                                var g = parseInt(match[2], 10).toString(16).padStart(2, '0');
                                                var b = parseInt(match[3], 10).toString(16).padStart(2, '0');
                                                detectedHex = ('#' + r + g + b).toUpperCase();
                                            } else if (rawCol.startsWith('#')) {
                                                detectedHex = rawCol.toUpperCase();
                                            }
                                        }
                                    }

                                    // 入力前の予約スタイルが設定されている場合は、ボトムシート表示にもその設定値を優先反映する
                                    if (range.collapsed && window.pendingTypingStyle) {
                                        var psReport = window.pendingTypingStyle;
                                        if (psReport.fontFamilyKey) family = psReport.fontFamilyKey;
                                        if (psReport.fontSizeNum) size = psReport.fontSizeNum;
                                        if (psReport.color === '__RESET__') {
                                            detectedHex = null;
                                        } else if (psReport.color) {
                                            detectedHex = psReport.color.toUpperCase();
                                        }
                                    }

                                    AndroidBridge.onSelectionStyle(family, size);
                                    AndroidBridge.onSelectionColor(detectedHex);
                                }
                            };

                            document.addEventListener('selectionchange', function() {
                                window.checkAndReportFormatState();
                            });

                            // 日本語IME変換中はDOMを触らず、確定（compositionend）の瞬間に予約スタイルを適用
                            editor.addEventListener('compositionstart', function() {
                                window.isComposing = true;
                                window.lastComposingData = '';
                            });

                            editor.addEventListener('compositionupdate', function(e) {
                                window.lastComposingData = (e && typeof e.data === 'string') ? e.data : '';
                            });

                            editor.addEventListener('compositionend', function(e) {
                                window.isComposing = false;
                                var committedData = (e && typeof e.data === 'string' && e.data.length > 0) ? e.data : (window.lastComposingData || '');
                                window.lastComposingData = '';
                                window.isTypingInput = false;
                                if (window.pendingTypingStyle && committedData.length > 0) {
                                    window.applyPendingTypingStyle(committedData);
                                }
                            });

                            // 文字の入力・削除（Backspace等）の直後にも即座に箇条書きや装飾状態を再判定
                            editor.addEventListener('input', function(e) {
                                // スマホキーボードから行頭で全角スペースが入った際、設定幅（0.5字や2字等）と異なる場合は自動補正
                                var width = (window.indentWidth !== undefined) ? window.indentWidth : 0;
                                if (width > 0 && Math.abs(width - 1.0) >= 0.1 && e && (e.data === ' ' || e.data === '　' || e.inputType === 'insertText')) {
                                    var sel = window.getSelection();
                                    if (sel && sel.rangeCount > 0 && sel.isCollapsed) {
                                        var range = sel.getRangeAt(0);
                                        var node = range.startContainer;
                                        var offset = range.startOffset;
                                        // カーソル直前の文字が全角スペース「　」かつ行頭であるか
                                        if (node && node.nodeType === 3 && offset > 0) {
                                            var text = node.nodeValue || '';
                                            var charBefore = text.charAt(offset - 1);
                                            if (charBefore === '　') {
                                                var isStart = isCaretAtLineStart(node, offset - 1);
                                                if (isStart) {
                                                    // 通常の1字スペースを設定幅のスペース（0.5字なら半角、2字なら全角2つ）に差し替える
                                                    var targetSpaces = getIndentSpaces(width);
                                                    var newText = text.substring(0, offset - 1) + targetSpaces + text.substring(offset);
                                                    node.nodeValue = newText;
                                                    // キャレットを差し替えたスペースの直後へ移動
                                                    var newRange = document.createRange();
                                                    newRange.setStart(node, offset - 1 + targetSpaces.length);
                                                    newRange.collapse(true);
                                                    sel.removeAllRanges();
                                                    sel.addRange(newRange);
                                                    AndroidBridge.onTextChanged(editor.innerHTML);
                                                }
                                            }
                                        }
                                    }
                                }
                                // IME変換を伴わない直接入力（英数字・記号・直接確定）時に予約スタイルを適用
                                var isComp = !!(e && e.isComposing) || window.isComposing;
                                if (!isComp) {
                                    window.isTypingInput = false;
                                    if (window.pendingTypingStyle && e && typeof e.data === 'string' && e.data.length > 0) {
                                        var it = e.inputType || '';
                                        if (it === 'insertText' || it === 'insertFromComposition' || it === 'insertReplacementText' || it === '') {
                                            window.applyPendingTypingStyle(e.data);
                                        }
                                    }
                                }
                                window.checkAndReportFormatState();
                                if (window.saveHistory) window.saveHistory();
                            });

                            // --- アプリ側スナップショットUndo/Redo履歴管理（編集中セッション限定・上限50件） ---
                            window.editorUndoStack = [];
                            window.editorRedoStack = [];

                            // 編集セッション開始時（メモ読み込み・新規作成時）に履歴を初期化する関数
                            window.resetHistory = function() {
                                if (!editor) return;
                                window.editorUndoStack = [editor.innerHTML];
                                window.editorRedoStack = [];
                            };

                            window.saveHistory = function() {
                                if (!editor) return;
                                var currentHtml = editor.innerHTML;
                                if (window.editorUndoStack.length > 0 && window.editorUndoStack[window.editorUndoStack.length - 1] === currentHtml) {
                                    return; // 内容に変化がなければ二重保存しない
                                }
                                window.editorUndoStack.push(currentHtml);
                                if (window.editorUndoStack.length > 50) {
                                    window.editorUndoStack.shift(); // 最大50件保持
                                }
                                window.editorRedoStack = []; // 新しい操作が入ったらRedoスタックはクリア
                            };

                            // メモが開かれた直後の初期HTMLを編集セッションのスタート地点として確定
                            setTimeout(function() {
                                if (window.resetHistory) window.resetHistory();
                            }, 100);

                            window.indentWidth = $indentWidth;
                            window.bulletIndentWidth = 1.5;

                            // 共通改行処理（PCのEnterキーおよびスマホの↩キー両方で呼び出し）
                            function performEnterSplit() {
                                try {
                                    var sel = window.getSelection();
                                    if (!sel || !sel.rangeCount) return;
                                    var width = (window.indentWidth !== undefined) ? window.indentWidth : 0;
                                    var range = sel.getRangeAt(0);

                                    // 改行時は過去のテキスト選択・入力前予約スタイルをリセット
                                    window.frozenSelection = null;
                                    window.lastSelectionRange = null;
                                    window.pendingTypingStyle = null;

                                    // 選択範囲がある状態でEnterを押した場合は先に選択文字を削除
                                    if (!range.collapsed) {
                                        range.deleteContents();
                                    }

                                    var startNode = range.startContainer;
                                    var startOff = range.startOffset;

                                    // 【最優先処理】文字がまだ「箱（div）」に入っていないむき出しの状態の改行
                                    // ルビ（ruby）や複数の文字部品がエディタ直下に並んでいる場合もすべて回収して行を構築します
                                    var hasDirectText = false;
                                    for (var i = 0; i < editor.childNodes.length; i++) {
                                        var cn = editor.childNodes[i];
                                        if (cn.nodeType === 3 || cn.nodeName === 'RUBY') {
                                            hasDirectText = true;
                                            break;
                                        }
                                    }

                                    if (hasDirectText) {
                                        var indentSpaces = width > 0 ? getIndentSpaces(width) : '';
                                        var nodesBefore = [];
                                        var nodesAfter = [];
                                        var reachedCaret = false;

                                        // ルビタグの内部にカーソルがある場合、ルビ要素そのものを基準にする
                                        var effectiveStart = startNode;
                                        var startElForRuby = (startNode.nodeType === 3) ? startNode.parentElement : startNode;
                                        var directRuby = startElForRuby ? startElForRuby.closest('ruby') : null;
                                        if (directRuby && editor.contains(directRuby)) {
                                            effectiveStart = directRuby;
                                        }

                                        var childList = Array.prototype.slice.call(editor.childNodes);
                                        for (var ci = 0; ci < childList.length; ci++) {
                                            var child = childList[ci];
                                            if (!reachedCaret) {
                                                if (startNode === editor && ci === startOff) {
                                                    // エディタ直下の要素境界にカーソルがある場合、この要素以降を2行目へ送る
                                                    reachedCaret = true;
                                                    nodesAfter.push(child);
                                                } else if (child === effectiveStart || (child.contains && child.contains(effectiveStart))) {
                                                    reachedCaret = true;
                                                    if (child === startNode && startNode.nodeType === 3) {
                                                        // テキストノードの途中にカーソルがある場合は前後に2分割
                                                        if (startOff < startNode.length) {
                                                            var afterText = startNode.splitText(startOff);
                                                            nodesBefore.push(startNode);
                                                            nodesAfter.push(afterText);
                                                        } else {
                                                            nodesBefore.push(startNode);
                                                        }
                                                    } else if (directRuby && isCaretAtStartOfElement(child, startNode, startOff)) {
                                                        // ルビの先頭（親文字の0文字目）にカーソルがある場合はルビごと2行目へ送る
                                                        nodesAfter.push(child);
                                                    } else {
                                                        // ルビの途中または末尾の場合、その要素全体を1行目に格納
                                                        nodesBefore.push(child);
                                                    }
                                                } else {
                                                    // カーソルより手前の部品（ルビや文字）をすべて1行目に格納
                                                    nodesBefore.push(child);
                                                }
                                            } else {
                                                // カーソルより後ろの部品を2行目に格納
                                                nodesAfter.push(child);
                                            }
                                        }

                                        // 1行目の箱を作成して手前の部品を格納
                                        var div1 = document.createElement('div');
                                        nodesBefore.forEach(function(n) { div1.appendChild(n); });
                                        if (div1.childNodes.length === 0) {
                                            div1.appendChild(document.createElement('br'));
                                        }

                                        // 2行目の箱を作成してインデントと後ろの部品を格納
                                        var div2 = document.createElement('div');
                                        if (indentSpaces.length > 0) {
                                            div2.appendChild(document.createTextNode(indentSpaces));
                                        }
                                        nodesAfter.forEach(function(n) {
                                            if (n.nodeType === 3 && indentSpaces.length > 0) {
                                                n.textContent = n.textContent.replace(/^[ 　]+/, '');
                                            }
                                            if (n.textContent && n.textContent.length > 0) {
                                                div2.appendChild(n);
                                            } else if (n.nodeType === 1) {
                                                div2.appendChild(n);
                                            }
                                        });
                                        if (div2.childNodes.length === 0) {
                                            div2.appendChild(document.createElement('br'));
                                        }

                                        // エディタをクリアし、正しい順序（1行目→2行目）で配置
                                        editor.innerHTML = '';
                                        editor.appendChild(div1);
                                        editor.appendChild(div2);

                                        // カーソルを2行目のインデント末尾に移動
                                        var newRange = document.createRange();
                                        if (div2.firstChild && div2.firstChild.nodeType === 3) {
                                            newRange.setStart(div2.firstChild, Math.min(indentSpaces.length, div2.firstChild.length));
                                        } else {
                                            newRange.selectNodeContents(div2);
                                        }
                                        newRange.collapse(true);
                                        sel.removeAllRanges();
                                        sel.addRange(newRange);
                                        window.lastCaretRange = newRange.cloneRange();
                                        window.savedRange = newRange.cloneRange();

                                        AndroidBridge.onTextChanged(editor.innerHTML);
                                        window.checkAndReportFormatState();
                                        if (window.saveHistory) window.saveHistory();
                                        return;
                                    }

                                    // 現在の行ブロック（editor直下の子要素）を特定する
                                    var node = range.startContainer;
                                    var curLine = (node === editor) ? null : node;
                                    while (curLine && curLine.parentElement !== editor) {
                                        curLine = curLine.parentElement;
                                    }

                                    // エディタ直下にテキストノードや孤立要素がある場合、安全にdivでラップ
                                    if (curLine && curLine.nodeType === 3 && curLine.parentElement === editor) {
                                        var wrapDiv = document.createElement('div');
                                        editor.insertBefore(wrapDiv, curLine);
                                        wrapDiv.appendChild(curLine);
                                        curLine = wrapDiv;
                                    } else if (!curLine || curLine === editor) {
                                        var childIdx = (node === editor) ? range.startOffset : Array.prototype.indexOf.call(editor.childNodes, node);
                                        if (childIdx < 0) childIdx = 0;
                                        var existingChild = editor.childNodes[childIdx];
                                        if (existingChild && existingChild.nodeType === 3) {
                                            var wrapDiv = document.createElement('div');
                                            existingChild.replaceWith(wrapDiv);
                                            wrapDiv.appendChild(existingChild);
                                            curLine = wrapDiv;
                                        } else if (!existingChild) {
                                            curLine = document.createElement('div');
                                            curLine.appendChild(document.createElement('br'));
                                            editor.appendChild(curLine);
                                        } else {
                                            curLine = existingChild;
                                        }
                                    }

                                    var lineText = curLine.textContent || '';
                                    var isCurrentBullet = /^[ 　]*・/.test(lineText);
                                    var trimmedLine = lineText.trim();

                                    // 箇条書き記号「・」だけで中身が空の場合、箇条書きを終了して通常の行（設定幅のインデント付き）へ戻し、カーソルを再配置する
                                    if (isCurrentBullet && (trimmedLine === '・' || trimmedLine.length === 0)) {
                                        curLine.classList.remove('bullet-line');
                                        var exitIndent = width > 0 ? getIndentSpaces(width) : '';
                                        var exitRange = document.createRange();
                                        if (exitIndent.length > 0) {
                                            curLine.innerHTML = '';
                                            var exitIndentNode = document.createTextNode(exitIndent);
                                            curLine.appendChild(exitIndentNode);
                                            exitRange.setStart(exitIndentNode, exitIndentNode.nodeValue.length);
                                            exitRange.collapse(true);
                                        } else {
                                            curLine.innerHTML = '<br>';
                                            exitRange.selectNodeContents(curLine);
                                            exitRange.collapse(true);
                                        }
                                        sel.removeAllRanges();
                                        sel.addRange(exitRange);
                                        window.lastCaretRange = exitRange.cloneRange();
                                        window.savedRange = exitRange.cloneRange();
                                        AndroidBridge.onTextChanged(editor.innerHTML);
                                        window.checkAndReportFormatState(true);
                                        if (window.saveHistory) window.saveHistory();
                                        return;
                                    }

                                    // 新しい段落DIV要素を作成
                                    var newDiv = document.createElement('div');

                                    // 直前の行（curLine）およびカーソル位置の実際の要素に付いていたスタイルのみを次行へ引き継ぐ
                                    // （段落途中の無関係な 25px 要素などを querySelector で拾って伝染させない）
                                    if (curLine) {
                                        var caretNodeForStyle = range.startContainer;
                                        var caretElForStyle = (caretNodeForStyle && caretNodeForStyle.nodeType === 3) ? caretNodeForStyle.parentElement : caretNodeForStyle;
                                        if (caretElForStyle && !curLine.contains(caretElForStyle)) {
                                            caretElForStyle = curLine;
                                        }
                                        var famEl = caretElForStyle ? caretElForStyle.closest('[style*="font-family"]') : null;
                                        var sizeEl = caretElForStyle ? caretElForStyle.closest('[style*="font-size"]') : null;
                                        var colEl = caretElForStyle ? caretElForStyle.closest('[style*="color"]') : null;

                                        if (famEl && curLine.contains(famEl) && famEl !== editor && famEl.style.fontFamily) {
                                            newDiv.style.fontFamily = famEl.style.fontFamily;
                                        } else if (curLine.style.fontFamily) {
                                            newDiv.style.fontFamily = curLine.style.fontFamily;
                                        }
                                        if (sizeEl && curLine.contains(sizeEl) && sizeEl !== editor && !/^H[1-4]$/i.test(sizeEl.tagName) && sizeEl.style.fontSize) {
                                            newDiv.style.fontSize = sizeEl.style.fontSize;
                                        } else if (curLine.style.fontSize && !/^H[1-4]$/i.test(curLine.tagName)) {
                                            newDiv.style.fontSize = curLine.style.fontSize;
                                        }
                                        if (colEl && curLine.contains(colEl) && colEl !== editor && colEl.getAttribute('data-color-reset') !== 'true' && colEl.style.color) {
                                            newDiv.style.color = colEl.style.color;
                                        } else if (curLine.style.color) {
                                            newDiv.style.color = curLine.style.color;
                                        }
                                    }

                                    // 新しい行に適用するインデント幅および箇条書き中点の設定
                                    var indentToApply = '';
                                    if (isCurrentBullet) {
                                        newDiv.classList.add('bullet-line');
                                        newDiv.appendChild(document.createTextNode('・'));
                                    } else if (width > 0) {
                                        indentToApply = getIndentSpaces(width);
                                        newDiv.appendChild(document.createTextNode(indentToApply));
                                    }

                                    // キャレット位置の要素を安全に分割し、ルビ構造（親文字＋rt）を絶対に破壊しないよう保護
                                    var startNode = range.startContainer;
                                    var startOff = range.startOffset;

                                    // カーソルが ruby の内部（親文字や rt 要素の中）にあるか判定
                                    var el = (startNode.nodeType === 3) ? startNode.parentElement : startNode;
                                    var insideRuby = el ? el.closest('ruby') : null;

                                    var topSplitChild = null; // curLine の直下で分割の起点となる子要素

                                    if (insideRuby && curLine.contains(insideRuby)) {
                                        var cur = insideRuby;
                                        while (cur.parentElement && cur.parentElement !== curLine) {
                                            cur = cur.parentElement;
                                        }
                                        if (isCaretAtStartOfElement(cur, startNode, startOff)) {
                                            // ルビ（またはルビを含む要素）の先頭にカーソルがある場合は、ルビごと次の行へ移動する
                                            topSplitChild = cur;
                                        } else {
                                            // ルビの途中または末尾にカーソルがある場合は、ルビ要素を壊さず現在の行に残し、直後以降を次の行へ移動する
                                            topSplitChild = cur.nextSibling;
                                        }
                                    } else if (startNode.nodeType === 3) {
                                        // 通常のテキストノード内で改行された場合: splitText で安全に2分割
                                        var afterTextNode = startNode.splitText(startOff);

                                        // afterTextNode の祖先を curLine 直下まで遡る
                                        var cur = afterTextNode;
                                        while (cur.parentElement && cur.parentElement !== curLine) {
                                            cur = cur.parentElement;
                                        }
                                        topSplitChild = (cur === afterTextNode) ? afterTextNode : cur.nextSibling;
                                        // afterTextNode 自体が装飾インライン要素内にある場合、それを newDiv へ移す
                                        if (cur !== afterTextNode) {
                                            newDiv.appendChild(afterTextNode);
                                        }
                                    } else if (startNode.nodeType === 1) {
                                        // 要素ノードの境界で改行された場合
                                        var cur = (startOff < startNode.childNodes.length) ? startNode.childNodes[startOff] : null;
                                        if (cur) {
                                            while (cur.parentElement && cur.parentElement !== curLine) {
                                                cur = cur.parentElement;
                                            }
                                            topSplitChild = cur;
                                        }
                                    }

                                    // topSplitChild 以降の全兄弟ノード（後半の文章・ルビ・タグ）を順番に newDiv へ移動
                                    var sibling = topSplitChild;
                                    while (sibling) {
                                        var next = sibling.nextSibling;
                                        // 空のテキストノードや既存の余分な<br>は取り除いて移動
                                        if (sibling.nodeType === 1 && sibling.nodeName.toUpperCase() === 'BR' && !sibling.nextSibling) {
                                            sibling.remove();
                                        } else {
                                            newDiv.appendChild(sibling);
                                        }
                                        sibling = next;
                                    }

                                    // 後半テキストノードの先頭に余分な空白（改行位置に残った全角スペース等）があれば除去し、二重加算を防止
                                    if (indentToApply.length > 0 && newDiv.childNodes.length > 1) {
                                        var secondChild = newDiv.childNodes[1];
                                        if (secondChild && secondChild.nodeType === 3) {
                                            secondChild.nodeValue = secondChild.nodeValue.replace(/^[ 　]+/, '');
                                        }
                                    }

                                    // 現在の行（前半）に残った余分な末尾<br>をクリーン化
                                    var curLineBrs = curLine.querySelectorAll('br');
                                    if (curLineBrs.length > 1) {
                                        for (var b = 1; b < curLineBrs.length; b++) {
                                            curLineBrs[b].remove();
                                        }
                                    }

                                    // 現在の行（前半）が空になった場合（行頭でEnterを押した時など）は <br> を補完
                                    var remainingText = (curLine.textContent || '').replace(/\u200B/g, '');
                                    if (curLine.childNodes.length === 0 || remainingText.trim().length === 0) {
                                        curLine.innerHTML = '<br>';
                                    }

                                    // 新しい行（後半）が実質空文字の場合（行末でEnterを押した時など）は <br> を補完
                                    var newDivRawText = (newDiv.textContent || '').replace(/\u200B/g, '');
                                    var expectedPrefixLen = isCurrentBullet ? 1 : indentToApply.length;
                                    var hasActualText = newDivRawText.length > expectedPrefixLen;

                                    if (!hasActualText) {
                                        // 末尾に不要な連続brを作らないよう一度リセットして<br>を1つだけ配置
                                        if (indentToApply.length === 0 && !isCurrentBullet) {
                                            newDiv.innerHTML = '<br>';
                                        } else {
                                            // 箇条書きやインデントがある場合はそのまま（ブラウザが縦書きで行高さを維持）
                                        }
                                    }

                                    // 現在の行の直後に新しい段落を挿入（必ず新しいDIVとして左列に作成）
                                    if (curLine && curLine.nextSibling) {
                                        editor.insertBefore(newDiv, curLine.nextSibling);
                                    } else {
                                        editor.appendChild(newDiv);
                                    }

                                    // 新しい行へキャレットを確実に移動
                                    var newRange = document.createRange();
                                    if (newDiv.firstChild && newDiv.firstChild.nodeType === 3) {
                                        var targetOffset = isCurrentBullet ? 1 : indentToApply.length;
                                        newRange.setStart(newDiv.firstChild, Math.min(targetOffset, newDiv.firstChild.length));
                                        newRange.collapse(true);
                                    } else {
                                        newRange.selectNodeContents(newDiv);
                                        newRange.collapse(true);
                                    }
                                    sel.removeAllRanges();
                                    sel.addRange(newRange);
                                    window.lastCaretRange = newRange.cloneRange();
                                    window.savedRange = newRange.cloneRange();
                                    window.frozenSelection = null;
                                    window.lastSelectionRange = null;

                                    AndroidBridge.onTextChanged(editor.innerHTML);
                                    window.checkAndReportFormatState();
                                    if (window.saveHistory) window.saveHistory();
                                } catch (err) {
                                    console.error('performEnterSplit error:', err);
                                }
                        }

                            // キーボードによる字下げ・字上げ（Tab, Shift+Tab, Backspace, Delete, Enter）
                            editor.addEventListener('keydown', function(e) {
                                var sel = window.getSelection();
                                if (!sel.rangeCount) return;
                                var width = (window.indentWidth !== undefined) ? window.indentWidth : 0;
                                var bIndent = 1.5;

                                if (e.key === 'Enter') {
                                    e.preventDefault();
                                    performEnterSplit();
                                } else if ((e.key === ' ' || e.key === '　') && width > 0 && sel.isCollapsed) {
                                    // 物理キーボード等のスペースキー押下時
                                    var range = sel.getRangeAt(0);
                                    var isAtLineStart = isCaretAtLineStart(range.startContainer, range.startOffset);
                                    if (isAtLineStart) {
                                        e.preventDefault();
                                        var spaces = getIndentSpaces(width);
                                        window.insertSpacesOutsideRubyIfNeeded(spaces);
                                        AndroidBridge.onTextChanged(editor.innerHTML);
                                        if (window.saveHistory) window.saveHistory();
                                    }
                                } else if (e.key === 'Tab') {
                                    e.preventDefault();
                                    var tabWidth = width > 0 ? width : 1;
                                    if (e.shiftKey) {
                                        // Shift + Tab: 字上げ（手前の全角スペースを最大tabWidth文字削除）
                                        for (var i = 0; i < tabWidth; i++) {
                                            document.execCommand('delete', false, null);
                                        }
                                    } else {
                                        // Tab: 字下げ（全角スペースをtabWidth文字挿入）
                                        var spaces = "　".repeat(tabWidth);
                                        window.insertSpacesOutsideRubyIfNeeded(spaces);
                                    }
                                    AndroidBridge.onTextChanged(editor.innerHTML);
                                    if (window.saveHistory) window.saveHistory();
                                } else if (e.key === 'Backspace' && sel.isCollapsed && width > 0) {
                                    // Backspace: カーソル直前が全角スペースの場合、まとめてインデント幅分削除可能か判定
                                    var node = sel.anchorNode;
                                    var offset = sel.anchorOffset;
                                    if (node && node.nodeType === 3 && offset > 0) {
                                        var textBefore = node.nodeValue.substring(0, offset);
                                        // 直前の全角スペースの連続数をカウント
                                        var spaceCount = 0;
                                        for (var j = textBefore.length - 1; j >= 0; j--) {
                                            if (textBefore[j] === '　') {
                                                spaceCount++;
                                            } else {
                                                break;
                                            }
                                        }
                                        if (spaceCount >= width && width > 1) {
                                            e.preventDefault();
                                            for (var k = 0; k < width; k++) {
                                                document.execCommand('delete', false, null);
                                            }
                                            AndroidBridge.onTextChanged(editor.innerHTML);
                                        }
                                    }
                                } else if (e.key === 'Delete' && sel.isCollapsed && width > 0) {
                                    // Delete: カーソル直後が全角スペースの場合、まとめてインデント幅分削除可能か判定
                                    var node = sel.anchorNode;
                                    var offset = sel.anchorOffset;
                                    if (node && node.nodeType === 3 && offset < node.nodeValue.length) {
                                        var textAfter = node.nodeValue.substring(offset);
                                        var spaceCount = 0;
                                        for (var j = 0; j < textAfter.length; j++) {
                                            if (textAfter[j] === '　') {
                                                spaceCount++;
                                            } else {
                                                break;
                                            }
                                        }
                                        if (spaceCount >= width && width > 1) {
                                            e.preventDefault();
                                            for (var k = 0; k < width; k++) {
                                                document.execCommand('forwardDelete', false, null);
                                            }
                                            AndroidBridge.onTextChanged(editor.innerHTML);
                                        }
                                    }
                                }
                            });
                        </script>
                    </body>
                    </html>
                """.trimIndent()
                
                loadDataWithBaseURL(null, html, "text/html", "UTF-8", null)
            }
        },
        update = { webView ->
            // AndroidネイティブのWebView背景色を即座に更新
            webView.setBackgroundColor(surfaceColor.toArgb())

            // 余白・用紙・テーマ色・フォント設定・インデント幅のシグネチャを生成
            val themeSignature = "$surfaceColorCss-$textColorCss-${margins.top}-${margins.right}-${margins.bottom}-${margins.left}-$paperClass-$printPageSizeCss-$fontFamilyCss-$fontSize-$isRubyListActive-$indentWidth"
            if (themeSignature != lastThemeSignatureRef[0]) {
                lastThemeSignatureRef[0] = themeSignature

                val updatedPrintCssEscaped = com.tatextist.utils.PrintHelper.buildPrintCss(
                    printPageSizeCss = printPageSizeCss,
                    margins = margins,
                    fontFamilyCss = fontFamilyCss,
                    fontSize = fontSize
                )
                    .replace("\\", "\\\\")
                    .replace("'", "\\'")
                    .replace("\n", " ")

                val themeJs = """
                    window.indentWidth = $indentWidth;
                    var ed = document.getElementById('editor');
                    if (ed) {
                        ed.classList.remove('paper-fit', 'paper-a4', 'paper-b5');
                        ed.classList.add('$paperClass');
                        if (typeof setHeight === 'function') {
                            setHeight();
                        }
                        if ($isRubyListActive) {
                            ed.classList.add('highlight-all-rubies');
                        } else {
                            ed.classList.remove('highlight-all-rubies');
                        }
                    }
                    var dynamicStyleEl = document.getElementById('dynamic-editor-style');
                    if (dynamicStyleEl) {
                        dynamicStyleEl.textContent =
                            '@media screen { ' +
                                'html, body { background-color: $surfaceColorCss; } ' +
                                '#editor { background-color: $surfaceColorCss; color: $textColorCss; padding: ${margins.top}px ${margins.right}px ${margins.bottom}px ${margins.left}px; } ' +
                                '#editor ruby rt { color: $textColorCss; } ' +
                                '#editor u { text-decoration-color: $textColorCss; } ' +
                                '#editor .bullet-line { padding-top: 2.5em; text-indent: -1em; } ' +
                            '} ' +
                            '$updatedPrintCssEscaped';
                    }
                """.trimIndent()
                webView.evaluateJavascript(themeJs, null)
            }

            // ボトムシート（スタイル／ルビ）が開かれた瞬間に、最新の選択範囲・スタイル状態を即時同期
            if (showFontSettingsBottomSheet) {
                if (!lastBottomSheetOpenRef[0]) {
                    lastBottomSheetOpenRef[0] = true;
                    webView.evaluateJavascript("window.snapshotSelectionForBottomSheet && window.snapshotSelectionForBottomSheet();", null)
                }
            } else {
                lastBottomSheetOpenRef[0] = false
            }

            if (showRubyBottomSheet) {
                if (!lastRubySheetOpenRef[0]) {
                    lastRubySheetOpenRef[0] = true
                    webView.evaluateJavascript("window.snapshotSelectionForBottomSheet && window.snapshotSelectionForBottomSheet();", null)
                }
            } else {
                lastRubySheetOpenRef[0] = false
            }

            // ルビ一覧アイテムがタップされた時に、該当の <ruby> までスクロール移動する
            if (targetRubyIndex != null) {
                val jumpJs = """
                    var ed = document.getElementById('editor');
                    if (ed) {
                        var rubies = ed.querySelectorAll('ruby');
                        var idx = $targetRubyIndex;
                        if (rubies && rubies[idx]) {
                            rubies[idx].scrollIntoView({ behavior: 'smooth', block: 'center', inline: 'center' });
                        }
                    }
                """.trimIndent()
                webView.evaluateJavascript(jumpJs) {
                    onRubyJumpConsumed()
                }
            }
            
            if (fontApplyRequest != null && fontApplyRequest.id != lastHandledRequestIdRef[0]) {
                lastHandledRequestIdRef[0] = fontApplyRequest.id
                
                val targetFamilyCss = if ((fontApplyRequest.fontFamily ?: fontFamily) == EditorFontFamily.SERIF) "serif, 'Noto Serif JP'" else "sans-serif, 'Noto Sans JP'"
                val targetSize = fontApplyRequest.fontSize ?: fontSize
                val applyFamily = fontApplyRequest.fontFamily != null
                val applySize = fontApplyRequest.fontSize != null
                val targetColor = fontApplyRequest.textColor
                val applyColor = targetColor != null
                
                val js = """
                    (function() {
                        var curSel = window.getSelection();
                        var activeRange = (curSel && curSel.rangeCount > 0 && !curSel.isCollapsed) ? curSel.getRangeAt(0) : null;
                        var targetRange = activeRange || (window.frozenSelection && !window.frozenSelection.collapsed ? window.frozenSelection : null) || (window.savedRange && !window.savedRange.collapsed ? window.savedRange : null);

                        if (targetRange) {
                            var sel = window.getSelection();
                            sel.removeAllRanges();
                            sel.addRange(targetRange);
                            
                            ${if (applyFamily) """
                            document.execCommand('fontName', false, '__CUSTOM_FONT_FAMILY__');
                            var fonts = document.querySelectorAll('font[face="__CUSTOM_FONT_FAMILY__"]');
                            fonts.forEach(function(el) {
                                el.removeAttribute('face');
                                el.style.fontFamily = "$targetFamilyCss";
                            });
                            """ else ""}
                            
                            ${if (applySize) """
                            document.execCommand('fontSize', false, '7');
                            var fonts = document.querySelectorAll('font[size="7"], [style*="xxx-large"]');
                            fonts.forEach(function(el) {
                                el.removeAttribute('size');
                                el.style.fontSize = '${targetSize}px';
                            });
                            """ else ""}
                            
                            ${if (applyColor) """
                            if ('$targetColor'.length > 0) {
                                document.execCommand('foreColor', false, '$targetColor');
                                var colorFonts = document.querySelectorAll('font[color]');
                                colorFonts.forEach(function(el) {
                                    var col = el.getAttribute('color');
                                    el.removeAttribute('color');
                                    el.style.color = col;
                                });
                            } else {
                                // 文字色リセット: 選択範囲内の明示的な color 指定を除去
                                var colorSpans = document.querySelectorAll('#editor span[style*="color"], #editor font[color], #editor font[style*="color"]');
                                colorSpans.forEach(function(el) {
                                    if (sel.containsNode(el, true)) {
                                        el.style.color = '';
                                        el.removeAttribute('color');
                                        if (el.tagName.toLowerCase() === 'font' && !el.getAttribute('style') && !el.getAttribute('face') && !el.getAttribute('size')) {
                                            var p = el.parentNode;
                                            while (el.firstChild) { p.insertBefore(el.firstChild, el); }
                                            p.removeChild(el);
                                        }
                                    }
                                });
                            }
                            """ else ""}
                            
                            var rts = document.querySelectorAll('rt');
                            rts.forEach(function(rt) {
                                rt.style.fontSize = '';
                            });
                            
                            AndroidBridge.onTextChanged(document.getElementById('editor').innerHTML);
                            // 連続で操作できるよう、最新の選択範囲を維持
                            window.savedRange = targetRange.cloneRange();
                            window.frozenSelection = targetRange.cloneRange();
                            window.lastSelectionRange = targetRange.cloneRange();
                            window.pendingTypingStyle = null;
                            window.isFormatting = false;
                            window.ignoreSelectionChange = false;
                            window.checkAndReportFormatState && window.checkAndReportFormatState(true);
                            if (window.saveHistory) window.saveHistory();
                        } else {
                            // 範囲選択がない場合（1点キャレット、またはエディタが空の場合）
                            // 非推奨の execCommand('fontSize', '7') は使用せず、空行は行要素の style を直接更新し、
                            // すでに文字がある行は次に入力される文字へ標準DOM(<span>)で適用する
                            var ed = document.getElementById('editor');
                            if (ed) {
                                var curSelForCaret = window.getSelection();
                                var savedCaret = (curSelForCaret && curSelForCaret.rangeCount > 0 && ed.contains(curSelForCaret.getRangeAt(0).startContainer))
                                    ? curSelForCaret.getRangeAt(0).cloneRange()
                                    : (window.savedRange || window.lastCaretRange);
                                ed.focus();
                                if (savedCaret && ed.contains(savedCaret.startContainer)) {
                                    var restoreSel = window.getSelection();
                                    restoreSel.removeAllRanges();
                                    restoreSel.addRange(savedCaret);
                                }
                                var activeSel = window.getSelection();
                                var caretRange = (activeSel && activeSel.rangeCount > 0 && ed.contains(activeSel.getRangeAt(0).startContainer))
                                    ? activeSel.getRangeAt(0)
                                    : savedCaret;

                                // 現在の行ブロック要素（div / p / h1〜h4）を特定
                                var curLine = null;
                                if (caretRange) {
                                    var cNode = caretRange.startContainer;
                                    if (cNode === ed) {
                                        var cIdx = Math.min(caretRange.startOffset, ed.childNodes.length - 1);
                                        curLine = (cIdx >= 0) ? ed.childNodes[cIdx] : null;
                                    } else {
                                        curLine = cNode;
                                        while (curLine && curLine.parentElement !== ed && curLine.parentElement) {
                                            curLine = curLine.parentElement;
                                        }
                                    }
                                    if (curLine && curLine.nodeType !== 1) {
                                        curLine = null;
                                    }
                                }
                                var lineTag = (curLine && curLine.tagName) ? curLine.tagName.toUpperCase() : '';
                                var isLineBlock = (lineTag === 'DIV' || lineTag === 'P' || lineTag === 'H1' || lineTag === 'H2' || lineTag === 'H3' || lineTag === 'H4');

                                var isEditorEmpty = (ed.textContent || '').replace(/[\u200B 　]/g, '').length === 0;
                                var linePlain = isLineBlock ? (curLine.textContent || '').replace(/[\u200B 　]/g, '') : '';
                                var isLineEmpty = isLineBlock && (linePlain.length === 0 || linePlain === '・');

                                if (isEditorEmpty || isLineEmpty) {
                                    if (isEditorEmpty) {
                                        ${if (applyFamily) "ed.style.fontFamily = \"$targetFamilyCss\";" else ""}
                                        ${if (applySize) "ed.style.fontSize = '${targetSize}px';" else ""}
                                    }
                                    if (isLineBlock) {
                                        ${if (applyFamily) """
                                        curLine.style.fontFamily = "$targetFamilyCss";
                                        curLine.querySelectorAll('font, span').forEach(function(el) { el.style.fontFamily = ''; el.removeAttribute('face'); });
                                        """ else ""}
                                        ${if (applySize) """
                                        curLine.style.fontSize = '${targetSize}px';
                                        curLine.querySelectorAll('font, span').forEach(function(el) { el.style.fontSize = ''; el.removeAttribute('size'); });
                                        """ else ""}
                                        ${if (applyColor) """
                                        curLine.style.color = ('$targetColor'.length > 0) ? '$targetColor' : '';
                                        curLine.querySelectorAll('font, span').forEach(function(el) { el.style.color = ''; el.removeAttribute('color'); });
                                        """ else ""}
                                    }
                                    if (isEditorEmpty && !isLineBlock) {
                                        ${if (applyColor) """
                                        var psEmpty = window.pendingTypingStyle || {};
                                        psEmpty.color = ('$targetColor'.length > 0) ? '$targetColor' : '__RESET__';
                                        if (caretRange) {
                                            psEmpty.anchorContainer = caretRange.startContainer;
                                            psEmpty.anchorOffset = caretRange.startOffset;
                                        }
                                        window.pendingTypingStyle = psEmpty;
                                        """ else "window.pendingTypingStyle = null;"}
                                    } else {
                                        window.pendingTypingStyle = null;
                                    }
                                } else {
                                    // すでに本文がある行の途中・末尾で変更された場合は、次に入力される文字用の予約スタイルとして保持
                                    var ps = window.pendingTypingStyle || {};
                                    ${if (applyFamily) "ps.fontFamily = \"$targetFamilyCss\"; ps.fontFamilyKey = \"${if ((fontApplyRequest.fontFamily ?: fontFamily) == EditorFontFamily.SERIF) "serif" else "sans-serif"}\";" else ""}
                                    ${if (applySize) "ps.fontSize = '${targetSize}px'; ps.fontSizeNum = $targetSize;" else ""}
                                    ${if (applyColor) """
                                    ps.color = ('$targetColor'.length > 0) ? '$targetColor' : '__RESET__';
                                    """ else ""}
                                    if (caretRange) {
                                        ps.anchorContainer = caretRange.startContainer;
                                        ps.anchorOffset = caretRange.startOffset;
                                    }
                                    window.pendingTypingStyle = ps;
                                }

                                if (caretRange && ed.contains(caretRange.startContainer)) {
                                    window.lastCaretRange = caretRange.cloneRange();
                                    window.savedRange = caretRange.cloneRange();
                                }
                                AndroidBridge.onTextChanged(ed.innerHTML);
                                window.isFormatting = false;
                                window.ignoreSelectionChange = false;
                                window.checkAndReportFormatState && window.checkAndReportFormatState(true);
                                if (window.saveHistory) window.saveHistory();
                            }
                        }
                    })();
                """.trimIndent()
                webView.evaluateJavascript(js, null)
                onFontApplyConsumed()
            }
            
            if (rubyRequest != null && rubyRequest != lastHandledRubyRequestRef[0]) {
                lastHandledRubyRequestRef[0] = rubyRequest
                val actualRuby = rubyRequest.substringBeforeLast("_")
                // ルビリクエストが来た場合、保存しておいた選択範囲を使ってルビを挿入する
                val js = """
                    (function() {
                        try {
                            var editorEl = document.getElementById('editor');
                            var curSel = window.getSelection();
                            var isValidRange = function(r) {
                                return !!(r && !r.collapsed && editorEl && editorEl.contains(r.startContainer) && editorEl.contains(r.endContainer));
                            };
                            var activeRange = (curSel && curSel.rangeCount > 0 && !curSel.isCollapsed) ? curSel.getRangeAt(0) : null;
                            // 現在のアクティブ選択を最優先し、過去の古い選択範囲へ誤爆しないようにする
                            var range = (isValidRange(activeRange) ? activeRange : null) ||
                                        (isValidRange(window.savedRange) ? window.savedRange : null) ||
                                        (isValidRange(window.frozenSelection) ? window.frozenSelection : null) ||
                                        (isValidRange(window.lastSelectionRange) ? window.lastSelectionRange : null);

                            if (range) {
                                var baseText = range.toString();
                                if (baseText.length > 0) {
                                    // ルビタグの直後に確実な踏み台として \u200B を付与
                                    // 選択範囲が <u> 内にある場合、ルビの外側（または内側）にも <u> を維持する
                                    var startNode = range.startContainer;
                                    if (!range.collapsed && startNode.nodeType === 3 && range.startOffset === startNode.length && range.endContainer) {
                                        startNode = range.endContainer;
                                    }
                                    var startEl = (startNode.nodeType === 3 ? startNode.parentElement : startNode);
                                    var parentU = startEl ? startEl.closest('u') : null;
                                    var clonedSelForStyle = range.cloneContents();
                                    
                                    var editorEl = document.getElementById('editor');

                                    // 選択テキストに適用されていた文字色を抽出して親文字に引き継ぐ（#editor枠は除外）
                                    var parentColor = startEl ? startEl.closest('[style*="color"], font[color]') : null;
                                    if (parentColor === editorEl) parentColor = null;
                                    var colorVal = parentColor ? (parentColor.style.color || parentColor.getAttribute('color')) : null;
                                    if (!colorVal && clonedSelForStyle) {
                                        var innerColorEl = clonedSelForStyle.querySelector('[style*="color"], font[color]');
                                        if (innerColorEl) colorVal = innerColorEl.style.color || innerColorEl.getAttribute('color');
                                    }
                                    
                                    // 選択テキストに適用されていたフォント指定を抽出して親文字に引き継ぐ（#editor枠は除外）
                                    var parentFont = startEl ? startEl.closest('[style*="font-family"], font[face]') : null;
                                    if (parentFont === editorEl) parentFont = null;
                                    var fontVal = parentFont ? (parentFont.style.fontFamily || parentFont.getAttribute('face')) : null;
                                    if (!fontVal && clonedSelForStyle) {
                                        var innerFontEl = clonedSelForStyle.querySelector('[style*="font-family"], font[face]');
                                        if (innerFontEl) fontVal = innerFontEl.style.fontFamily || innerFontEl.getAttribute('face');
                                    }

                                    // 選択テキストに明示的に適用されていた文字サイズ（px等）を抽出してルビに引き継ぐ（#editor枠・見出し本体は除外）
                                    var parentSize = startEl ? startEl.closest('[style*="font-size"]') : null;
                                    if (parentSize === editorEl || (parentSize && /^H[1-4]$/.test(parentSize.tagName))) {
                                        parentSize = null;
                                    }
                                    var sizeVal = parentSize ? parentSize.style.fontSize : null;
                                    if (!sizeVal && clonedSelForStyle) {
                                        var innerSizeEl = clonedSelForStyle.querySelector('[style*="font-size"]');
                                        if (innerSizeEl && innerSizeEl.style.fontSize) sizeVal = innerSizeEl.style.fontSize;
                                    }

                                    var styledBase = baseText;
                                    var innerStyle = '';
                                    if (colorVal) innerStyle += 'color: ' + colorVal + ';';
                                    if (fontVal) innerStyle += 'font-family: ' + fontVal + ';';
                                    if (sizeVal && /px$/i.test(sizeVal.trim())) innerStyle += 'font-size: ' + sizeVal + ';';
                                    
                                    if (innerStyle.length > 0) {
                                        styledBase = '<span style="' + innerStyle + '">' + baseText + '</span>';
                                    }

                                    var rubyAttrs = sizeVal ? (' style="font-size: ' + sizeVal + ';" data-custom-size="true"') : '';
                                    var rubyHtml = '<ruby data-just-inserted="true"' + rubyAttrs + '>' + styledBase + '<rt>${actualRuby}</rt></ruby>';
                                    var html = parentU ? "<u>" + rubyHtml + "</u>" : rubyHtml;

                                    window.ignoreSelectionChange = true;

                                    // 保存された範囲をブラウザのアクティブな選択状態として復元
                                    var sel = window.getSelection();
                                    sel.removeAllRanges();
                                    sel.addRange(range);

                                    // ブラウザのUndo履歴スタックを切断しないよう insertHTML を使用
                                    // Chromiumが末尾の </ruby> を剥ぎ取らないよう一時的な安全ピンとして \u200B を添える
                                    document.execCommand('insertHTML', false, html + '\u200B');
                                    
                                    // 挿入後、キャレットをルビの外側に確実に倒す
                                    var edEl = document.getElementById('editor');

                                    // 見出し要素（h1〜h4）の中で挿入された場合、明示サイズ指定のないルビにブラウザが勝手に付けた font-size のみリセット
                                    var headingParent = range.startContainer.parentElement ? range.startContainer.parentElement.closest('h1, h2, h3, h4') : null;
                                    if (headingParent) {
                                        var rubies = headingParent.querySelectorAll('ruby:not([data-custom-size])');
                                        rubies.forEach(function(rb) {
                                            rb.style.removeProperty('font-size');
                                        });
                                    }

                                    // 今まさに挿入したルビ要素の直後（外側）にキャレットを確実に移動
                                    var insertedRuby = edEl.querySelector('ruby[data-just-inserted="true"]');
                                    if (insertedRuby) {
                                        insertedRuby.removeAttribute('data-just-inserted');
                                        var afterRubyRange = document.createRange();
                                        afterRubyRange.setStartAfter(insertedRuby);
                                        afterRubyRange.collapse(true);
                                        sel.removeAllRanges();
                                        sel.addRange(afterRubyRange);
                                        window.lastCaretRange = afterRubyRange.cloneRange();
                                        window.savedRange = afterRubyRange.cloneRange();
                                    } else if (sel.rangeCount > 0) {
                                        var curRange = sel.getRangeAt(0);
                                        curRange.collapse(false);
                                        sel.removeAllRanges();
                                        sel.addRange(curRange);
                                    }
                                    
                                    // Android側へ通知する際はゼロ幅スペースを完全に除去して文字カウントや保存データを保護
                                    AndroidBridge.onTextChanged(edEl.innerHTML.replace(/\u200B/g, ''));
                                    if (window.saveHistory) window.saveHistory();
                                    
                                    // 範囲をリセットし、ロックを解除
                                    window.savedRange = null;
                                    window.frozenSelection = null;
                                    window.lastSelectionRange = null;
                                    setTimeout(function() { window.ignoreSelectionChange = false; }, 100);
                                }
                            }
                        } catch (e) {
                            console.error("rubyRequest error:", e);
                        }
                    })();
                """.trimIndent()
                
                webView.evaluateJavascript(js) {
                    onRubyApplied()
                }
            } else if (rubyRequest == null) {
                lastHandledRubyRequestRef[0] = null
            }
            
            if (formatCommand != null) {
                // コマンド名からタイムスタンプ部分を取り出し、純粋な命令名（"bold", "bulletList" 等）を取得
                val cmdName = formatCommand.substringBefore("_")
                // 文字装飾やUndo/Redoのリクエストが来た場合
                val js = """
                    (function() {
                        var targetEd = document.getElementById('editor');

                        // ブラウザが勝手に選択を解除しないよう、先に作業中フラグを立てる
                        window.isFormatting = true;
                        window.ignoreSelectionChange = true;

                        // 今まさに選択されている最新の選択範囲をチェック
                        var curSel = window.getSelection();
                        var hasActiveSelection = (curSel && curSel.rangeCount > 0 && !curSel.isCollapsed);

                        // 文字装飾（太字・斜体・傍線）用には、幅のある選択範囲（非collapsed）のみを厳選
                        var textRange = null;
                        if (hasActiveSelection) {
                            textRange = curSel.getRangeAt(0);
                        } else if (window.frozenSelection && !window.frozenSelection.collapsed) {
                            textRange = window.frozenSelection;
                        } else if (window.lastSelectionRange && !window.lastSelectionRange.collapsed) {
                            textRange = window.lastSelectionRange;
                        }

                        // 箇条書き用には、現在のアクティブなキャレット行を最優先、次に最新キャレット位置を使用（過去の範囲選択に引きずられない）
                        var activeCaret = (curSel && curSel.rangeCount > 0) ? curSel.getRangeAt(0) : null;
                        var caretRange = activeCaret || window.lastCaretRange || window.savedRange || textRange;

                        if (textRange && '$cmdName' !== 'bulletList' && '$cmdName' !== 'undo' && '$cmdName' !== 'redo') {
                            var sel = window.getSelection();
                            sel.removeAllRanges();
                            sel.addRange(textRange);
                            // 最新の選択範囲で記憶を更新
                            window.frozenSelection = textRange.cloneRange();
                            window.lastSelectionRange = textRange.cloneRange();
                            window.savedRange = textRange.cloneRange();
                        }

                        // 選択範囲をセットした後にフォーカスを戻す（選択解除を防ぐ）
                        if (targetEd) {
                            targetEd.focus();
                        }

                        var formatToggledOff = false;

                        if ('$cmdName' === 'undo') {
                            if (window.editorUndoStack && window.editorUndoStack.length > 1) {
                                // 現在の状態をRedoスタックに退避
                                var currentHtml = targetEd ? targetEd.innerHTML : '';
                                if (!window.editorRedoStack) window.editorRedoStack = [];
                                window.editorRedoStack.push(currentHtml);

                                // 1つ前の状態を取り出して復元
                                window.editorUndoStack.pop(); // 現在の状態を捨てる
                                var prevHtml = window.editorUndoStack[window.editorUndoStack.length - 1];
                                if (targetEd) {
                                    targetEd.innerHTML = prevHtml;
                                }

                                // カーソルをエディタ末尾の要素へ安全に復元
                                var sel = window.getSelection();
                                if (sel && targetEd && targetEd.lastChild) {
                                    var r = document.createRange();
                                    r.selectNodeContents(targetEd.lastChild);
                                    r.collapse(false);
                                    sel.removeAllRanges();
                                    sel.addRange(r);
                                    window.savedRange = r.cloneRange();
                                    window.lastCaretRange = r.cloneRange();
                                }
                            } else {
                                // 履歴スタックが空の場合はブラウザ標準のundoをフォールバック実行
                                if (targetEd) targetEd.focus();
                                document.execCommand('undo', false, null);
                            }
                            window.frozenSelection = null;
                            window.lastSelectionRange = null;
                            AndroidBridge.onTextChanged(targetEd ? targetEd.innerHTML : '');
                            window.checkAndReportFormatState();
                        } else if ('$cmdName' === 'redo') {
                            if (window.editorRedoStack && window.editorRedoStack.length > 0) {
                                // 次の状態を取り出して復元
                                var nextHtml = window.editorRedoStack.pop();
                                var currentHtml = targetEd ? targetEd.innerHTML : '';
                                if (window.editorUndoStack) window.editorUndoStack.push(nextHtml);

                                if (targetEd) {
                                    targetEd.innerHTML = nextHtml;
                                }

                                // カーソルをエディタ末尾の要素へ安全に復元
                                var sel = window.getSelection();
                                if (sel && targetEd && targetEd.lastChild) {
                                    var r = document.createRange();
                                    r.selectNodeContents(targetEd.lastChild);
                                    r.collapse(false);
                                    sel.removeAllRanges();
                                    sel.addRange(r);
                                    window.savedRange = r.cloneRange();
                                    window.lastCaretRange = r.cloneRange();
                                }
                            } else {
                                // Redoスタックが空の場合はブラウザ標準のredoをフォールバック実行
                                if (targetEd) targetEd.focus();
                                document.execCommand('redo', false, null);
                            }
                            window.frozenSelection = null;
                            window.lastSelectionRange = null;
                            AndroidBridge.onTextChanged(targetEd ? targetEd.innerHTML : '');
                            window.checkAndReportFormatState();
                        } else if ('$cmdName' === 'bulletList') {
                            // 箇条書きは文字範囲選択ではなく、最新のキャレット行を最優先
                            if (caretRange) {
                                var sel = window.getSelection();
                                sel.removeAllRanges();
                                sel.addRange(caretRange);

                                var baseIndent = (window.indentWidth !== undefined) ? window.indentWidth : 0;
                                var bulletPrefix = '・';

                                var container = caretRange.startContainer;
                                var lineBlock = null;

                                // 1. エディタ自身がコンテナの場合（子要素インデックスから特定）
                                if (container === editor) {
                                    var childIdx = Math.min(caretRange.startOffset, editor.childNodes.length - 1);
                                    lineBlock = (childIdx >= 0) ? editor.childNodes[childIdx] : editor.lastChild;
                                } else {
                                    // 2. エディタ内部の要素・テキストノードの場合
                                    lineBlock = container;
                                    while (lineBlock && lineBlock.parentElement !== editor) {
                                        lineBlock = lineBlock.parentElement;
                                    }
                                }

                                // 3. 取得できなかった場合、またはエディタそのものの場合は新しいdivを作成して追加
                                if (!lineBlock || lineBlock === editor) {
                                    if (editor.childNodes.length === 0 || (editor.childNodes.length === 1 && editor.firstChild.nodeName === 'BR')) {
                                        editor.innerHTML = '';
                                        lineBlock = document.createElement('div');
                                        editor.appendChild(lineBlock);
                                    } else {
                                        lineBlock = editor.lastChild;
                                        if (!lineBlock || lineBlock.parentElement !== editor) {
                                            lineBlock = document.createElement('div');
                                            editor.appendChild(lineBlock);
                                        }
                                    }
                                }

                                if (lineBlock && lineBlock !== editor) {
                                    var rawText = (lineBlock.textContent || '').replace(/\u200B/g, '');
                                    var hasBullet = /^[ 　]*・/.test(rawText) || lineBlock.classList.contains('bullet-line');

                                    if (hasBullet) {
                                        // 箇条書き解除: bullet-line クラスを外し、標準DOM操作で先頭の中点「・」を安全に除去（execCommand('delete')による行結合・中点復活を防止）
                                        lineBlock.classList.remove('bullet-line');
                                        var walker = document.createTreeWalker(lineBlock, NodeFilter.SHOW_TEXT, null, false);
                                        var n = walker.nextNode();
                                        while (n) {
                                            if (n.parentElement && n.parentElement.closest('rt')) {
                                                n = walker.nextNode();
                                                continue;
                                            }
                                            var v = n.nodeValue || '';
                                            var idx = v.indexOf('・');
                                            if (idx !== -1) {
                                                n.nodeValue = v.substring(0, idx) + v.substring(idx + 1);
                                                break;
                                            }
                                            n = walker.nextNode();
                                        }
                                        // 解除後は設定中のインデント幅（window.indentWidth）を復元
                                        var restoreIndent = (baseIndent > 0) ? getIndentSpaces(baseIndent) : '';
                                        var remainingPlain = (lineBlock.textContent || '').replace(/\u200B/g, '');
                                        if (remainingPlain.length === 0) {
                                            lineBlock.innerHTML = '';
                                            if (restoreIndent.length > 0) {
                                                lineBlock.appendChild(document.createTextNode(restoreIndent));
                                            } else {
                                                lineBlock.appendChild(document.createElement('br'));
                                            }
                                        } else if (restoreIndent.length > 0 && !/^[ 　]/.test(remainingPlain)) {
                                            if (lineBlock.firstChild && lineBlock.firstChild.nodeType === 3) {
                                                lineBlock.firstChild.nodeValue = restoreIndent + (lineBlock.firstChild.nodeValue || '');
                                            } else {
                                                lineBlock.insertBefore(document.createTextNode(restoreIndent), lineBlock.firstChild);
                                            }
                                        }
                                    } else {
                                        // 箇条書き付与: 行頭インデント等で入った先頭の空白を除去してから、標準DOMで中点「・」を先頭に挿入
                                        lineBlock.classList.add('bullet-line');
                                        var spaceWalker = document.createTreeWalker(lineBlock, NodeFilter.SHOW_TEXT, null, false);
                                        var sn = spaceWalker.nextNode();
                                        while (sn) {
                                            if (sn.parentElement && sn.parentElement.closest('rt')) {
                                                sn = spaceWalker.nextNode();
                                                continue;
                                            }
                                            var sVal = sn.nodeValue || '';
                                            var trimmed = sVal.replace(/^[ 　]+/, '');
                                            sn.nodeValue = trimmed;
                                            if (trimmed.replace(/\u200B/g, '').length > 0) {
                                                break;
                                            }
                                            sn = spaceWalker.nextNode();
                                        }
                                        // 本文が空になった場合はダミーの <br> を除去してから中点を挿入（<br>の後ろにカーソルが落ちるのを防ぐ）
                                        if ((lineBlock.textContent || '').replace(/\u200B/g, '').length === 0) {
                                            var brs = lineBlock.querySelectorAll('br');
                                            brs.forEach(function(b) { b.remove(); });
                                        }
                                        if (lineBlock.firstChild && lineBlock.firstChild.nodeType === 3) {
                                            lineBlock.firstChild.nodeValue = '・' + (lineBlock.firstChild.nodeValue || '');
                                        } else {
                                            lineBlock.insertBefore(document.createTextNode('・'), lineBlock.firstChild);
                                        }
                                    }

                                    // キャレットを行末（テキストの直後、空行<br>のみなら先頭）に配置
                                    var newRange = document.createRange();
                                    if (lineBlock.lastChild && lineBlock.lastChild.nodeType === 3) {
                                        newRange.setStart(lineBlock.lastChild, (lineBlock.lastChild.nodeValue || '').length);
                                        newRange.collapse(true);
                                    } else if (lineBlock.childNodes.length === 1 && lineBlock.firstChild.nodeName === 'BR') {
                                        newRange.selectNodeContents(lineBlock);
                                        newRange.collapse(true);
                                    } else {
                                        newRange.selectNodeContents(lineBlock);
                                        newRange.collapse(false);
                                    }
                                    sel.removeAllRanges();
                                    sel.addRange(newRange);
                                    window.lastCaretRange = newRange.cloneRange();
                                    window.frozenSelection = null;
                                    window.lastSelectionRange = null;
                                    window.pendingTypingStyle = null;
                                    window.savedRange = newRange.cloneRange();
                                }

                                AndroidBridge.onTextChanged(targetEd ? targetEd.innerHTML : '');
                                window.isFormatting = false;
                                window.ignoreSelectionChange = false;
                                window.checkAndReportFormatState && window.checkAndReportFormatState(true);
                            }
                        } else if (textRange) {
                            try {
                                var sel = window.getSelection();
                                sel.removeAllRanges();
                                sel.addRange(textRange);

                                var cmd = '$cmdName';
                                var targetTags = (cmd === 'italic') ? 'i, em' : (cmd === 'bold') ? 'b, strong' : (cmd === 'underline') ? 'u' : null;

                                if (targetTags) {
                                    // 選択範囲に含まれる、または親要素にある該当装飾タグをすべて検索
                                    var commonAncestor = textRange.commonAncestorContainer;
                                    if (commonAncestor.nodeType === 3) commonAncestor = commonAncestor.parentElement;

                                    var matchedTags = [];
                                    // 1. 祖先要素にある該当タグをチェック
                                    var ancestorTag = commonAncestor.closest(targetTags);
                                    if (ancestorTag && editor.contains(ancestorTag)) {
                                        matchedTags.push(ancestorTag);
                                    }
                                    // 2. 選択範囲内部（ルビ内部を含む）にある該当タグをすべて収集
                                    var innerTags = commonAncestor.querySelectorAll(targetTags);
                                    innerTags.forEach(function(t) {
                                        if (sel.containsNode(t, true) || textRange.intersectsNode(t)) {
                                            if (matchedTags.indexOf(t) === -1) {
                                                matchedTags.push(t);
                                            }
                                        }
                                    });

                                    if (matchedTags.length > 0) {
                                        // 解除処理: 該当するすべてのタグ（ルビ内部を含む）を解体
                                        var firstKept = null;
                                        var lastKept = null;
                                        matchedTags.forEach(function(tagEl) {
                                            var p = tagEl.parentNode;
                                            var f = tagEl.firstChild;
                                            var l = tagEl.lastChild;
                                            if (!firstKept && f) firstKept = f;
                                            if (l) lastKept = l;
                                            while (tagEl.firstChild) {
                                                p.insertBefore(tagEl.firstChild, tagEl);
                                            }
                                            p.removeChild(tagEl);
                                        });
                                        formatToggledOff = true;
                                        sel.removeAllRanges();
                                        if (firstKept && lastKept && editor.contains(firstKept) && editor.contains(lastKept)) {
                                            var keepRange = document.createRange();
                                            keepRange.setStartBefore(firstKept);
                                            keepRange.setEndAfter(lastKept);
                                            sel.addRange(keepRange);
                                            window.frozenSelection = keepRange.cloneRange();
                                            window.lastSelectionRange = keepRange.cloneRange();
                                            window.lastCaretRange = keepRange.cloneRange();
                                            window.savedRange = keepRange.cloneRange();
                                        }
                                    } else {
                                        // 新規適用処理
                                        document.execCommand(cmd, false, null);
                                    }
                                }

                                // 連続で装飾を適用できるよう、最新の選択範囲を取得・維持
                                var afterSel = window.getSelection();
                                if (afterSel && afterSel.rangeCount > 0 && !afterSel.isCollapsed) {
                                    var newR = afterSel.getRangeAt(0);
                                    window.frozenSelection = newR.cloneRange();
                                    window.lastSelectionRange = newR.cloneRange();
                                    window.lastCaretRange = newR.cloneRange();
                                    window.savedRange = newR.cloneRange();
                                } else {
                                    window.lastCaretRange = textRange.cloneRange();
                                    window.savedRange = textRange.cloneRange();
                                    window.frozenSelection = textRange.cloneRange();
                                    window.lastSelectionRange = textRange.cloneRange();
                                }
                            } catch (e) {
                                console.error('Format command error:', e);
                            }

                            if (window.ignoreSelectionTimer) {
                                clearTimeout(window.ignoreSelectionTimer);
                            }
                            window.ignoreSelectionTimer = setTimeout(function() {
                                window.isFormatting = false;
                                window.ignoreSelectionChange = false;
                            }, 20);
                        } else if ('$cmdName' === 'removeRuby') {
                            var rubies = document.getElementById('editor').querySelectorAll('ruby');
                            rubies.forEach(function(ruby) {
                                if (sel.containsNode(ruby, true) || ruby.contains(sel.anchorNode) || ruby.contains(sel.focusNode)) {
                                    var rts = ruby.querySelectorAll('rt');
                                    rts.forEach(function(rt) { rt.remove(); });
                                    var text = ruby.textContent;
                                    ruby.replaceWith(document.createTextNode(text));
                                }
                            });
                            window.lastSelectionRange = null;
                            window.frozenSelection = null;
                        }
                        
                        // 変更をAndroidに通知
                        AndroidBridge.onTextChanged(document.getElementById('editor').innerHTML);
                        if (window.saveHistory && '$cmdName' !== 'undo' && '$cmdName' !== 'redo') {
                            window.saveHistory();
                        }

                        // 最新のフォーマット状態を判定してAndroid側に通知（ボタンのアクティブ色反映）
                        var isB = false;
                        var isI = false;
                        var isU = false;
                        var isBul = false;

                        var checkSel = window.getSelection();
                        if (checkSel.rangeCount > 0) {
                            var checkRange = checkSel.getRangeAt(0);
                            var checkNode = checkRange.startContainer;
                            if (!checkRange.collapsed && checkNode.nodeType === 3 && checkRange.startOffset === checkNode.length && checkRange.endContainer) {
                                checkNode = checkRange.endContainer;
                            }
                            var checkEl = (checkNode.nodeType === 3) ? checkNode.parentElement : checkNode;
                            if (checkNode.nodeType === 1) {
                                var targetChild = (checkRange.startOffset < checkNode.childNodes.length) ? checkNode.childNodes[checkRange.startOffset] : checkNode.lastChild;
                                if (targetChild) {
                                    checkEl = (targetChild.nodeType === 3) ? targetChild.parentElement : targetChild;
                                }
                            }
                            if (checkEl && editor.contains(checkEl)) {
                                var comp = window.getComputedStyle(checkEl);
                                var checkFrag = (!checkRange.collapsed) ? checkRange.cloneContents() : null;
                                isB = (comp.fontWeight === 'bold' || parseInt(comp.fontWeight, 10) >= 600) || !!checkEl.closest('b, strong') || !!(checkFrag && checkFrag.querySelector('b, strong'));
                                isI = (comp.fontStyle === 'italic') || !!checkEl.closest('i, em') || !!(checkFrag && checkFrag.querySelector('i, em'));
                                isU = (comp.textDecorationLine && comp.textDecorationLine.indexOf('underline') !== -1) || !!checkEl.closest('u') || !!(checkFrag && checkFrag.querySelector('u'));

                                var line = (checkEl === editor) ? null : checkEl;
                                while (line && line.parentElement !== editor && line.parentElement) {
                                    line = line.parentElement;
                                }
                                var lTxt = line ? (line.textContent || '') : '';
                                isBul = /^[ 　]*・/.test(lTxt);

                                var family = (comp.fontFamily && (comp.fontFamily.toLowerCase().indexOf('sans-serif') !== -1 || comp.fontFamily.indexOf('Noto Sans') !== -1)) ? 'sans-serif' : 'serif';
                                var size = parseInt(comp.fontSize, 10) || 20;
                                AndroidBridge.onSelectionStyle(family, size);

                                var colorEl = checkEl.closest('[style*="color"], font[color]');
                                var detectedHex = null;
                                if (colorEl && colorEl !== editor) {
                                    var rawCol = colorEl.style.color || (colorEl.tagName.toLowerCase() === 'font' ? colorEl.getAttribute('color') : null);
                                    if (rawCol) {
                                        var match = rawCol.match(/^rgb\((\d+),\s*(\d+),\s*(\d+)\)$/i);
                                        if (match) {
                                            var r = parseInt(match[1], 10).toString(16).padStart(2, '0');
                                            var g = parseInt(match[2], 10).toString(16).padStart(2, '0');
                                            var b = parseInt(match[3], 10).toString(16).padStart(2, '0');
                                            detectedHex = ('#' + r + g + b).toUpperCase();
                                        } else if (rawCol.startsWith('#')) {
                                            detectedHex = rawCol.toUpperCase();
                                        }
                                    }
                                }
                                AndroidBridge.onSelectionColor(detectedHex);
                            }
                        }

                        // 解除された直後のコマンドについては確実に OFF を保証
                        if (formatToggledOff) {
                            if ('$cmdName' === 'bold') isB = false;
                            if ('$cmdName' === 'italic') isI = false;
                            if ('$cmdName' === 'underline') isU = false;
                        }

                        AndroidBridge.onFormatState(isB, isI, isU, isBul);
                        })();
                """.trimIndent()
                
                webView.evaluateJavascript(js) {
                    onFormatApplied()
                }
            } else if (indentRequest != null) {
                // 字下げ・字上げリクエストの処理
                val js = """
                    (function() {
                        var sel = window.getSelection();
                        var range = (sel.rangeCount > 0 && !sel.isCollapsed) ? sel.getRangeAt(0) : window.savedRange;
                        var width = ${kotlin.math.abs(indentRequest)};
                        var isIndent = ${indentRequest > 0};
                        var spaces = "　".repeat(width);

                        if (isIndent) {
                            // 字下げ: カーソル位置または選択範囲に全角スペースを挿入（ルビ先頭の場合は外側へ挿入）
                            if (window.insertSpacesOutsideRubyIfNeeded) {
                                window.insertSpacesOutsideRubyIfNeeded(spaces);
                            } else {
                                document.execCommand('insertText', false, spaces);
                            }
                        } else {
                            // 字上げ: カーソルの直前にある全角スペースを削除
                            for (var i = 0; i < width; i++) {
                                document.execCommand('delete', false, null);
                            }
                        }
                        AndroidBridge.onTextChanged(document.getElementById('editor').innerHTML);
                    })();
                """.trimIndent()
                webView.evaluateJavascript(js) {
                    onIndentConsumed()
                }
            } else if (paragraphStyleRequest != null) {
                // 段落スタイル適用リクエストの処理（標準DOM APIによる安全な置換）
                val targetTag = paragraphStyleRequest.tag
                val js = """
                    (function() {
                        var editor = document.getElementById('editor');
                        var targetTag = '$targetTag';
                        if (targetTag === 'p') targetTag = 'div';

                        var sel = window.getSelection();
                        var range = (sel.rangeCount > 0 && !sel.isCollapsed) ? sel.getRangeAt(0) : window.savedRange;
                        if (!range && window.lastCaretRange) range = window.lastCaretRange;
                        if (!range) return;

                        var container = range.startContainer;
                        var targetNode = container;
                        while (targetNode && targetNode.parentElement !== editor && targetNode !== editor) {
                            targetNode = targetNode.parentElement;
                        }

                        if (!targetNode || targetNode === editor) {
                            var childIdx = Math.min(range.startOffset, Math.max(0, editor.childNodes.length - 1));
                            targetNode = (childIdx >= 0 && editor.childNodes.length > 0) ? editor.childNodes[childIdx] : null;
                        }

                        var newTagName = (targetTag === 'p') ? 'div' : targetTag;
                        var newElement = document.createElement(newTagName);

                        if (targetNode && targetNode !== editor) {
                            if (targetNode.nodeType === 1) { // 既存の要素 (div, h1 等)
                                var currentTag = targetNode.tagName ? targetNode.tagName.toLowerCase() : 'div';
                                if (currentTag === targetTag || (targetTag === 'p' && currentTag === 'div')) {
                                    newElement = document.createElement('div');
                                }
                                if (targetNode.className) {
                                    newElement.className = targetNode.className;
                                }
                                while (targetNode.firstChild) {
                                    newElement.appendChild(targetNode.firstChild);
                                }
                                if (!newElement.firstChild) {
                                    newElement.appendChild(document.createElement('br'));
                                }
                                targetNode.replaceWith(newElement);
                            } else { // 裸のテキストノード
                                newElement.appendChild(targetNode.cloneNode(true));
                                targetNode.replaceWith(newElement);
                            }
                        } else {
                            newElement.appendChild(document.createElement('br'));
                            editor.appendChild(newElement);
                        }

                        var newRange = document.createRange();
                        newRange.selectNodeContents(newElement);
                        newRange.collapse(false);
                        sel.removeAllRanges();
                        sel.addRange(newRange);
                        window.lastCaretRange = newRange.cloneRange();
                        window.savedRange = newRange.cloneRange();
                        window.frozenSelection = null;
                        window.lastSelectionRange = null;

                        AndroidBridge.onTextChanged(editor.innerHTML);
                        if (window.checkAndReportFormatState) {
                            window.checkAndReportFormatState(true);
                        }
                    })();
                """.trimIndent()
                webView.evaluateJavascript(js) {
                    onParagraphStyleConsumed()
                }
            } else {
                // Compose側から（ファイル読み込み等で）全体のテキストが変更された場合のみ反映
                if (isInternalUpdateRef[0]) {
                    isInternalUpdateRef[0] = false
                } else if (value.text != lastKnownTextRef[0]) {
                    lastKnownTextRef[0] = value.text
                    val rawHtml = if (initialHtml.isNotBlank() && HtmlTextConverter.convertFromHtml(initialHtml) == value.text) {
                        initialHtml
                    } else {
                        HtmlTextConverter.convertToHtml(value.text)
                    }
                    val htmlToLoad = if (rawHtml.isNotBlank()) rawHtml else "<div><br></div>"
                    val escapedHtml = htmlToLoad
                        .replace("\\", "\\\\")
                        .replace("'", "\\'")
                        .replace("\n", "\\n")
                    
                    val js = """
                        var el = document.getElementById('editor');
                        el.innerHTML = '$escapedHtml';
                        el.focus();
                        var sel = window.getSelection();
                        var range = document.createRange();
                        range.selectNodeContents(el);
                        range.collapse(false);
                        sel.removeAllRanges();
                        sel.addRange(range);
                        window.savedRange = range.cloneRange();
                        window.lastCaretRange = range.cloneRange();
                        window.frozenSelection = null;
                        window.lastSelectionRange = null;
                        if (window.checkAndReportFormatState) {
                            window.checkAndReportFormatState(true);
                        }
                    """.trimIndent()
                    
                    webView.evaluateJavascript(js, null)
                }
            }

            // PDFエクスポート・印刷リクエストの処理
            if (printRequest != null && printRequest != lastHandledPrintIdRef[0]) {
                lastHandledPrintIdRef[0] = printRequest
                com.tatextist.utils.PrintHelper.print(
                    context = webView.context,
                    webView = webView,
                    documentTitle = documentTitle,
                    paperSize = paperSize
                )
                onPrintConsumed()
            }
        }
    )
}

/**
 * 縦書きエディタ専用の WebView サブクラス
 * 1. ソフトウェアキーボード（Gboard 等）の ◀️ / ▶️ を縦書きの文字前後（上 / 下）移動へ変換
 * 2. テキスト選択時のフローティングメニュー（「切り取り・コピー」等）が下部ツールバーと重ならないよう表示位置を補正
 */
private class VerticalWritingWebView(context: Context) : WebView(context) {

    private fun translateSoftArrowKey(event: KeyEvent): KeyEvent {
        val mappedKeyCode = when (event.keyCode) {
            KeyEvent.KEYCODE_DPAD_LEFT -> KeyEvent.KEYCODE_DPAD_UP
            KeyEvent.KEYCODE_DPAD_RIGHT -> KeyEvent.KEYCODE_DPAD_DOWN
            else -> return event
        }
        return KeyEvent(
            event.downTime,
            event.eventTime,
            event.action,
            mappedKeyCode,
            event.repeatCount,
            event.metaState,
            event.deviceId,
            event.scanCode,
            event.flags,
            event.source
        )
    }

    override fun onCreateInputConnection(outAttrs: EditorInfo): InputConnection? {
        val base = super.onCreateInputConnection(outAttrs) ?: return null
        return object : InputConnectionWrapper(base, true) {
            override fun sendKeyEvent(event: KeyEvent): Boolean {
                return super.sendKeyEvent(translateSoftArrowKey(event))
            }
        }
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.deviceId == KeyCharacterMap.VIRTUAL_KEYBOARD &&
            (event.keyCode == KeyEvent.KEYCODE_DPAD_LEFT || event.keyCode == KeyEvent.KEYCODE_DPAD_RIGHT)
        ) {
            return super.dispatchKeyEvent(translateSoftArrowKey(event))
        }
        return super.dispatchKeyEvent(event)
    }

    override fun startActionMode(callback: ActionMode.Callback?): ActionMode? {
        val wrapped = callback?.let { FloatingSafeActionModeCallback(it) }
        return super.startActionMode(wrapped)
    }

    override fun startActionMode(callback: ActionMode.Callback?, type: Int): ActionMode? {
        val wrapped = callback?.let { FloatingSafeActionModeCallback(it) }
        return super.startActionMode(wrapped, type)
    }

    private inner class FloatingSafeActionModeCallback(
        private val delegate: ActionMode.Callback
    ) : ActionMode.Callback2() {

        override fun onCreateActionMode(mode: ActionMode?, menu: Menu?): Boolean =
            delegate.onCreateActionMode(mode, menu)

        override fun onPrepareActionMode(mode: ActionMode?, menu: Menu?): Boolean =
            delegate.onPrepareActionMode(mode, menu)

        override fun onActionItemClicked(mode: ActionMode?, item: MenuItem?): Boolean =
            delegate.onActionItemClicked(mode, item)

        override fun onDestroyActionMode(mode: ActionMode?) {
            delegate.onDestroyActionMode(mode)
        }

        override fun onGetContentRect(mode: ActionMode?, view: View?, outRect: Rect?) {
            if (delegate is ActionMode.Callback2) {
                delegate.onGetContentRect(mode, view, outRect)
            } else {
                super.onGetContentRect(mode, view, outRect)
            }
            if (view != null && outRect != null) {
                // 下部のフローティングツールバー（スタイル・ルビ・ツール）と選択メニューが重ならないよう上側へ十分な余白を確保
                val bottomSafeZonePx = (112f * resources.displayMetrics.density).toInt()
                if (view.height > bottomSafeZonePx) {
                    val maxBottom = (view.height - bottomSafeZonePx).coerceAtLeast(0)
                    if (outRect.bottom > maxBottom) {
                        val shift = outRect.bottom - maxBottom
                        outRect.top = (outRect.top - shift).coerceAtLeast(0)
                        outRect.bottom = maxBottom
                    }
                }
            }
        }
    }
}
