# Add project specific ProGuard rules here.

# Preserve stack trace line numbers for crash reporting
-keepattributes SourceFile,LineNumberTable
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod

# Preserve native methods invoked via JNI
-keepclassmembers class * {
    native <methods>;
}

# ARCore
-keep class com.google.ar.core.** { *; }
-keepclassmembers class com.google.ar.core.** { *; }
-keep class com.google.ar.schemas.** { *; }
-dontwarn com.google.ar.core.**
-dontwarn com.google.ar.schemas.**

# SceneView & Kotlin Math
-keep class io.github.sceneview.** { *; }
-keepclassmembers class io.github.sceneview.** { *; }
-keep class dev.romainguy.kotlin.math.** { *; }
-dontwarn io.github.sceneview.**

# Filament (JNI bindings and native-instantiated classes)
-keep class com.google.android.filament.** { *; }
-keepclassmembers class com.google.android.filament.** { *; }
-dontwarn com.google.android.filament.**

# Room
-keep class * extends androidx.room.RoomDatabase { *; }
-keep @androidx.room.Entity class * { *; }
-keep @androidx.room.Dao class * { *; }
-keep class androidx.room.paging.** { *; }
-dontwarn androidx.room.paging.**

# Hilt / Dagger
-keep class dagger.hilt.** { *; }
-keep class javax.inject.** { *; }
-keep @dagger.hilt.android.HiltAndroidApp class * { *; }
-keep @dagger.hilt.android.AndroidEntryPoint class * { *; }
-keep @dagger.hilt.android.lifecycle.HiltViewModel class * { *; }
-keepclassmembers class * {
    @javax.inject.Inject <init>(...);
    @javax.inject.Inject <fields>;
}
-dontwarn dagger.hilt.**
