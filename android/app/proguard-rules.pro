# kotlinx.serialization + Retrofit
-keepattributes *Annotation*, InnerClasses, Signature, Exceptions
-keep,includedescriptorclasses class com.rahil.notes.data.**$$serializer { *; }
-keepclassmembers class com.rahil.notes.data.** { *** Companion; }
-keepclasseswithmembers class com.rahil.notes.data.** { kotlinx.serialization.KSerializer serializer(...); }
-keep,allowobfuscation,allowshrinking interface retrofit2.Call
-keep,allowobfuscation,allowshrinking class kotlin.coroutines.Continuation
