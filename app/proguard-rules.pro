# Keep youtubedl-android, FFmpeg JNI, and Jackson JSON mapping classes
-keep class com.yausername.** { *; }
-keep class com.fasterxml.jackson.** { *; }
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod,SourceFile,LineNumberTable

-dontwarn com.fasterxml.jackson.**
-dontwarn java.beans.**
-dontwarn javax.naming.**
-dontwarn org.w3c.dom.bootstrap.**
-dontwarn org.apache.commons.io.**
