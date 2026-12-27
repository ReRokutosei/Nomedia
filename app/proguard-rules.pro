# Keep readable stack traces while keeping R8 shrinking and optimization enabled.
-dontobfuscate
-keepattributes SourceFile,LineNumberTable,*Annotation*,Signature,InnerClasses,EnclosingMethod

# Keep basic app rules
-dontwarn kotlin.annotations.jvm.**
