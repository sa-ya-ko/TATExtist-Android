package com.tatextist.utils

import android.content.Context
import android.os.Bundle
import com.google.firebase.analytics.FirebaseAnalytics
import com.tatextist.ui.ScreenMode

/**
 * 画面表示イベントの送信インターフェース
 * テスト時はダミー実装へ差し替えることで、Firebase へ通信せずにロジックを検証可能にする
 */
interface AnalyticsEventSender {
    fun logScreenView(screenName: String, screenClass: String)
}

/**
 * Google Analytics for Firebase を使った実機向けの送信実装
 * メモ本文などの個人データは一切扱わず、画面種別名のみ送信する
 */
class FirebaseAnalyticsSender(context: Context) : AnalyticsEventSender {
    private val firebaseAnalytics: FirebaseAnalytics? = runCatching {
        FirebaseAnalytics.getInstance(context.applicationContext)
    }.getOrNull()

    override fun logScreenView(screenName: String, screenClass: String) {
        val analytics = firebaseAnalytics ?: return
        val params = Bundle().apply {
            putString(FirebaseAnalytics.Param.SCREEN_NAME, screenName)
            putString(FirebaseAnalytics.Param.SCREEN_CLASS, screenClass)
        }
        analytics.logEvent(FirebaseAnalytics.Event.SCREEN_VIEW, params)
    }
}

/**
 * アプリ内の画面遷移を Google Analytics 用の画面名へ変換して送信するヘルパー
 */
object AnalyticsHelper {
    fun trackScreen(screenMode: ScreenMode, sender: AnalyticsEventSender) {
        val (screenName, screenClass) = when (screenMode) {
            ScreenMode.LIST -> "note_list" to "NoteListScreen"
            ScreenMode.EDITOR -> "editor" to "EditorScreen"
        }
        sender.logScreenView(screenName = screenName, screenClass = screenClass)
    }
}
