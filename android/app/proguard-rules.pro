# Kotlinx Serialization
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.keyvault.app.model.**$$serializer { *; }
-keep,includedescriptorclasses class com.keyvault.app.model.** { *; }
-keepclassmembers class com.keyvault.app.model.** {
    *** Companion;
}
-keepclasseswithmembers class com.keyvault.app.model.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# BouncyCastle
-keep class org.bouncycastle.** { *; }
-dontwarn org.bouncycastle.**
-dontwarn javax.naming.**
-dontwarn java.lang.instrument.**
