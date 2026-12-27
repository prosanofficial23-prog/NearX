# Preserve kotlinx.serialization models used for QR pairing payloads and Room metadata
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keep,includedescriptorclasses class com.nearx.**$$serializer { *; }
-keepclassmembers class com.nearx.** {
    *** Companion;
}
-keepclasseswithmembers class com.nearx.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# Keep Room entities and DAOs
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class * { *; }

# Keep ZXing core
-keep class com.google.zxing.** { *; }
