# Engine virtualisasi memakai refleksi dan stub activity/provider.
# Aturan consumer Bcore ikut terbawa; ini pengaman tambahan untuk host.
-keep class go.oclone.** { *; }
-keep class top.niunaijun.blackbox.** { *; }
-keep class top.niunaijun.blackreflection.** { *; }
-dontwarn top.niunaijun.blackbox.**
