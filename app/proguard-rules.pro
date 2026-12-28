# Keep Kotlinx Serialization models
-keepattributes *Annotation*, InnerClasses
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
-keep class com.minimalpulse.music.core.**$$serializer { *; }

# Rules for NewPipeExtractor
-keep class org.mozilla.javascript.** { *; }
-keep class org.mozilla.classfile.ClassFileWriter
-dontwarn org.mozilla.javascript.tools.**
