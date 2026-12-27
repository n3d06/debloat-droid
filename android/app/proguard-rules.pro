# libadb finds Conscrypt by reflection, and both have native code
-keep class org.conscrypt.** { *; }
-keep class io.github.muntashirakon.** { *; }
-dontwarn org.conscrypt.**
-dontwarn javax.naming.**
