# JARVIS AI — Release R8 / ProGuard Keep Rules

# Preserve line numbers for Crashlytics / Play Console de-obfuscation
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod

# Kotlinx Serialization (type-safe Navigation Compose routes & persisted models)
-keepattributes RuntimeVisibleAnnotations,AnnotationDefault
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.example.**$$serializer { *; }
-keepclassmembers class com.example.** {
    *** Companion;
}
-keepclasseswithmembers class com.example.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# Room Database Entities & DAOs
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class com.example.database.** { *; }
-keepclassmembers class com.example.database.** { *; }

# Firebase AI Logic & App Check
-keep class com.google.firebase.ai.** { *; }
-keep class com.google.firebase.appcheck.** { *; }
-keepclassmembers class com.google.firebase.** { *; }

# OkHttp & Moshi (Weather / OAuth HTTP client)
-dontwarn okhttp3.**
-dontwarn okio.**
-keepclassmembers class com.squareup.moshi.** { *; }
-keep class com.example.oauth.** { *; }
-keep class com.example.tools.WeatherReport { *; }

# Prevent stripping native JNI hooks used by optional offline neural voice runtimes
-keepclasseswithmembernames class * {
    native <methods>;
}
