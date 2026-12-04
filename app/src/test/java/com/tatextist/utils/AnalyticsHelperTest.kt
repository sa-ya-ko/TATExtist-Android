package com.tatextist.utils

import com.tatextist.ui.ScreenMode
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

/**
 * Google Analytics（画面表示計測）ロジックの単体テスト
 * TDD: JUnit 5
 */
class AnalyticsHelperTest {

    // テスト用のダミー送信機（Firebaseへ通信せず、渡された引数をメモリに記録する）
    private class FakeAnalyticsEventSender : AnalyticsEventSender {
        val loggedScreens = mutableListOf<Pair<String, String>>()

        override fun logScreenView(screenName: String, screenClass: String) {
            loggedScreens.add(screenName to screenClass)
        }
    }

    @Test
    fun trackScreen_whenListMode_logsNoteListScreen() {
        val fakeSender = FakeAnalyticsEventSender()

        AnalyticsHelper.trackScreen(ScreenMode.LIST, fakeSender)

        assertEquals(1, fakeSender.loggedScreens.size)
        assertEquals("note_list" to "NoteListScreen", fakeSender.loggedScreens.first())
    }

    @Test
    fun trackScreen_whenEditorMode_logsEditorScreen() {
        val fakeSender = FakeAnalyticsEventSender()

        AnalyticsHelper.trackScreen(ScreenMode.EDITOR, fakeSender)

        assertEquals(1, fakeSender.loggedScreens.size)
        assertEquals("editor" to "EditorScreen", fakeSender.loggedScreens.first())
    }
}
