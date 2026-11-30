# MSAL (login Microsoft) memakai refleksi & Gson
-keep class com.microsoft.identity.** { *; }
-keep class com.google.gson.** { *; }
-keep class com.nimbusds.** { *; }
-dontwarn com.microsoft.identity.**
-dontwarn com.nimbusds.**
-dontwarn edu.umd.cs.findbugs.annotations.**
-dontwarn com.google.crypto.tink.**
-dontwarn io.opentelemetry.**
-dontwarn org.bouncycastle.**
-dontwarn org.conscrypt.**
-dontwarn org.openjsse.**
-dontwarn net.jcip.annotations.**
-dontwarn com.google.errorprone.annotations.**
-dontwarn javax.annotation.**
-dontwarn lombok.**
-dontwarn org.slf4j.**
# Hapus semua log debug di build rilis
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
    public static int i(...);
}
