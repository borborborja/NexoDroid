-keepattributes Signature,InnerClasses,EnclosingMethod
# Native entry points used by the optional ADB client in the phone APK.
-keepclasseswithmembernames,includedescriptorclasses class * { native <methods>; }
# The ADB pairing library loads Conscrypt and its TLS exporter via reflection.
-keep class org.conscrypt.OpenSSLProvider { public <init>(...); }
-keep class org.conscrypt.Conscrypt { public static *; }
