# The map drawer calls its native part by name and picks some classes by name.
-keep class org.oscim.** { *; }
-keep class com.caverock.androidsvg.** { *; }
-dontwarn org.oscim.**
-dontwarn com.caverock.androidsvg.**
-dontwarn org.xmlpull.**
