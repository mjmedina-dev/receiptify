# org.json + manual serialization, no reflection.
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
}
# ML Kit looks its parts up by name, from the manifest, and makes them with their empty constructor.
-keep class * implements com.google.firebase.components.ComponentRegistrar { <init>(); }
# Tesseract's native code reaches into its classes by name.
-keep class com.googlecode.tesseract.android.** { *; }
# CameraX finds the camera's own set-up by name, from the manifest.
-keep class * implements androidx.camera.core.CameraXConfig$Provider { <init>(); }
