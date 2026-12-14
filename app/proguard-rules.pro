# JavaScript bridge used by the "Pick on page" helper
-keepclassmembers class com.kelasyar.app.PickActivity$Bridge {
    @android.webkit.JavascriptInterface <methods>;
}
# encrypted preferences (Tink) reference optional annotation classes
-dontwarn com.google.errorprone.annotations.**
-dontwarn javax.annotation.**
-dontwarn org.checkerframework.**
