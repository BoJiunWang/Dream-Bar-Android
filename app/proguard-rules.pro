# ==============================================================================
# Dream Bar — R8 / ProGuard 規則（minSdk 36 / Firebase / Room / WorkManager）
# ==============================================================================

# 保留行號與原始檔名，供 Firebase Crashlytics 上傳 mapping 後完整還原堆疊追蹤
-keepattributes SourceFile,LineNumberTable,Signature,InnerClasses,EnclosingMethod,RuntimeVisibleAnnotations
-renamesourcefileattribute SourceFile

# 保留所有標註 @Keep 的類別與成員（含 Firestore DTO）
-keep @androidx.annotation.Keep class * { *; }

# 明確保留 Cloud Firestore 反序列化 DTO（toObject / toObjects 需無參建構子與原屬性名）
-keep class io.github.bojiunwang.dreambar.data.remote.FirestoreInstallment { *; }
-keep class io.github.bojiunwang.dreambar.data.remote.FirestoreBankSetting { *; }

# 保留 Room Database 實作與 Entity 結構
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class * { *; }

# 保留 WorkManager 背景提醒 Worker（反射建構）
-keep class io.github.bojiunwang.dreambar.system.PaymentReminderWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}

# 保留 Firestore 模型欄位序列化與反序列化所需之 Getter/Setter
-keepclassmembers class io.github.bojiunwang.dreambar.data.remote.Firestore* {
    <fields>;
    <methods>;
}

# 保留 Jetpack Glance ActionCallback 無參建構子（RunCallbackAction 反射實例化必備）
-keep class * implements androidx.glance.appwidget.action.ActionCallback {
    public <init>();
}
-keep class io.github.bojiunwang.dreambar.widget.** { *; }

# 保留 Google Play Services Code Scanner（AAR 未內附 consumer ProGuard 規則，避免 R8 Full Mode 誤刪）
-keep class com.google.mlkit.vision.codescanner.** { *; }
-keep class com.google.android.gms.internal.mlkit_code_scanner.** { *; }
-dontwarn com.google.android.gms.internal.mlkit_code_scanner.**
