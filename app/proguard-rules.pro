# ProGuard configuration for Passwd
-keepattributes SourceFile,LineNumberTable

# Preserve view bindings
-keep class com.mhrahmankwoshik.passwd.databinding.** { *; }
