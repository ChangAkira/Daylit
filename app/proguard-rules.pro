# Daylit R8 / ProGuard 规则

# 保留源码行号便于排查异常堆栈
-keepattributes SourceFile,LineNumberTable
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod

# 保留所有枚举的 values / valueOf（DataStore 偏好设置按枚举名读写）
-keepclassmembers enum * {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

# Room 实体、DAO 与数据库实现类
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class * { *; }
-keep @androidx.room.Dao interface * { *; }
-keep class com.changakira.daylit.data.model.** { *; }
-keep class com.changakira.daylit.data.database.** { *; }
-keep class com.changakira.daylit.data.dao.** { *; }

# WorkManager Worker 反射构造函数保留
-keep class * extends androidx.work.ListenableWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}

# Kotlin 协程与 Compose 运行时安全保留
-dontwarn kotlinx.coroutines.**
-dontwarn org.intellij.lang.annotations.**

# PP-OCRv5 NCNN JNI 桥接类与返回结构保留（防止 R8 混淆导致 JNI FindClass/GetMethodID 失败）
-keep class com.changakira.daylit.util.PpOcrV5Native { *; }
-keep class com.changakira.daylit.util.PpOcrV5LineResult { *; }
