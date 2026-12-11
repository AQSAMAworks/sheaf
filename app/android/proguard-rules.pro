# Sheaf release rules. Libraries ship their own consumer rules; add app-specific keeps here.

# JNA and the UniFFI bindings for the Rust core find classes, fields and callbacks by reflection.
-keep class com.sun.jna.** { *; }
-keepclassmembers class * extends com.sun.jna.** { public *; }
-keep class app.sheaf.core.engine.ffi.** { *; }
-dontwarn java.awt.**
