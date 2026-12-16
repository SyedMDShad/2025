# PDF library loads parts by name; keep it whole.
-keep class com.tom_roush.** { *; }
# Tesseract talks to native code.
-keep class com.googlecode.tesseract.android.** { *; }
# Optional parts these libraries can use but this app does not.
-ignorewarnings
-dontwarn **
