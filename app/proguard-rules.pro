# Keep JNI native bridge classes and PcmSink callbacks intact for prebuilt .so linkage
-keep class com.getmaya.android.** { *; }
-keepclassmembers class com.getmaya.android.** { *; }

# Keep Firestore @Keep models and Moshi JSON models
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod
-keep @androidx.annotation.Keep class * { *; }
