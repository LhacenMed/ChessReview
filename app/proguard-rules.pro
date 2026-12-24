# chesslib is used through its public API only; keep it whole, it is small.
-keep class com.github.bhlangonijr.chesslib.** { *; }

# ONNX Runtime's native code finds its Java classes, fields and methods by name: renamed, the app dies in OrtSession.run.
-keep class ai.onnxruntime.** { *; }
