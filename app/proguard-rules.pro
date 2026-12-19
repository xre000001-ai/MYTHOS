# Keep Kotlinx Serialization models across ALL modules (model, network, sources)
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** { *; }
-keep,includedescriptorclasses class app.mythos.core.model.**$$serializer { *; }
-keep,includedescriptorclasses class app.mythos.core.sources.**$$serializer { *; }
-keep,includedescriptorclasses class app.mythos.core.network.**$$serializer { *; }
-keepclassmembers class app.mythos.core.model.** {
    *** Companion;
}
-keepclassmembers class app.mythos.core.sources.** {
    *** Companion;
}
-keepclassmembers class app.mythos.core.network.** {
    *** Companion;
}
-if @kotlinx.serialization.Serializable class **
-keepclassmembers class <1> {
    static <1>$Companion Companion;
}

# Keep Media3 / ExoPlayer classes
-keep class androidx.media3.** { *; }

# Keep Room entities
-keep class app.mythos.core.database.** { *; }

# Ktor / OkHttp release shrink safety
-dontwarn org.slf4j.**
-dontwarn io.ktor.**
