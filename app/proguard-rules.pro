# Keep the temporary page-source bridge used on Android 4.2 and 4.3.
-keepattributes *Annotation*
-keepclassmembers class com.es.browser.MainActivity$PageSourceBridge {
    @android.webkit.JavascriptInterface <methods>;
}

# Keep the credential bridge in every build: without this rule R8 strips the
# @JavascriptInterface methods in the release build and password autofill stops.
-keepclassmembers class com.es.browser.** {
    @android.webkit.JavascriptInterface <methods>;
}
