# QuarkMedia release rules.
# Keep source file names out of the release DEX.
-renamesourcefileattribute SourceFile

# Media3, Compose, Coil, OkHttp and AndroidX publish their own consumer rules.
# Keep the app's entry points referenced from the manifest.
-keep class com.mcloudmusic.app.MainActivity { *; }
-keep class com.mcloudmusic.app.MCloudApplication { *; }
-keep class com.mcloudmusic.app.PlaybackService { *; }
