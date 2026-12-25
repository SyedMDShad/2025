# TDLib talks to its Java classes from native code: keep them as they are.
-keep class org.drinkless.tdlib.** { *; }
-dontwarn org.drinkless.tdlib.**
# Bouncy Castle: only Argon2 is used; keep it whole so nothing it needs is removed.
-keep class org.bouncycastle.crypto.generators.Argon2BytesGenerator { *; }
-keep class org.bouncycastle.crypto.params.Argon2Parameters** { *; }
-dontwarn org.bouncycastle.**
-dontwarn javax.naming.**
