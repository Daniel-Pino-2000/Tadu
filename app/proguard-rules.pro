# Tadu ProGuard / R8 rules
#
# Firebase and AndroidX ship their own consumer rules. The rules below cover
# model classes that are read/written through reflection by Firestore.
#
# Docs: https://developer.android.com/build/shrink-code

# Firestore maps documents to data classes via reflection.
-keepclassmembers class com.myapp.tadu.data.** {
    *;
}
-keep class com.myapp.tadu.data.remote.User { *; }

# Firebase creates its component registrars by reflection. Since AGP 9, R8 no longer keeps
# the default constructor of a class unless the rule names it, and Firebase's own rule doesn't.
-keep class * implements com.google.firebase.components.ComponentRegistrar {
    void <init>();
}

# Keep annotations and generic signatures used by reflection-based libraries.
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod

# Preserve line numbers so release crash reports remain useful.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
