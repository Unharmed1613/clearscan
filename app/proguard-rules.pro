# OpenCV's native code looks up Java classes, fields and constructors by name.
-keep class org.opencv.core.** { *; }
-keepclasseswithmembernames class org.opencv.** { native <methods>; }
