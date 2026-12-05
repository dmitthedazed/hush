# What R8 must leave alone in the phone app. Components named in a manifest (activities, services, receivers,
# providers) are kept by the build itself, and libraries bring their own rules; this file is for what only Hush knows.

# Plugins are separate APKs built on their own (plugins/coloros, third parties): the AIDL interfaces and the
# vocabulary in :plugin:api are the wire between two binaries, so their names and members must not change.
-keep class com.occaecat.hush.plugin.** { *; }

# Glance creates a widget's action callback from its class name stored in the widget's PendingIntent.
-keep class * implements androidx.glance.appwidget.action.ActionCallback { <init>(); }

# Readable stack traces in logcat and in the headset check's report, without keeping the real file names.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# WorkManager (it comes with Glance) opens its Room database by looking up "WorkDatabase_Impl" and calling its empty
# constructor. The Room version it brings keeps the class but not that constructor, which R8's full mode then removes:
# the app died at start-up with "Failed to create an instance of androidx.work.impl.WorkDatabase".
-keep class * extends androidx.room.RoomDatabase { <init>(); }
