# ProGuard for the desktop release builds (runRelease, packageRelease*): see onlyDev/PROVIDER_API.md §6.
# Only shrinking: obfuscation and optimization are off (build.gradle.kts), so reflection by name keeps working.

-keep class com.rix.mugenx.core.model.** { *; }
-keep class com.rix.mugenx.core.providerapi.** { *; }
-keep class kotlin.** { *; }
-keep class kotlinx.coroutines.** { *; }
-keep class kotlinx.serialization.** { *; }
-keep class okhttp3.** { *; }
-keep class okio.** { *; }

-keep class eu.kanade.tachiyomi.** { *; }
-keep class com.rix.mugenx.core.extensioncompat.** { *; }
-keep class android.** { *; }
-keep class androidx.preference.** { *; }
-keep class com.rix.mugenx.androidshim.** { *; }
-keep class org.json.** { *; }
-keep class org.jsoup.** { *; }
-keep class rx.** { *; }
-keep class fi.iki.elonen.** { *; }
-keep class uy.kohesive.injekt.** { *; }
-keep class * extends uy.kohesive.injekt.api.TypeReference { *; }
-keep class com.googlecode.d2j.** { *; }
-keep class org.objectweb.asm.** { *; }
-keep class net.dongliu.apk.parser.** { *; }
-keep class com.android.apksig.** { *; }

-keepclassmembers enum * {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

-keepattributes *Annotation*, InnerClasses, Signature, EnclosingMethod, RuntimeVisible*Annotations
-keepclassmembers @kotlinx.serialization.Serializable class ** {
    static ** Companion;
    *** Companion;
    static ** INSTANCE;
    kotlinx.serialization.KSerializer serializer(...);
}
-keep class **$$serializer { *; }

-keep class * extends androidx.room.RoomDatabase { <init>(); }
-keep class **_Impl { *; }
-keep class androidx.sqlite.** { *; }

-keep class * implements coil3.util.FetcherServiceLoaderTarget { *; }
-keep class * implements coil3.util.DecoderServiceLoaderTarget { *; }

-keep class org.freedesktop.dbus.** { *; }
-keep class com.rix.mugenx.core.data.linux.** { *; }
-keep class com.rix.mugenx.core.ui.platform.linux.** { *; }
-keep class com.jetbrains.** { *; }
-keep interface * extends org.freedesktop.dbus.interfaces.DBusInterface { *; }
-keep class * implements org.freedesktop.dbus.interfaces.DBusInterface { *; }
-keep class * extends org.freedesktop.dbus.messages.DBusSignal { *; }
-dontwarn org.freedesktop.dbus.**

-keep class io.ktor.** { *; }

-keep class uk.co.caprica.** { *; }
-keep class com.sun.jna.** { *; }
-keep class * implements com.sun.jna.** { *; }
-keep interface com.rix.mugenx.core.player.LibMpv { *; }
-keep interface com.rix.mugenx.core.player.ShellFolders { *; }
-keep interface com.rix.mugenx.core.player.LibMpv$* { *; }

-dontwarn **
-dontnote **
