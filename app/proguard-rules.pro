# Keep Kotlinx Serialization models
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** { *; }
-keep,includedescriptorclasses class app.mythos.core.model.**$$serializer { *; }
-keepclassmembers class app.mythos.core.model.** {
    *** Companion;
}

# Keep Media3 / ExoPlayer classes
-keep class androidx.media3.** { *; }

# Keep Room entities
-keep class app.mythos.core.database.** { *; }
