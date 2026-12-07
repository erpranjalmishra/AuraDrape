-keepattributes SourceFile,LineNumberTable,*Annotation*,Signature,InnerClasses,EnclosingMethod
-renamesourcefileattribute SourceFile

-keep class com.auradrape.tryon.domain.** { *; }
-keep class com.auradrape.tryon.data.** { *; }
-keep class com.auradrape.tryon.ai.** { *; }
-keep class com.auradrape.tryon.ml.** { *; }
-keep class com.auradrape.tryon.service.** { *; }
-keep class com.google.mlkit.** { *; }
-keep class com.google.android.gms.** { *; }
-keep class com.google.android.odml.** { *; }
-keep class org.tensorflow.** { *; }
-keep class dev.chrisbanes.haze.** { *; }
-keep class coil.** { *; }
-keep class * extends androidx.lifecycle.ViewModel {
    <init>(...);
}
-keepclassmembers class * {
    @androidx.annotation.Keep <fields>;
    @androidx.annotation.Keep <methods>;
}
-keep @androidx.annotation.Keep class * { *; }

-dontwarn java.lang.invoke.*
-dontwarn org.jetbrains.annotations.**
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn com.google.mlkit.**
-dontwarn javax.annotation.**
-dontwarn org.checkerframework.**
-dontwarn com.google.errorprone.annotations.**
