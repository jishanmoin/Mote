# Mote ProGuard / R8 rules.
# Components declared in AndroidManifest.xml are kept automatically by AGP.
# Libraries (Compose, Glance, Media3, WorkManager, DataStore) ship their own consumer rules.

# Keep line numbers so crash reports from adb logcat stay readable.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# ActionCallback implementations are instantiated reflectively by Glance (actionRunCallback<T>()).
-keep class * implements androidx.glance.appwidget.action.ActionCallback { *; }
