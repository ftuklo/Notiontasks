# Notion Models (Kotlinx Serialization)
-keepattributes RuntimeVisibleAnnotations, AnnotationDefault
-keepclassmembers class * {
    @kotlinx.serialization.Serializable *;
}
-keep class com.example.notiontasks.data.** { *; }

# Room
-keep class * extends androidx.room.RoomDatabase
-keep class com.example.notiontasks.data.local.** { *; }

# Hilt/Dagger
-keep class dagger.hilt.** { *; }
-keep class com.example.notiontasks.di.** { *; }

# Retrofit
-keepattributes Signature, InnerClasses, EnclosingMethod
-keep @retrofit2.http.* interface * { *; }

# OkHttp
-keepattributes Signature
-keepattributes *Annotation*
-keep class okhttp3.** { *; }
-keep interface okhttp3.** { *; }
-dontwarn okhttp3.**

# Keep ViewModels
-keep class * extends androidx.lifecycle.ViewModel { *; }

# Keep Compose UI State if needed for serialization/restoration
-keep class com.example.notiontasks.ui.** { *; }

# Keep generic signatures for reflection-based serializers
-keepattributes Signature

# Tink / Security Crypto
-dontwarn com.google.errorprone.annotations.**
