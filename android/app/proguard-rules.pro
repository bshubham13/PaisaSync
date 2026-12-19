# Targeted ProGuard/R8 rules for PaisaSync Android (Retrofit 2.9 + Gson 2.8.5).
# Note: minifyEnabled is currently false in app/build.gradle; verify minified
# release behavior before enabling R8 in production.

# Preserve generic signatures and annotations required by Retrofit & Gson reflection.
-keepattributes Signature
-keepattributes *Annotation*
-keepattributes EnclosingMethod
-keepattributes InnerClasses

# Preserve Retrofit service interfaces and HTTP method annotations.
-keep,allowobfuscation,allowshrinking interface com.paisasync.android.data.remote.api.** {
    *;
}

# Preserve request/response DTO classes and field names (serialized via Gson without @SerializedName).
-keep class com.paisasync.android.data.remote.dto.** {
    *;
}

# Preserve Retrofit Call<T> / Response<T> generic types.
-keep,allowobfuscation,allowshrinking interface retrofit2.Call
-keep,allowobfuscation,allowshrinking class retrofit2.Response
-keep,allowobfuscation,allowshrinking class kotlin.coroutines.Continuation
