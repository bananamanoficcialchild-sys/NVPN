# Keep JNI classes and native bridge methods intact for libciadpi.so and libhev-socks5-tunnel.so
-keep class io.github.bananamanoficcialchild.nvpn.core.NativeCiadpi {
    *;
}
-keep class io.github.bananamanoficcialchild.nvpn.core.NativeTunForwarder {
    *;
}
-keepclasseswithmembernames class * {
    native <methods>;
}
-keep class com.journeyapps.barcodescanner.** { *; }
-dontwarn com.google.zxing.**
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn org.conscrypt.**
-dontwarn org.openjsse.**
-dontwarn org.bouncycastle.**
