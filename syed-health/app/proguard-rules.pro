# Receivers, services and activities are kept through the manifest.

# Service and activity are kept through the manifest.

# Receivers and activities are kept through the manifest.
-keep class bd.shad.kitchen.TimerReceiver { *; }
-dontwarn com.google.mlkit.**
-dontwarn com.google.android.gms.**
