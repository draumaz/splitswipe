# Keep Shizuku reflection target (Shizuku.newProcess)
-keep class rikka.shizuku.Shizuku {
    static rikka.shizuku.ShizukuRemoteProcess newProcess(java.lang.String[], java.lang.String[], java.lang.String);
}
-keep class rikka.shizuku.ShizukuRemoteProcess { *; }
-keep class moe.shizuku.server.IShizukuService { *; }
-keep class moe.shizuku.server.IShizukuService$Stub { *; }
