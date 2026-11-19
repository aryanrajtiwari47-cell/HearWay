# Keep MapLibre Native JNI & Style classes
-keep class org.maplibre.android.** { *; }
-dontwarn org.maplibre.android.**

# Keep Room Database Entities & DAOs
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class * { *; }
-keep class com.quantamspark.hearway.core.data.local.** { *; }

# Keep Retrofit & Networking DTOs
-keep class com.quantamspark.hearway.core.network.** { *; }
-keepattributes Signature, InnerClasses, EnclosingMethod
-keepattributes RuntimeVisibleAnnotations, RuntimeVisibleParameterAnnotations

# Keep Android Auto CarAppService & Screen classes
-keep class androidx.car.app.** { *; }
-keep class com.quantamspark.hearway.auto.** { *; }

# Keep TensorFlow Lite / LiteRT JNI & ML Kit Face Detection
-keep class org.tensorflow.lite.** { *; }
-dontwarn org.tensorflow.lite.**
-keep class com.google.mlkit.vision.face.** { *; }
-dontwarn com.google.mlkit.**

# Keep Gson SerializedName fields
-keepclassmembers,allowobfuscation class * {
    @com.google.gson.annotations.SerializedName <fields>;
}
