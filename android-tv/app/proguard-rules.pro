# Kotlin metadata & annotations (required by Moshi KotlinJsonAdapterFactory & kotlinx.serialization)
-keepattributes *Annotation*, Signature, InnerClasses, EnclosingMethod
-keep class kotlin.Metadata { *; }

# Kotlinx Serialization (TvHistoryItem)
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** { *** Companion; }
-keepclasseswithmembers class kotlinx.serialization.json.** { kotlinx.serialization.KSerializer serializer(...); }
-keep,includedescriptorclasses class com.kvtube.tv.**$$serializer { *; }
-keepclassmembers class com.kvtube.tv.** { *** Companion; }
-keepclasseswithmembers class com.kvtube.tv.** { kotlinx.serialization.KSerializer serializer(...); }
-keep class com.kvtube.tv.data.repository.TvHistoryItem { *; }

# Moshi / Retrofit models & API interfaces
-keep class com.kvtube.tv.data.model.** { *; }
-keep class com.kvtube.tv.data.api.** { *; }
-keep class com.squareup.moshi.** { *; }
-keep @com.squareup.moshi.JsonClass class *
-keepclassmembers class * {
    @com.squareup.moshi.FromJson <methods>;
    @com.squareup.moshi.ToJson <methods>;
}
-keepattributes RuntimeVisibleAnnotations, RuntimeVisibleParameterAnnotations
-keep,allowobfuscation,allowshrinking interface retrofit2.Call
-keep,allowobfuscation,allowshrinking class retrofit2.Response
-keep,allowobfuscation,allowshrinking class kotlin.coroutines.Continuation

# OkHttp & Okio
-dontwarn okhttp3.**
-dontwarn okio.**
-keep class okhttp3.** { *; }
-keep interface okhttp3.** { *; }

# Media3 / ExoPlayer
-keep class androidx.media3.** { *; }

# NewPipeExtractor & Rhino JS engine
-keep class org.schabi.newpipe.** { *; }
-keep class org.mozilla.javascript.** { *; }
-dontwarn java.beans.**
-dontwarn javax.script.**
-dontwarn org.mozilla.javascript.**
