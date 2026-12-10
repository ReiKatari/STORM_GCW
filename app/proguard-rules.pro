-keepattributes SourceFile,LineNumberTable
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod
-keepclassmembers enum * { *; }

# Keep JNI bridge and native DTOs intact
-keep class ru.stormgames.gcw.NativeCore { *; }
-keep class ru.stormgames.gcw.RomInfo { *; }
-keep class ru.stormgames.gcw.** { *; }

# Keep app models, preferences, RetroAchievements, and Dual-Mirror Updater DTOs
-keep class com.stormgcw.emulator.model.** { *; }
-keep class com.stormgcw.emulator.data.** { *; }
-keep class com.stormgcw.emulator.update.** { *; }
-keep class com.stormgcw.emulator.vulkandriver.** { *; }
-keep class com.stormgcw.emulator.sgw.** { *; }

# Keep Parcelables & standard JSON/Coil integrations
-keepclassmembers class * implements android.os.Parcelable {
    public static final ** CREATOR;
}
-keep class org.json.** { *; }
-keep class coil.** { *; }
-keep class * implements coil.fetch.Fetcher { *; }
-keep class * implements coil.fetch.Fetcher$Factory { *; }
