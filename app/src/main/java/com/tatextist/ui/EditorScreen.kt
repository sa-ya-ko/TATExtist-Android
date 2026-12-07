package com.tatextist.ui

import com.tatextist.config.AppConfig
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.BottomAppBar
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.TextButton
import androidx.compose.material3.IconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.filled.FormatSize
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.FilledTonalIconToggleButton
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.tween
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.LaunchedEffect

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditorScreen(
    uiState: EditorUiState,
    onTitleChange: (String) -> Unit = {},
    onValueChange: (TextFieldValue, String?) -> Unit = { _, _ -> },
    onSaveToCloud: () -> Unit = {},
    onLoadFromCloud: () -> Unit = {},
    onSelectDriveFile: (com.tatextist.data.DriveFileInfo) -> Unit = {},
    onCloseFilePickerModal: () -> Unit = {},
    onSignOutFromCloud: () -> Unit = {},
    onOpenWordCountModal: () -> Unit = {},
    onCloseWordCountModal: () -> Unit = {},
    onToggleShowWordCountWhileTyping: (Boolean) -> Unit = {},
    onOpenFontSettings: () -> Unit = {},
    onCloseFontSettings: () -> Unit = {},
    onFontFamilyChange: (EditorFontFamily) -> Unit = {},
    onIncreaseFontSize: () -> Unit = {},
    onDecreaseFontSize: () -> Unit = {},
    onConsumeFontApplyRequest: () -> Unit = {},
    onStyleDetected: (EditorFontFamily, Int) -> Unit = { _, _ -> },
    onColorDetected: (String?) -> Unit = {},
    onTextColorChange: (String) -> Unit = {},
    onResetTextColor: () -> Unit = {},
    onToggleDarkMode: () -> Unit = {},
    onRemoveRubyItem: (com.tatextist.utils.RubyItem) -> Unit = {},
    onSelectRubyItem: (com.tatextist.utils.RubyItem) -> Unit = {},
    onRubyTabChanged: (Boolean) -> Unit = {},
    onRubyJumpConsumed: () -> Unit = {},
    onIndentWidthChange: (Float) -> Unit = {},
    onPaperSizeChange: (PaperSize) -> Unit = {},
    onMarginChange: (top: Int?, bottom: Int?, right: Int?, left: Int?) -> Unit = { _, _, _, _ -> },
    onSaveToLocalFile: (android.net.Uri, com.tatextist.utils.ExportFormat) -> Unit = { _, _ -> },
    onLoadFromLocalFile: (android.net.Uri) -> Unit = {},
    onClearLocalFileMessage: () -> Unit = {},
    onPrintRequest: () -> Unit = {},
    onPrintConsumed: () -> Unit = {},
    onParagraphStyleChange: (ParagraphStyle) -> Unit = {},
    onParagraphStyleDetected: (String?) -> Unit = {},
    onParagraphStyleConsumed: () -> Unit = {},
    onSaveCurrentNote: () -> Unit = {},
    onNavigateBack: () -> Unit = {}
) {

    val snackbarHostState = remember { SnackbarHostState() }

    // アプリの一時停止（バックグラウンド移行・タスクキル前）時に最新の執筆内容を自動保存
    val lifecycleOwner = androidx.compose.ui.platform.LocalLifecycleOwner.current
    androidx.compose.runtime.DisposableEffect(lifecycleOwner) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_PAUSE) {
                onSaveCurrentNote()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    // エラーが出た時はスナックバーで表示する
    LaunchedEffect(uiState.cloudError) {
        if (uiState.cloudError != null) {
            snackbarHostState.showSnackbar(uiState.cloudError)
        }
    }

    // 端末保存・読込メッセージのスナックバー表示
    LaunchedEffect(uiState.localFileMessage) {
        val msg = uiState.localFileMessage
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            onClearLocalFileMessage()
        }
    }

    LaunchedEffect(uiState.localFileError) {
        val err = uiState.localFileError
        if (err != null) {
            snackbarHostState.showSnackbar(err)
            onClearLocalFileMessage()
        }
    }

    // 保存するファイル形式の保持
    var pendingExportFormat by remember { mutableStateOf(com.tatextist.utils.ExportFormat.TXT) }

    // 端末に保存（SAF: CreateDocument）ランチャー
    val saveLocalFileLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        contract = androidx.activity.result.contract.ActivityResultContracts.CreateDocument("text/plain")
    ) { uri ->
        if (uri != null) {
            onSaveToLocalFile(uri, pendingExportFormat)
        }
    }

    // 端末から開く（SAF: OpenDocument）ランチャー
    val openLocalFileLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        contract = androidx.activity.result.contract.ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            onLoadFromLocalFile(uri)
        }
    }

    // 1. 記憶係（設定パネルが開いているかどうかを覚えておくメモ）
    var showSettingsSheet by remember { mutableStateOf(false) }
    
    // ツールボトムシートの開閉状態
    var showToolsBottomSheet by remember { mutableStateOf(false) }
    var proFeatureNotice by remember { mutableStateOf<String?>(null) }

    // 2. WebViewにルビ挿入を命令するためのリクエスト用変数
    var rubyRequest by remember { mutableStateOf<String?>(null) }

    // 4. 太字や斜体、ルビ解除を命令するための変数
    var formatCommand by remember { mutableStateOf<String?>(null) }
    var isBold by remember { mutableStateOf(false) }
    var isItalic by remember { mutableStateOf(false) }
    var isUnderline by remember { mutableStateOf(false) }
    var isBullet by remember { mutableStateOf(false) }
    var indentRequest by remember { mutableStateOf<Int?>(null) }


    // 画面全体の骨組み（Scaffold）を作ります
    Scaffold(
        containerColor = MaterialTheme.colorScheme.surface,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        // 画面の上のバー（タイトルを表示・編集）
        topBar = {
            TopAppBar(
                colors = androidx.compose.material3.TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    titleContentColor = MaterialTheme.colorScheme.onSurface,
                    actionIconContentColor = MaterialTheme.colorScheme.onSurface
                ),
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "メモ一覧に戻る",
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                },
                title = {
                    androidx.compose.foundation.text.BasicTextField(
                        value = uiState.documentTitle,
                        onValueChange = onTitleChange,
                        singleLine = true,
                        textStyle = androidx.compose.material3.MaterialTheme.typography.titleSmall.copy(
                            color = androidx.compose.material3.MaterialTheme.colorScheme.onSurface,
                            fontWeight = androidx.compose.ui.text.font.FontWeight.Medium
                        ),
                        decorationBox = { innerTextField ->
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(
                                        color = androidx.compose.material3.MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.45f),
                                        shape = androidx.compose.foundation.shape.RoundedCornerShape(8.dp)
                                    )
                                    .border(
                                        width = 1.dp,
                                        color = androidx.compose.material3.MaterialTheme.colorScheme.outlineVariant,
                                        shape = androidx.compose.foundation.shape.RoundedCornerShape(8.dp)
                                    )
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                contentAlignment = Alignment.CenterStart
                            ) {
                                if (uiState.documentTitle.isEmpty()) {
                                    Text(
                                        text = "名称未定",
                                        style = androidx.compose.material3.MaterialTheme.typography.titleSmall,
                                        color = androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                                    )
                                }
                                innerTextField()
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(end = 4.dp)
                    )
                },
                actions = {
                    // 1. 保存（Google Drive保存）ボタン
                    if (uiState.isCloudLoading) {
                        CircularProgressIndicator(
                            modifier = Modifier
                                .padding(end = 6.dp)
                                .size(24.dp),
                            strokeWidth = 2.dp
                        )
                    }
                    androidx.compose.material3.FilledTonalButton(
                        onClick = {
                            if (!AppConfig.IS_PRO_VERSION) {
                                proFeatureNotice = "Google Drive連携"
                            } else {
                                onSaveToCloud()
                            }
                        },
                        enabled = !uiState.isCloudLoading,
                        shape = androidx.compose.foundation.shape.CircleShape,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                    ) {
                        Text("保存", style = MaterialTheme.typography.labelMedium)
                    }

                    Spacer(modifier = Modifier.width(4.dp))

                    // 2. Undo（取り消し）ボタン
                    IconButton(
                        onClick = { formatCommand = "undo" },
                        enabled = !uiState.isCloudLoading
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Undo,
                            contentDescription = "元に戻す"
                        )
                    }

                    // 3. Redo（やり直し）ボタン
                    IconButton(
                        onClick = { formatCommand = "redo" },
                        enabled = !uiState.isCloudLoading
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Redo,
                            contentDescription = "やり直す"
                        )
                    }

                    Spacer(modifier = Modifier.width(2.dp))

                    // 4. ダークモード/ライトモード切り替え（最右端）
                    FilledTonalIconToggleButton(
                        checked = uiState.isDarkMode,
                        onCheckedChange = { onToggleDarkMode() },
                        modifier = Modifier.padding(horizontal = 2.dp),
                        shape = androidx.compose.foundation.shape.CircleShape
                    ) {
                        AnimatedContent(
                            targetState = uiState.isDarkMode,
                            transitionSpec = {
                                (fadeIn(animationSpec = tween(200)) + scaleIn(initialScale = 0.85f))
                                    .togetherWith(fadeOut(animationSpec = tween(200)) + scaleOut(targetScale = 0.85f))
                            },
                            label = "DarkModeToggleAnimation"
                        ) { isDark ->
                            if (isDark) {
                                Icon(
                                    imageVector = Icons.Default.DarkMode,
                                    contentDescription = "ライトモードに切り替え"
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Default.LightMode,
                                    contentDescription = "ダークモードに切り替え"
                                )
                            }
                        }
                    }
                }
            )
        },
        // 画面の下のバー（M3 Expressive レスポンシブ・フローティングツールバー）
        bottomBar = {
            val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding(),
                contentAlignment = Alignment.BottomCenter
            ) {
                androidx.compose.material3.Surface(
                    modifier = Modifier
                        .widthIn(max = 520.dp)
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    shape = androidx.compose.foundation.shape.CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    tonalElevation = 0.dp,
                    shadowElevation = 6.dp
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        // 1. スタイルボトムシート展開ボタン
                        androidx.compose.material3.FilledTonalButton(
                            onClick = {
                                haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
                                onOpenFontSettings()
                            },
                            shape = androidx.compose.foundation.shape.CircleShape,
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                        ) {
                            Text("スタイル", style = MaterialTheme.typography.labelLarge)
                        }

                        // 2. ルビボトムシート展開ボタン
                        androidx.compose.material3.FilledTonalButton(
                            onClick = {
                                haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
                                showSettingsSheet = true
                            },
                            shape = androidx.compose.foundation.shape.CircleShape,
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                        ) {
                            Text("ルビ", style = MaterialTheme.typography.labelLarge)
                        }

                        // 3. ツールボトムシート展開ボタン
                        androidx.compose.material3.FilledTonalButton(
                            onClick = {
                                haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
                                showToolsBottomSheet = true
                            },
                            shape = androidx.compose.foundation.shape.CircleShape,
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                        ) {
                            Text("ツール", style = MaterialTheme.typography.labelLarge)
                        }

                        // 4. リアルタイム文字数バッジ（ツールの右側に配置）
                        if (uiState.showWordCountWhileTyping) {
                            androidx.compose.material3.Surface(
                                onClick = {
                                    haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
                                    onOpenWordCountModal()
                                },
                                shape = androidx.compose.foundation.shape.CircleShape,
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                modifier = Modifier.padding(horizontal = 4.dp)
                            ) {
                                Text(
                                    text = "${uiState.characterCount}字",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        // 画面の真ん中（本文を書く場所）に縦書きエディタを配置
        VerticalEditor(
            value = uiState.content,
            initialHtml = uiState.currentHtmlContent,
            onValueChange = onValueChange,
            rubyRequest = rubyRequest,
            onRubyApplied = { rubyRequest = null },
            formatCommand = formatCommand,
            onFormatApplied = { formatCommand = null },
            fontSize = uiState.fontSize,
            fontFamily = uiState.fontFamily,
            fontApplyRequest = uiState.fontApplyRequest,
            onFontApplyConsumed = onConsumeFontApplyRequest,
            onStyleDetected = onStyleDetected,
            onFormatStateDetected = { bold, italic, underline, bullet ->
                isBold = bold
                isItalic = italic
                isUnderline = underline
                isBullet = bullet
            },
            onColorDetected = onColorDetected,
            isRubyListActive = uiState.isRubyListActive,
            targetRubyIndex = uiState.targetRubyIndex,
            onRubyJumpConsumed = onRubyJumpConsumed,
            indentRequest = indentRequest,
            onIndentConsumed = { indentRequest = null },
            indentWidth = uiState.indentWidth,
            paperSize = uiState.paperSize,
            margins = uiState.margins,
            documentTitle = uiState.documentTitle,
            printRequest = uiState.printRequestId,
            onPrintConsumed = onPrintConsumed,
            paragraphStyleRequest = uiState.paragraphStyleRequest,
            onParagraphStyleConsumed = onParagraphStyleConsumed,
            onParagraphStyleDetected = onParagraphStyleDetected,
            showFontSettingsBottomSheet = uiState.showFontSettingsBottomSheet,
            modifier = Modifier.padding(innerPadding)
        )
    }

    // 3. ボトムシート（ルビ設定・管理パネル：タブ切り替えで一覧・検索・解除を統合）
    if (showSettingsSheet) {
        RubyManagementBottomSheet(
            rubyList = uiState.rubyList,
            onApplyRuby = { reading ->
                rubyRequest = "${reading}_${System.currentTimeMillis()}"
            },
            onRemoveRubyCurrentSelection = {
                formatCommand = "removeRuby"
            },
            onRemoveRubyItem = onRemoveRubyItem,
            onSelectRubyItem = onSelectRubyItem,
            onTabChanged = onRubyTabChanged,
            onDismissRequest = {
                showSettingsSheet = false
                onRubyTabChanged(false)
            }
        )
    }

    // 文字・フォント・スタイル設定ボトムシート
    if (uiState.showFontSettingsBottomSheet) {
        StyleSettingsBottomSheet(
            fontSize = uiState.fontSize,
            fontFamily = uiState.selectedFontFamily,
            isBold = isBold,
            isItalic = isItalic,
            isUnderline = isUnderline,
            isBullet = isBullet,
            selectedTextColor = uiState.selectedTextColor,
            customColors = uiState.customColors,
            indentWidth = uiState.indentWidth,
            paperSize = uiState.paperSize,
            margins = uiState.margins,
            currentParagraphStyle = uiState.currentParagraphStyle,
            onParagraphStyleChange = onParagraphStyleChange,
            onFontFamilyChange = onFontFamilyChange,
            onIncreaseFontSize = onIncreaseFontSize,
            onDecreaseFontSize = onDecreaseFontSize,
            onTextColorChange = onTextColorChange,
            onResetTextColor = onResetTextColor,
            onIndentWidthChange = onIndentWidthChange,
            onPaperSizeChange = onPaperSizeChange,
            onMarginChange = onMarginChange,
            onFormatCommand = { cmd ->
                formatCommand = "${cmd}_${System.currentTimeMillis()}"
            },
            onDismissRequest = onCloseFontSettings
        )
    }


    // ツールボトムシート（M3 Expressive 準拠）
    if (showToolsBottomSheet) {
        // PC・横長画面でも途中停止せず最初から全展開し、下まで確実にスクロールできるようにする
        val toolsSheetState = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showToolsBottomSheet = false },
            sheetState = toolsSheetState,
            shape = androidx.compose.foundation.shape.RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 560.dp)
                    .fillMaxWidth()
                    .align(Alignment.CenterHorizontally)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp)
                    .navigationBarsPadding()
                    .padding(bottom = 36.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "ツール",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                    modifier = Modifier.padding(bottom = 8.dp)
                )

                // 1. 端末から開く
                androidx.compose.material3.Surface(
                    onClick = {
                        showToolsBottomSheet = false
                        openLocalFileLauncher.launch(arrayOf("text/plain", "text/html", "text/markdown", "text/*"))
                    },
                    shape = androidx.compose.foundation.shape.RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "端末から開く (.txt)",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                // 2. 端末に保存 (テキスト .txt)
                androidx.compose.material3.Surface(
                    onClick = {
                        showToolsBottomSheet = false
                        pendingExportFormat = com.tatextist.utils.ExportFormat.TXT
                        val title = if (uiState.documentTitle.isNotBlank() && uiState.documentTitle != "名称未定") uiState.documentTitle else "無題"
                        saveLocalFileLauncher.launch("$title.txt")
                    },
                    shape = androidx.compose.foundation.shape.RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "端末に保存 (.txt)",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                // 3. ダウンロード（形式選択ドロップダウン）
                var showDownloadMenu by remember { mutableStateOf(false) }
                Box(modifier = Modifier.fillMaxWidth()) {
                    androidx.compose.material3.Surface(
                        onClick = { showDownloadMenu = true },
                        shape = androidx.compose.foundation.shape.RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "ダウンロード",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Icon(
                                imageVector = Icons.Default.ArrowDropDown,
                                contentDescription = "ダウンロード形式を選択",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    androidx.compose.material3.DropdownMenu(
                        expanded = showDownloadMenu,
                        onDismissRequest = { showDownloadMenu = false }
                    ) {
                        androidx.compose.material3.DropdownMenuItem(
                            text = { Text("Webページ (.html)") },
                            onClick = {
                                showDownloadMenu = false
                                showToolsBottomSheet = false
                                if (!AppConfig.IS_PRO_VERSION) {
                                    proFeatureNotice = "Webページ出力 (.html)"
                                } else {
                                    pendingExportFormat = com.tatextist.utils.ExportFormat.HTML
                                    val title = if (uiState.documentTitle.isNotBlank() && uiState.documentTitle != "名称未定") uiState.documentTitle else "無題"
                                    saveLocalFileLauncher.launch("$title.html")
                                }
                            }
                        )
                        androidx.compose.material3.DropdownMenuItem(
                            text = { Text("マークダウン (.md)") },
                            onClick = {
                                showDownloadMenu = false
                                showToolsBottomSheet = false
                                pendingExportFormat = com.tatextist.utils.ExportFormat.MARKDOWN
                                val title = if (uiState.documentTitle.isNotBlank() && uiState.documentTitle != "名称未定") uiState.documentTitle else "無題"
                                saveLocalFileLauncher.launch("$title.md")
                            }
                        )
                        androidx.compose.material3.DropdownMenuItem(
                            text = { Text("PDFドキュメント (.pdf)") },
                            onClick = {
                                showDownloadMenu = false
                                showToolsBottomSheet = false
                                if (!AppConfig.IS_PRO_VERSION) {
                                    proFeatureNotice = "PDFドキュメント出力 (.pdf) / 印刷"
                                } else {
                                    onPrintRequest()
                                }
                            }
                        )
                    }
                }

                androidx.compose.material3.HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

                // Google Driveに保存
                androidx.compose.material3.Surface(
                    onClick = {
                        showToolsBottomSheet = false
                        if (!AppConfig.IS_PRO_VERSION) {
                            proFeatureNotice = "Google Drive連携"
                        } else {
                            onSaveToCloud()
                        }
                    },
                    enabled = !uiState.isCloudLoading,
                    shape = androidx.compose.foundation.shape.RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Google Driveに保存",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                // Google Driveから開く
                androidx.compose.material3.Surface(
                    onClick = {
                        showToolsBottomSheet = false
                        if (!AppConfig.IS_PRO_VERSION) {
                            proFeatureNotice = "Google Drive連携"
                        } else {
                            onLoadFromCloud()
                        }
                    },
                    shape = androidx.compose.foundation.shape.RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Google Driveから開く",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                // 2. 文字数カウント
                androidx.compose.material3.Surface(
                    onClick = {
                        showToolsBottomSheet = false
                        onOpenWordCountModal()
                    },
                    shape = androidx.compose.foundation.shape.RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "文字数カウント",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                // 3. Drive連携解除（ログイン時のみ）
                if (uiState.isDriveSignedIn) {
                    androidx.compose.material3.HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                    androidx.compose.material3.Surface(
                        onClick = {
                            showToolsBottomSheet = false
                            onSignOutFromCloud()
                        },
                        shape = androidx.compose.foundation.shape.RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.2f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Drive連携解除",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            }
        }
    }

    // 4. 文字カウントモーダル（Web版のWordCountModalに準拠）
    if (uiState.showWordCountModal) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = onCloseWordCountModal,
            shape = androidx.compose.foundation.shape.RoundedCornerShape(28.dp),
            containerColor = MaterialTheme.colorScheme.surface,
            title = {
                Text(
                    text = "文字カウント",
                    style = androidx.compose.material3.MaterialTheme.typography.titleMedium,
                    fontWeight = androidx.compose.ui.text.font.FontWeight.Bold
                )
            },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("文字数（スペースを除く）")
                        Text(
                            text = "${uiState.characterCountWithoutSpaces}",
                            fontWeight = androidx.compose.ui.text.font.FontWeight.Bold
                        )
                    }
                    androidx.compose.material3.HorizontalDivider()

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("文字数")
                        Text(
                            text = "${uiState.characterCount}",
                            fontWeight = androidx.compose.ui.text.font.FontWeight.Bold
                        )
                    }
                    androidx.compose.material3.HorizontalDivider()

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        androidx.compose.material3.Checkbox(
                            checked = uiState.showWordCountWhileTyping,
                            onCheckedChange = onToggleShowWordCountWhileTyping
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "入力中に文字数を表示する",
                            style = androidx.compose.material3.MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = onCloseWordCountModal,
                    shape = androidx.compose.foundation.shape.CircleShape
                ) {
                    Text("OK")
                }
            }
        )
    }

    // 5. Google Drive ファイル選択モーダル
    if (uiState.showFilePickerModal) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = onCloseFilePickerModal,
            shape = androidx.compose.foundation.shape.RoundedCornerShape(28.dp),
            containerColor = MaterialTheme.colorScheme.surface,
            title = {
                Text(
                    text = "Driveから開く",
                    style = androidx.compose.material3.MaterialTheme.typography.titleMedium,
                    fontWeight = androidx.compose.ui.text.font.FontWeight.Bold
                )
            },
            text = {
                if (uiState.cloudFiles.isEmpty()) {
                    Text(
                        text = "保存されているファイルがありません",
                        style = androidx.compose.material3.MaterialTheme.typography.bodyMedium,
                        color = androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    androidx.compose.foundation.lazy.LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 300.dp)
                    ) {
                        items(uiState.cloudFiles.size) { index ->
                            val file = uiState.cloudFiles[index]
                            androidx.compose.material3.Surface(
                                onClick = { onSelectDriveFile(file) },
                                modifier = Modifier.fillMaxWidth(),
                                shape = androidx.compose.foundation.shape.RoundedCornerShape(12.dp),
                                color = androidx.compose.ui.graphics.Color.Transparent
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 12.dp, horizontal = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = file.name,
                                        style = androidx.compose.material3.MaterialTheme.typography.bodyLarge,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                            if (index < uiState.cloudFiles.size - 1) {
                                androidx.compose.material3.HorizontalDivider()
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = onCloseFilePickerModal,
                    shape = androidx.compose.foundation.shape.CircleShape
                ) {
                    Text("キャンセル")
                }
            }
        )
    }

    // 6. 有料版（Pro）提供予定機能の案内ダイアログ
    if (proFeatureNotice != null) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { proFeatureNotice = null },
            shape = androidx.compose.foundation.shape.RoundedCornerShape(28.dp),
            containerColor = MaterialTheme.colorScheme.surface,
            title = {
                Text(
                    text = "有料版（Pro）提供予定機能",
                    style = androidx.compose.material3.MaterialTheme.typography.titleMedium,
                    fontWeight = androidx.compose.ui.text.font.FontWeight.Bold
                )
            },
            text = {
                Text(
                    text = "「${proFeatureNotice}」は、今後の有料版（Pro版）にて提供予定の機能です。\n\n無料版では「端末に保存 (.txt)」や「マークダウン出力 (.md)」をご利用いただけます。",
                    style = androidx.compose.material3.MaterialTheme.typography.bodyMedium,
                    color = androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            confirmButton = {
                Button(
                    onClick = { proFeatureNotice = null },
                    shape = androidx.compose.foundation.shape.CircleShape
                ) {
                    Text("OK")
                }
            }
        )
    }
}
