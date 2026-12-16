# Mapsforge reads its themes and symbols by name and uses reflection-free code, but keep it whole to be safe.
-keep class org.mapsforge.** { *; }
-keep class com.caverock.androidsvg.** { *; }
-dontwarn org.mapsforge.**
-dontwarn com.caverock.androidsvg.**
-dontwarn java.awt.**
-dontwarn javax.imageio.**
