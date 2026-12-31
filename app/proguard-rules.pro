# Harita kütüphanesi Java sınıflarına yerel koddan erişir.
-keep class org.maplibre.** { *; }
-dontwarn org.maplibre.**
# Çökme günlüklerinde satır numarası okunabilsin.
-keepattributes SourceFile,LineNumberTable
