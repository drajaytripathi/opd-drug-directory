# the page calls these by name through window.Android
-keepclassmembers class io.github.drajaytripathi.opddrugs.MainActivity$Bridge {
    @android.webkit.JavascriptInterface <methods>;
}
