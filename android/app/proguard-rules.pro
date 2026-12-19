# kotlinx.serialization ships its own consumer rules for @Serializable classes.
# Navigation's type-safe routes are @Serializable objects and need nothing extra.
#
# OkHttp 5 pulls in optional TLS providers it probes for reflectively; none are
# bundled here, so silence the warnings instead of failing the release build.
-dontwarn org.bouncycastle.**
-dontwarn org.conscrypt.**
-dontwarn org.openjsse.**
