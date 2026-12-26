# Google Mobile Ads, UMP and ML Kit ship their own consumer R8 rules.
# Keep line numbers so Play Console crash reports stay readable.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# --- AR stack: SceneView + Filament + ARCore (1.1) ---
# Filament and ARCore are JNI-heavy and resolve many classes by name from
# native code. If R8 renames/strips them the signed (minified) build crashes
# even though debug (no minify) runs fine. Keep the whole AR stack.
-keep class com.google.android.filament.** { *; }
-keep class com.google.ar.** { *; }
-keep class io.github.sceneview.** { *; }
# Preserve every JNI entry point app-wide (native method bindings).
-keepclasseswithmembernames,includedescriptorclasses class * {
    native <methods>;
}
-dontwarn com.google.android.filament.**
-dontwarn com.google.ar.**
-dontwarn io.github.sceneview.**

# AGP 9 runs R8 in full mode, which drops constructors only reached by reflection.
# Room (used by WorkManager, which Firebase and AdMob pull in) creates each generated *_Impl database that way:
# without this the release app crashes at launch ("Failed to create an instance of androidx.work.impl.WorkDatabase").
-keep class * extends androidx.room.RoomDatabase { <init>(); }

# ML Kit (subject segmentation, labels, faces) wires its internal components together by reflection;
# full-mode R8 strips fields they need ("Attempt to read from field ... on a null object" in SubjectDetector).
-keep class com.google.mlkit.** { *; }
-keep class com.google.android.gms.internal.mlkit_vision_** { *; }
-keep class com.google.android.gms.internal.mlkit_common.** { *; }

# Firebase finds its components by class name and creates each ComponentRegistrar with its no-argument constructor.
# R8 full mode removed the Crashlytics ones ("Could not instantiate ...CrashlyticsRegistrar: NoSuchMethodException
# <init>"), so Crashlytics never started in release builds. Keep every registrar's constructor.
-keep class * implements com.google.firebase.components.ComponentRegistrar { <init>(); }

# Crash reports name the exception class. R8 merged same-shaped exceptions (our Crash$Handled became a CameraX
# exception), which makes report titles wrong even after the mapping is applied. Keep exception names (and stop
# merging them); unused ones can still be removed.
-keepnames class * extends java.lang.Throwable
