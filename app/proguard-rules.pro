# DreamLedger (夢账) R8 ProGuard Rules

# kotlinx.serialization
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.dreamledger.app.data.backup.**$$serializer { *; }
-keepclassmembers class com.dreamledger.app.data.backup.** {
    *** Companion;
}
-keepclasseswithmembers class com.dreamledger.app.data.backup.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.dreamledger.app.data.update.**$$serializer { *; }
-keepclassmembers class com.dreamledger.app.data.update.** {
    *** Companion;
}
-keepclasseswithmembers class com.dreamledger.app.data.update.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# Room entities
-keep class com.dreamledger.app.data.local.entity.** { *; }

# Keep compose runtime shader / graphics classes safely
-dontwarn android.graphics.RuntimeShader
-dontwarn android.graphics.RenderEffect

# Keep source file and line numbers so Release crash logs remain actionable
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute DreamLedger
