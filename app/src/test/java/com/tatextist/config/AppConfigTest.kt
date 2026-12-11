package com.tatextist.config

import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Test

/**
 * アプリ公開設定（無料版／Pro版フラグ）の単体テスト
 * TDD: JUnit 5
 */
class AppConfigTest {

    @Test
    fun testIsProVersion_isFalseForFreeRelease() {
        assertFalse(
            AppConfig.IS_PRO_VERSION,
            "初回無料版リリースでは Pro版フラグ（IS_PRO_VERSION）が false であること"
        )
    }
}
