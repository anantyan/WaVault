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
