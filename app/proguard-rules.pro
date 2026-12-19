# Keep Kotlinx Serialization generated serializers for local progress backup
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt

-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.firmwarejourney.app.domain.backup.**$$serializer { *; }
-keepclassmembers class com.firmwarejourney.app.domain.backup.** {
    *** Companion;
}
-keepclasseswithmembers class com.firmwarejourney.app.domain.backup.** {
    kotlinx.serialization.KSerializer serializer(...);
}
