# kotlinx.serialization ships its own consumer rules; nothing reflective in Helm itself.
# The wake-word engine is written in C++ and looks these up by name.
-keep class com.k2fsa.sherpa.onnx.** { *; }
