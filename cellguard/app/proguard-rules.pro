# CELLGUARD release rules
-keepattributes *Annotation*, InnerClasses, Signature
-dontwarn kotlinx.serialization.**
-keepclassmembers class dev.cellguard.app.** {
    *** Companion;
}
-keepclasseswithmembers class dev.cellguard.app.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class dev.cellguard.app.**$$serializer { *; }
