# The page script talks to these methods by name.
-keepclassmembers class bd.shad.browser.Bridge {
    @android.webkit.JavascriptInterface <methods>;
}
-keepattributes JavascriptInterface
