# R8 for the Android release build: see onlyDev/PROVIDER_API.md §6.
# Shrinking and optimization only. Without obfuscation, crash stack traces stay readable, and code
# that looks classes up by name (plugins, Koin, Room) keeps working.
-dontobfuscate

-keep class com.rix.mugenx.core.model.** { *; }
-keep class com.rix.mugenx.core.providerapi.** { *; }
-keep class kotlin.** { *; }
-keep class kotlinx.coroutines.** { *; }
-keep class kotlinx.serialization.** { *; }
-keep class okhttp3.** { *; }
-keep class okio.** { *; }

-keep class eu.kanade.tachiyomi.** { *; }
-keep class org.jsoup.** { *; }
-keep class rx.** { *; }
-keep class fi.iki.elonen.** { *; }
-keep class uy.kohesive.injekt.** { *; }
-keep class * extends uy.kohesive.injekt.api.TypeReference { *; }
-keep class androidx.preference.** { *; }
-keep class android.support.v7.preference.** { *; }
-dontwarn rx.internal.util.unsafe.**
-dontwarn org.jsoup.**

-keepattributes *Annotation*, InnerClasses, Signature, EnclosingMethod, RuntimeVisible*Annotations
-keepclassmembers @kotlinx.serialization.Serializable class ** {
    static ** Companion;
    *** Companion;
    static ** INSTANCE;
    kotlinx.serialization.KSerializer serializer(...);
}
-keep class **$$serializer { *; }

-keep class * extends androidx.room.RoomDatabase { <init>(); }

-keep class * extends androidx.work.ListenableWorker { <init>(...); }

-keep class * implements com.google.firebase.components.ComponentRegistrar { <init>(); }

-dontwarn org.slf4j.**
-dontwarn java.lang.management.**
-dontwarn javax.naming.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
