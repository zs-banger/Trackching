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
-keepattributes SourceFile,LineNumberTable

# If you keep the line number information, uncomment this to
# hide the original source file name.
#-renamesourcefileattribute SourceFile
# P6-12: WorkManager (Reminders) keeps its jobs in a Room database. Room finds WorkDatabase_Impl
# by name and calls its empty constructor, so R8 sees nothing using it and deletes it.
# Without this, the shrunk 1.0.0 crashed on launch:
#   NoSuchMethodException: androidx.work.impl.WorkDatabase_Impl.<init> []
-keep class * extends androidx.room.RoomDatabase { <init>(); }

# P6-12: same cause, one step later. WorkManager makes our Reminders worker from its class name,
# with a (Context, WorkerParameters) constructor. Without this, the shrunk app opens, but the
# daily reminder check would crash the first time it runs.
-keep class * extends androidx.work.ListenableWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}
