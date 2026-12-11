package com.tatextist.ui

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * About（アプリ情報・権利表記）機能の単体テスト
 * TDD: JUnit 5
 */
class AboutInfoTest {

    @Test
    fun testAppInfo_hasValidNameAndVersion() {
        val info = AboutDataProvider.getAppInfo()
        assertEquals("TATExtist", info.appName)
        assertEquals("1.0.0", info.versionName)
        assertEquals(com.tatextist.BuildConfig.VERSION_NAME, info.versionName)
        assertTrue(info.description.isNotBlank(), "説明文が含まれていること")
    }

    @Test
    fun testOpenSourceLicenses_containsCoreLibraries() {
        val licenses = AboutDataProvider.getOpenSourceLicenses()
        assertFalse(licenses.isEmpty(), "ライセンス一覧が空でないこと")

        // 実際に build.gradle.kts で使用している主要ライブラリが含まれているか検証
        val libraryNames = licenses.map { it.name }
        assertTrue(libraryNames.any { it.contains("AndroidX") }, "AndroidX が含まれていること")
        assertTrue(libraryNames.any { it.contains("Compose") }, "Jetpack Compose が含まれていること")
        assertTrue(libraryNames.any { it.contains("Material") }, "Material 3 が含まれていること")
        assertTrue(libraryNames.any { it.contains("DataStore") }, "AndroidX DataStore が含まれていること")
        assertTrue(libraryNames.any { it.contains("Tink") }, "Google Tink が含まれていること")
        assertTrue(libraryNames.any { it.contains("Google API Client") }, "Google API Client が含まれていること")
        assertTrue(libraryNames.any { it.contains("Kotlin") }, "Kotlin が含まれていること")

        // 未使用のライブラリが含まれていないことを検証
        assertFalse(libraryNames.any { it.contains("Room") }, "未使用の Room が含まれていないこと")

        // 各項目にライセンス名と参照先URLが設定されていることを検証
        assertTrue(licenses.all { it.licenseName.isNotBlank() && it.url.startsWith("https://") })
    }

    @Test
    fun testPrivacyPolicy_hasContent() {
        val privacyPolicy = AboutDataProvider.getPrivacyPolicySummary()
        assertTrue(privacyPolicy.isNotBlank(), "プライバシーポリシーの要約が提供されていること")
        assertTrue(privacyPolicy.contains("プライバシー"), "個人情報の取り扱いについての記載があること")
        assertTrue(privacyPolicy.contains("ローカルストレージ"), "端末内ローカル保存の記載があること")
        assertTrue(privacyPolicy.contains("アクセス解析"), "アナリティクスに関する記載があること")
        assertTrue(privacyPolicy.contains("広告"), "将来の広告配信に関する記載があること")
    }
}
