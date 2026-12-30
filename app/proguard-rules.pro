# Keep Kotlinx Serialization models
-keepattributes *Annotation*, InnerClasses, EnclosingMethod, Signature, Exceptions
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** { *** Companion; }
-keepclasseswithmembers class kotlinx.serialization.json.** { kotlinx.serialization.KSerializer serializer(...); }
-keep,includedescriptorclasses class com.minimalpulse.music.data.remote.dto.**$$serializer { *; }

# Keep Media3
-dontwarn androidx.media3.**

# Keep Kotlinx Serialization models in core.backup and core.prefs for Release R8 builds
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class com.minimalpulse.music.core.** {
    *** Companion;
}
-keepclasseswithmembers class com.minimalpulse.music.core.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.minimalpulse.music.core.**$$serializer { *; }
-keep class com.minimalpulse.music.core.prefs.** { *; }
-keep class com.minimalpulse.music.core.backup.** { *; }
-keep interface com.minimalpulse.music.data.remote.MusicApiService { *; }

# Rules for NewPipeExtractor
-keep class org.mozilla.javascript.** { *; }
-keep class org.mozilla.classfile.ClassFileWriter
-dontwarn org.mozilla.javascript.tools.**

# Keep domain models & serializers
-keep class com.minimalpulse.music.domain.model.** { *; }
-keep class com.minimalpulse.music.data.local.** { *; }
-keep class com.minimalpulse.music.data.remote.dto.** { *; }

# Keep Retrofit & OkHttp annotations/signatures
-keepattributes Signature, Exceptions
-dontwarn retrofit2.**
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn javax.annotation.**

# Keep NewPipeExtractor runtime classes
-keep class org.schabi.newpipe.extractor.** { *; }
-dontwarn org.schabi.newpipe.extractor.**

# Desktop JDK classes referenced optionally by Rhino (NewPipeExtractor)
-dontwarn java.beans.**
-dontwarn javax.script.**
-dontwarn jdk.dynalink.**
-dontwarn org.mozilla.javascript.engine.**
-dontwarn org.mozilla.javascript.optimizer.**

# === V79 Security Hardening (R8 Flattening & Log Stripping) ===
-repackageclasses 'p'
-allowaccessmodification

# Strip verbose/debug/info logs from Release APKs
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
    public static int i(...);
}

# V106: Explicit keep for WorkManager background ops sync worker
-keep class com.minimalpulse.music.core.sync.RemoteOpsSyncWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}
