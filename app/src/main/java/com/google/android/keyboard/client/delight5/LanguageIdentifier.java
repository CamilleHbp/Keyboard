package com.google.android.keyboard.client.delight5;

/** JNI descriptors from the extracted Gboard library. */
public final class LanguageIdentifier {
    public static native byte[] identifyLanguageNative(byte[] p0, long p1);
    public static native byte[] identifyLanguagesNative(byte[] p0, long p1);
    public static native void unloadLangIDModelNative(long p0);
    public static native void unloadDictionaryNative(long p0);
    public static native long createLanguageIdentifierNative(byte[] p0);
    public static native void releaseLanguageIdentifierNative(long p0);
    public static native void setLanguageFilterNative(byte[] p0, long p1);
}
