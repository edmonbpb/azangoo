-keepclassmembers class * extends android.app.Application { *; }
-keep class com.azangoo.adhan.core.** { *; }
-dontwarn org.jetbrains.annotations.**

# Insurance only: BazaarUpdater 1.2.0 ships no proguard rules of its own, so a release build
# would otherwise be free to rename the vendor types.
-keep class com.farsitel.bazaar.updater.** { *; }
