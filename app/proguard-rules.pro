# R8 full mode is on by default. Be as aggressive as possible:
-allowaccessmodification

# Logging is stripped from the release build.
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
    public static int i(...);
}

# Entry points declared in AndroidManifest.xml are kept automatically by AGP.
