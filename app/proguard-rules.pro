# ORBIT Launcher — R8 rules for the personal-use release build.
#
# The project has no reflection-based entry points (no Retrofit/Gson/etc.), so
# the default rules are sufficient. Debug-only diagnostics are removed by
# dead-code elimination: every probe call site is guarded with
# `if (BuildConfig.DEBUG)`, so R8 drops the calls and then the
# dev.orbit.launcher.debug.* classes themselves from the release APK.

# Keep the app's own BuildConfig (used by the debug guards above).
-keep class dev.orbit.launcher.BuildConfig { *; }

# AppWidgetHostView subclasses are created by the system through
# AppWidgetHost.createView; keep the base class constructors reachable.
-keep class android.appwidget.AppWidgetHostView { <init>(...); }
