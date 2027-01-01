# Keep kotlinx.serialization & Room models
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.pifu.ledger.**$$serializer { *; }
-keepclassmembers class com.pifu.ledger.** {
    *** Companion;
}
