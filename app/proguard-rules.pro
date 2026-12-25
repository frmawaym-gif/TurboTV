# Keep Room, Gson, Vosk, ML Kit classes
-keepattributes Signature, InnerClasses, EnclosingMethod
-keep class com.turbotv.player.data.model.** { *; }
-keep class com.turbotv.player.data.backup.** { *; }
-keep class org.vosk.** { *; }
-keep class com.sun.jna.** { *; }
-dontwarn com.sun.jna.**
