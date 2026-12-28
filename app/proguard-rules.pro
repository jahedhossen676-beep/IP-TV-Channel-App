# IP TV Channel ProGuard / R8 Release Rules

# Preserve WebView JavaScript bridge methods (YouTube IFrame Live Embed player)
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}
-keep class com.example.ui.screens.player.YouTubeBridgeCallbacks { *; }

# Preserve Firestore data models and Kotlinx Serialization / PropertyName annotations
-keep class com.example.data.model.** { *; }
-keepclassmembers class com.example.data.model.** { *; }
-keep @androidx.annotation.Keep class * { *; }
-keep @com.google.firebase.firestore.IgnoreExtraProperties class * { *; }
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod

# Preserve playback models and checklist structures
-keep class com.example.playback.** { *; }
-keep class com.example.update.AppUpdateInfo { *; }

# Preserve Media3 ExoPlayer & MediaSessionService runtime bindings
-keep class androidx.media3.exoplayer.** { *; }
-keep class androidx.media3.session.** { *; }
-dontwarn androidx.media3.**

# Preserve OkHttp / Conscrypt optional platform bindings cleanly under R8
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**

# Preserve stack trace source file and line numbers for production diagnostics
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Preserve Jetpack Credential Manager & Google Identity Services classes
-if class androidx.credentials.CredentialManager
-keep class androidx.credentials.playservices.** { *; }
-keep class com.google.android.libraries.identity.googleid.** { *; }

# Preserve global Coroutines ServiceLoader crash handler
-keep class com.example.StartupCoroutineCrashHandler { *; }
-keep class com.example.StartupCrashRecorder { *; }
