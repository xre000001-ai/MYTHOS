# Prevent R8 method inlining / register-type coalescing that triggers ART VerifyError on Android 8-11
# in large Jetpack Compose screens (e.g. PlayerScreenKt String/Object register mismatch on API 30).
-dontoptimize

# Keep Kotlinx Serialization models & serializers across ALL modules (R8 full mode safe)
-keepattributes Signature, *Annotation*, InnerClasses, EnclosingMethod, SourceFile, LineNumberTable
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** { *; }
-keep,includedescriptorclasses class **$$serializer { *; }
-keep,includedescriptorclasses class app.mythos.core.model.**$$serializer { *; }
-keep,includedescriptorclasses class app.mythos.core.sources.**$$serializer { *; }
-keep,includedescriptorclasses class app.mythos.core.network.**$$serializer { *; }
-keep,includedescriptorclasses class app.mythos.data.**$$serializer { *; }
-keepclassmembers class app.mythos.core.model.** {
    *** Companion;
}
-keepclassmembers class app.mythos.core.sources.** {
    *** Companion;
}
-keepclassmembers class app.mythos.core.network.** {
    *** Companion;
}
-keepclassmembers class app.mythos.data.** {
    *** Companion;
}
-if @kotlinx.serialization.Serializable class **
-keepclassmembers class <1> {
    static <1>$Companion Companion;
}
-if @kotlinx.serialization.Serializable class ** {
    static **$* *;
}
-keepclassmembers class <2>$<3> {
    kotlinx.serialization.KSerializer serializer(...);
}

# Keep Media3 / ExoPlayer, NuvioTV native decoders (FFmpeg/AV1/IAMF/MPEG-H/libass), and MPV (libmpv 0.2.2)
-dontwarn androidx.media3.**
-keep class androidx.media3.** { *; }
-keep interface androidx.media3.** { *; }
-keep class androidx.media.** { *; }
-keep class androidx.media3.decoder.** { *; }
-keep class androidx.media3.exoplayer.** { *; }
-keep class androidx.media3.ui.** { *; }
-keep class com.nuvio.tv.libass.** { *; }
-keep class is.xyz.mpv.** { *; }
-dontwarn is.xyz.mpv.**
-keep class androidx.media3.exoplayer.upstream.DefaultAllocatorNative {
    native <methods>;
}
-keep class androidx.media3.exoplayer.source.SampleDataQueueNative {
    native <methods>;
}
-keep class androidx.media3.exoplayer.upstream.Allocation {
    <init>(java.nio.ByteBuffer, int, long);
    public long nativeHandle;
}
-keepclasseswithmembernames class * {
    native <methods>;
}

# Keep Room entities & DAOs
-keep class app.mythos.core.database.** { *; }

# Ktor / OkHttp release shrink safety
-dontwarn org.slf4j.**
-dontwarn io.ktor.**

# Keep AndroidSVG decoder classes (Coil coil-svg) under R8 full mode
-keep class com.caverock.androidsvg.** { *; }
-dontwarn com.caverock.androidsvg.**

# Keep Coil GIF / AnimatedImageDecoder classes & ServiceLoader target under R8 full mode
-keep class coil3.gif.** { *; }
-dontwarn coil3.gif.**

# Keep QuickJS JS plugin engine & Jsoup Cheerio under R8 full mode
-keep class com.dokar.quickjs.** { *; }
-dontwarn com.dokar.quickjs.**
-keep class org.jsoup.** { *; }
-dontwarn org.jsoup.**
