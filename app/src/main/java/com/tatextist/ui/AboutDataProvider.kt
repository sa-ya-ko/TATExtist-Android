package com.tatextist.ui

/**
 * アプリの基本情報データクラス
 */
data class AppInfo(
    val appName: String,
    val versionName: String,
    val description: String,
    val copyright: String
)

/**
 * オープンソースライセンス情報データクラス
 */
data class OssLicenseItem(
    val name: String,
    val author: String,
    val licenseName: String,
    val url: String
)

/**
 * アプリ情報・権利表記・OSSライセンスを提供するデータプロバイダ
 */
object AboutDataProvider {

    fun getAppInfo(): AppInfo {
        return AppInfo(
            appName = "TATExtist",
            versionName = com.tatextist.BuildConfig.VERSION_NAME,
            description = "思いついた時にすぐ縦書きでメモできるエディタ\n縦書き執筆・青空文庫形式ルビ対応",

            copyright = "© 2026 TATExtist"
        )
    }

    fun getOpenSourceLicenses(): List<OssLicenseItem> {
        return listOf(
            OssLicenseItem(
                name = "AndroidX (Core KTX / Lifecycle / Activity)",
                author = "The Android Open Source Project",
                licenseName = "Apache License 2.0",
                url = "https://developer.android.com/jetpack/androidx"
            ),
            OssLicenseItem(
                name = "Jetpack Compose",
                author = "The Android Open Source Project",
                licenseName = "Apache License 2.0",
                url = "https://developer.android.com/jetpack/compose"
            ),
            OssLicenseItem(
                name = "Material 3 (Material You)",
                author = "The Android Open Source Project",
                licenseName = "Apache License 2.0",
                url = "https://m3.material.io"
            ),
            OssLicenseItem(
                name = "AndroidX DataStore",
                author = "The Android Open Source Project",
                licenseName = "Apache License 2.0",
                url = "https://developer.android.com/topic/libraries/architecture/datastore"
            ),
            OssLicenseItem(
                name = "Google Tink",
                author = "Google LLC",
                licenseName = "Apache License 2.0",
                url = "https://github.com/tink-crypto/tink-java"
            ),
            OssLicenseItem(
                name = "Google API Client / Drive API Client",
                author = "Google LLC",
                licenseName = "Apache License 2.0",
                url = "https://github.com/googleapis/google-api-java-client"
            ),
            OssLicenseItem(
                name = "Firebase Android SDK (Google Analytics)",
                author = "Google LLC",
                licenseName = "Apache License 2.0",
                url = "https://github.com/firebase/firebase-android-sdk"
            ),
            OssLicenseItem(
                name = "Kotlin / Kotlin Coroutines",
                author = "JetBrains s.r.o.",
                licenseName = "Apache License 2.0",
                url = "https://github.com/Kotlin/kotlinx.coroutines"
            )
        )
    }

    fun getPrivacyPolicySummary(): String {
        return """
            【プライバシーポリシー】
            本アプリ「TATExtist」（以下、「当アプリ」）は、ユーザーのプライバシーを尊重し、個人情報の保護に努めます。
            
            1. 執筆データ（テキスト・原稿）の取り扱い
            当アプリ内で作成・保存されたメモ、原稿、設定データは、すべてユーザーの端末内（ローカルストレージ）にのみ保存されます。ユーザーの執筆内容が当方のサーバーに無断で送信・閲覧されることは一切ありません。
            
            2. アクセス解析・品質改善（アナリティクス）
            当アプリでは、サービス向上・不具合修正を目的として、匿名化された利用状況データ（クラッシュログ、利用統計等）を収集するアクセス解析ツール（Google Analytics / Firebase Analytics 等）を利用する場合があります。これらは統計データとしてのみ使用され、個人を特定する情報は含まれません。
            
            3. 広告の配信について
            当アプリでは、今後の運営および機能提供のため、第三者配信事業者（Google AdMob等）による広告を配信する場合があります。広告配信事業者は、最適な広告を表示するために広告IDやCookie等の技術を利用して非個人情報を収集することがあります。
            
            4. 免責事項
            当アプリの利用によって生じたいかなる損害・トラブルについても、開発者は責任を負いかねます。重要な原稿は定期的にエクスポート（外部保存・共有）を行ってください。
            
            5. ポリシーの改定
            本ポリシーは法令やサービス内容の変更に応じて改定されることがあります。
        """.trimIndent()
    }
}
