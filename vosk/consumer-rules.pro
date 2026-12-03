# Keep rules for apps that use this module with R8. Neither vosk-android nor JNA bring their own.
#
# Vosk calls its native library through JNA (direct mapping in org.vosk.LibVosk); JNA finds
# classes, fields and native methods by name, from Java and from C.
-keep class com.sun.jna.** { *; }
-keep class * implements com.sun.jna.** { *; }
-keep class org.vosk.** { *; }
# JNA refers to AWT classes that Android does not have; they are never reached there.
-dontwarn java.awt.**
