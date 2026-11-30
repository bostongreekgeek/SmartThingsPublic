# osmdroid uses reflection for tile sources / providers.
-keep class org.osmdroid.** { *; }
-dontwarn org.osmdroid.**
# Keep enum names stable (stored as strings in the database & backups).
-keepclassmembers enum com.keepgoing.app.** { *; }
