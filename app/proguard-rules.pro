# Island ProGuard / R8 Rules
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod,RuntimeVisibleAnnotations,AnnotationDefault

# Kotlinx Serialization & Navigation Compose Type-Safe Routes
-dontwarn kotlinx.serialization.**
-keepclassmembers class * {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.example.ui.navigation.** { *; }
-keep,includedescriptorclasses class com.example.ui.navigation.**$$serializer { *; }
-keep,includedescriptorclasses class com.example.domain.model.** { *; }
-keep,includedescriptorclasses class com.example.domain.model.**$$serializer { *; }

# Room & WorkManager
-keep class * extends androidx.room.RoomDatabase
-keep class com.example.data.local.** { *; }
-keep class com.example.worker.** { *; }

# Accessibility, NotificationListener, Keep-Alive, Recording & Boot components
-keep class com.example.overlay.IslandAccessibilityService { *; }
-keep class com.example.feature.notifications.IslandNotificationListenerService { *; }
-keep class com.example.system.IslandBootReceiver { *; }
-keep class com.example.system.IslandKeepAliveService { *; }
-keep class com.example.feature.recording.IslandScreenRecordService { *; }
-keep class com.example.feature.recording.IslandCapturePermissionActivity { *; }
