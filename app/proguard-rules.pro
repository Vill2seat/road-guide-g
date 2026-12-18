# Add project specific ProGuard rules here.
# You can control the set of applied configuration files using the
# proguardFiles setting in build.gradle.
#
# For more details, see
#   http://developer.android.com/guide/developing/tools/proguard.html

# If your project uses WebView with JS, uncomment the following
# and specify the fully qualified class name to the JavaScript interface
# class:
#-keepclassmembers class fqcn.of.javascript.interface.for.webview {
#   public *;
#}

# Uncomment this to preserve the line number information for
# debugging stack traces.
#-keepattributes SourceFile,LineNumberTable

# If you keep the line number information, uncomment this to
# hide the original source file name.
#-renamesourcefileattribute SourceFile

# Preserve Kotlin metadata & Moshi @JsonClass generated adapters
-keepclassmembers class * {
    @com.squareup.moshi.* <fields>;
}
-keep @com.squareup.moshi.JsonClass class * { *; }
-keep class **JsonAdapter {
    public <init>(com.squareup.moshi.Moshi);
    public <init>(com.squareup.moshi.Moshi, java.lang.reflect.Type[]);
}
-keep class com.example.data.model.** { *; }
-keep class com.example.data.local.** { *; }
-keep class com.example.domain.ProcessedUrbanGreenZone { *; }
-keep class com.example.domain.DailyJourneySummary { *; }
-keep class com.example.domain.DailyJourneySegmentSummary { *; }
-keep class com.example.domain.DailyStaySummary { *; }

# Room entities, DAOs, and database classes
-keep @androidx.room.Entity class * { *; }
-keep @androidx.room.Dao interface * { *; }
-keep class * extends androidx.room.RoomDatabase { *; }

# Retrofit service interfaces and DTOs
-keepattributes Signature,InnerClasses,EnclosingMethod
-keep interface com.example.data.api.* { *; }
-keep class com.example.data.api.*Dto { *; }
-keep class com.example.data.api.*Response { *; }

# MapLibre native & Java callbacks
-keep class org.maplibre.** { *; }
-dontwarn org.maplibre.**

# Google Play Services Location / Geofencing / ActivityRecognition & WorkManager
-keep class com.google.android.gms.location.** { *; }
-keep class * extends androidx.work.ListenableWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}

