# Keep AcoustiQ Android entry points, native JNI bridges & USB audio classes
-keep class com.clashprojects.acoustiq.** { *; }
-keepclassmembers class com.clashprojects.acoustiq.** { *; }
-keep class com.decent.usbaudio.** { *; }
-keepclassmembers class com.decent.usbaudio.** { *; }

# Keep smbj runtime protocol handlers and silence unused optional JCA/logging warnings.
-keep class com.hierynomus.** { *; }
-dontwarn org.bouncycastle.pqc.**
-dontwarn org.bouncycastle.jsse.**
-dontwarn javax.naming.**
-dontwarn javax.el.**
-dontwarn org.ietf.jgss.**
-dontwarn org.slf4j.**
