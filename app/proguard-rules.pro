# ProGuard & R8 Optimization Rules for SyncPlay

# Room Database
-keep class * extends androidx.room.RoomDatabase
-dontwarn androidx.room.paging.**

# Kotlinx Serialization
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod
-keepclassmembers class * {
    @kotlinx.serialization.Serializable *;
}
-keep class kotlinx.serialization.json.** { *; }

# Media3 ExoPlayer
-keep class androidx.media3.** { *; }

# Hilt / Dagger
-keep class * extends javax.inject.Provider
