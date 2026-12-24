# JSON is serialized explicitly, without reflection or field-name dependencies.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

-keep class dev.vitreo.launcher.graphics.AxiomNativeRender {
    private static native *;
}
