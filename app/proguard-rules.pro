# LiteRT-LM's native JNI code resolves classes and methods by name.
-keep class com.google.ai.edge.litertlm.** { *; }

# Keep @Tool / @ToolParam methods so LiteRT-LM reflection can inspect schemas.
-keep class com.nanoassist.app.llm.DeviceToolSet { *; }
-keepclassmembers class com.nanoassist.app.llm.DeviceToolSet {
    @com.google.ai.edge.litertlm.Tool *;
}
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod
