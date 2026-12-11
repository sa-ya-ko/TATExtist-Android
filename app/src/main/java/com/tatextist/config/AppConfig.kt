package com.tatextist.config

object AppConfig {
    /**
     * 有料版（Pro版）機能の有効化フラグ
     * - false: 無料版（Pro限定機能のUIボタンを非表示にし、無料機能のみを表示）
     * - true : 有料版 / Pro機能検証用（Google Drive連携、HTML/PDF/JSON/EPUB出力、MDプレビュー、ルビライブ編集、原稿用紙風背景等を有効化）
     */
    const val IS_PRO_VERSION: Boolean = false
}

