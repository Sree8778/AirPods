# PodBridge release shrinking rules.

# The AirPods control channel reaches a hidden BluetoothSocket constructor through HiddenApiBypass,
# which reads its own stub classes' fields by offset. Keep the library intact.
-keep class org.lsposed.hiddenapibypass.** { *; }
-dontwarn org.lsposed.hiddenapibypass.**
-dontwarn dalvik.system.VMRuntime

# osmdroid (Find My map) refers to optional classes it doesn't need.
-dontwarn org.osmdroid.**

# Keep line numbers so crash reports from release builds are readable.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# WorkManager (used by the Glance home-screen widget) creates its Room database by reflection
# (WorkDatabase_Impl). Without this the release build crashes at startup.
-keep class * extends androidx.room.RoomDatabase { <init>(); }
