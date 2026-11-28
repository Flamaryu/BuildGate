# Preserve stack-trace line numbers for Play Console & Crashlytics
-keepattributes SourceFile,LineNumberTable,*Annotation*,Signature,InnerClasses,EnclosingMethod

# Kotlinx Serialization (models, Supabase payloads, Compose type-safe routes)
-keepattributes RuntimeVisibleAnnotations,AnnotationDefault
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class dev.buildgate.app.**$$serializer { *; }
-keepclassmembers class dev.buildgate.app.** {
    *** Companion;
}
-keepclasseswithmembers class dev.buildgate.app.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep @kotlinx.serialization.Serializable class dev.buildgate.app.** { *; }

# Supabase-kt & Ktor
-keep class io.github.jan.supabase.** { *; }
-keep class io.ktor.** { *; }
-dontwarn io.ktor.**
-dontwarn io.github.jan.supabase.**
-dontwarn org.slf4j.**
-dontwarn java.lang.instrument.**
-dontwarn sun.misc.**

# Koin DI
-keep class org.koin.** { *; }
-dontwarn org.koin.**
