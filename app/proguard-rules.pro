# Tink crypto
-dontwarn com.google.errorprone.annotations.**
-dontwarn javax.annotation.**
-keep class com.google.crypto.tink.** { *; }

# OkHttp
-dontwarn okhttp3.**
-dontwarn okio.**

# Room entities
-keep @androidx.room.Entity class * { *; }
