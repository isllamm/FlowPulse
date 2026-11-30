# ProGuard (R8) rules for the prod release build (see androidApp/build.gradle.kts).
# The default Android rules come from proguard-android-optimize.txt and each library brings its own rules.
# Add a rule here only when a library or the app needs it, and say why.

# Keep file names and line numbers, so a crash from a prod build can be read again with the mapping file
# (androidApp/build/outputs/mapping/prodRelease/mapping.txt).
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
