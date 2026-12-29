package com.google.android.keyboard.client.delight5;

/** JNI descriptors from the extracted Gboard library. */
public final class DynamicLm {
    public static native boolean openDynamicLmNative(byte[] p0);
    public static native void closeDynamicLmNative(byte[] p0);
    public static native void flushDynamicLmNative(byte[] p0);
    public static native void clearDynamicLmNative(byte[] p0);
    public static native byte[] getNgramFromDynamicLmNative(byte[] p0);
    public static native void setNgramInDynamicLmNative(byte[] p0);
    public static native byte[] incrementNgramInDynamicLmNative(byte[] p0);
    public static native void pruneDynamicLmIfNeededNative(byte[] p0);
    public static native byte[] iterateOverDynamicLmNative(byte[] p0);
    public static native byte[] getDynamicLmStatsNative(byte[] p0);
    public static native boolean validateDynamicLmNative(byte[] p0);
}
