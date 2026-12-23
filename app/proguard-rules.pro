# Targeted R8 keep rules for WaVault release builds.
# Consumer ProGuard rules for Hilt, Room, WorkManager, DataStore, Media3, Coil 3,
# Biometric, and ML Kit Entity Extraction are bundled in their respective AARs.

# Preserve Type-Safe Navigation Compose @Serializable routes & generated serializers
-keep @kotlinx.serialization.Serializable class com.anantyan.wavault.navigation.* {
    *;
}
-keepclassmembers class com.anantyan.wavault.navigation.* {
    *** Companion;
}
-keepclasseswithmembers class com.anantyan.wavault.navigation.*$Companion {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep class com.anantyan.wavault.navigation.*$$serializer {
    *;
}
-keep enum com.anantyan.wavault.core.model.AttachmentViewerKind {
    *;
}

# R8 full mode strips no-arg constructors when library consumer rules omit member blocks
# (firebase-components 16.1.0 only ships "-keep class * implements ComponentRegistrar").
-keep class * implements com.google.firebase.components.ComponentRegistrar {
    public <init>();
    java.util.List getComponents();
}
-keep class * implements com.google.android.datatransport.runtime.backends.BackendFactory {
    public <init>();
}
