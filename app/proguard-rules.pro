# Add project specific ProGuard / R8 rules here.
# https://developer.android.com/build/shrink-code

# WebView と Kotlin をつなぐ @JavascriptInterface メソッドが
# R8 の最適化・難読化で削除・リネームされないよう保護
-keepattributes *Annotation*
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}
-keepclassmembers class com.tatextist.ui.VerticalEditorKt$* {
    @android.webkit.JavascriptInterface <methods>;
}

# データモデル・JSON シリアライズ対象クラスのフィールド名を保持
-keep class com.tatextist.data.NoteItem { *; }
-keep class com.tatextist.data.DriveFileInfo { *; }
-keep class com.tatextist.utils.RubyItem { *; }

# Google API Client (将来の Pro 版 Google Drive 連携用)
-dontwarn com.google.api.client.**
-dontwarn com.google.common.**
-dontwarn org.apache.commons.**
