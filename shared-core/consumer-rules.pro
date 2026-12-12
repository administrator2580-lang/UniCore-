# Consumer ProGuard rules for :shared-core (UniCore Shared Core Layer)
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod
-keep @androidx.annotation.Keep class * { *; }
-keepclassmembers class com.example.data.model.** { *; }
-keepclassmembers class com.unicore.core.** { *; }
