-renamesourcefileattribute SourceFile
-keepattributes SourceFile,LineNumberTable,*Annotation*

# App, Activity, Service, BroadcastReceiver, and WorkManager entry points
-keep public class * extends android.app.Application
-keep public class * extends android.app.Activity
-keep public class * extends android.app.Service
-keep public class * extends android.content.BroadcastReceiver
-keep public class * extends androidx.work.ListenableWorker {
  public <init>(android.content.Context, androidx.work.WorkerParameters);
}

# Custom Android Views & ViewPager helpers
-keep public class com.quran.labs.androidquran.ui.translation.TranslationView { *; }
-keep public class com.quran.labs.androidquran.ui.translation.TranslationView$AyahIdSpan { *; }
-keep class com.hisnulmuslimdua.reels.SafeQuranViewPager { *; }

# Enum reflection safety for saved preferences / state models
-keepclassmembers enum com.hisnulmuslimdua.reels.** {
  public static **[] values();
  public static ** valueOf(java.lang.String);
}
-keepclassmembers enum com.quran.mobile.feature.sharestudio.** {
  public static **[] values();
  public static ** valueOf(java.lang.String);
}

# Standard third-party warnings suppression
-dontwarn okio.**
-dontwarn javax.annotation.**
-dontwarn org.codehaus.mojo.animal_sniffer.**
