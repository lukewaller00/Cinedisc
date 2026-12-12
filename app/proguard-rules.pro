# kotlinx.serialization
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.**
-keepclassmembers class kotlinx.serialization.json.** { *** Companion; }
-keepclasseswithmembers class kotlinx.serialization.json.** { kotlinx.serialization.KSerializer serializer(...); }
-keep,includedescriptorclasses class com.collector.app.**$$serializer { *; }
-keepclassmembers class com.collector.app.** { *** Companion; }
-keepclasseswithmembers class com.collector.app.** { kotlinx.serialization.KSerializer serializer(...); }
-keepclassmembers enum com.collector.app.data.** {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}
-keepclassmembers @kotlinx.serialization.Serializable class com.collector.app.** { *; }

# Retrofit
-keepattributes Signature, Exceptions
-keep,allowobfuscation,allowshrinking interface retrofit2.Call
-keep,allowobfuscation,allowshrinking class retrofit2.Response
-keep,allowobfuscation,allowshrinking class kotlin.coroutines.Continuation
-dontwarn okhttp3.**
-dontwarn okio.**
