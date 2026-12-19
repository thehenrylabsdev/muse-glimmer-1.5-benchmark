# Kotlinx Serialization
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class dev.thehenrylabs.museglimmer.data.**$$serializer { *; }
-keepclassmembers class dev.thehenrylabs.museglimmer.data.** {
    *** Companion;
}
-keepclasseswithmembers class dev.thehenrylabs.museglimmer.data.** {
    kotlinx.serialization.KSerializer serializer(...);
}
