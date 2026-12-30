# ARCore dùng JNI; giữ API công khai theo yêu cầu của SDK.
-keep class com.google.ar.core.** { *; }
# Bỏ ghi log gỡ lỗi khỏi bản phát hành.
-assumenosideeffects class android.util.Log { public static int v(...); public static int d(...); public static int i(...); }
