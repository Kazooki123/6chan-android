# 6chan Android client - release shrinking rules.

# kotlinx.serialization 
# Keep the generated serializers for our API models.
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.**
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.sixchan.client.data.api.**$$serializer { *; }
-keepclassmembers class com.sixchan.client.data.api.** {
    *** Companion;
}
-keepclasseswithmembers class com.sixchan.client.data.api.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# Retrofit 
# Retrofit ships consumer rules; these keep the API interface intact for the
# dynamic proxy used by Retrofit.create().
-keepattributes Signature, Exceptions
-keepclassmembers,allowshrinking,allowobfuscation interface com.sixchan.client.data.api.SixChanApi {
    *;
}
