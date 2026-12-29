package com.google.android.keyboard.client.delight5;

/** JNI descriptors from the extracted Gboard library. */
public final class ConceptPredictionApi {
    public static native boolean nativeConceptPredictionIsReady();
    public static native boolean nativeConceptPredictionIsReadyWithHandleNative(long p0);
    public static native java.lang.String[] nativeConceptPredictionPredictEmojis(byte[] p0, int p1, boolean p2);
    public static native java.lang.String[] nativeConceptPredictionPredictEmojisWithHandleNative(long p0, byte[] p1, int p2, boolean p3);
    public static native java.lang.String[] nativeConceptPredictionPredictConcepts(byte[] p0);
    public static native java.lang.String[] nativeConceptPredictionPredictConceptsWithHandleNative(long p0, byte[] p1);
    public static native byte[] nativeConceptPredictionRankedEmojiPrediction(byte[] p0);
    public static native byte[] nativeConceptPredictionRankedEmojiPredictionWithHandleNative(long p0, byte[] p1);
    public static native byte[] nativeConceptPredictionEmojiFromConcept(byte[] p0);
    public static native byte[] nativeConceptPredictionEmojiFromConceptWithHandleNative(long p0, byte[] p1);
    public static native byte[] nativeConceptPredictionConceptList();
    public static native byte[] nativeConceptPredictionConceptListWithHandleNative(long p0);
    public static native boolean nativeConceptPredictionSetUserPreferenceForConcept(byte[] p0, byte[] p1);
    public static native boolean nativeConceptPredictionSetUserPreferenceForConceptWithHandleNative(long p0, byte[] p1, byte[] p2);
    public static native byte[] nativeConceptPredictionGetUserPreference();
    public static native byte[] nativeConceptPredictionGetUserPreferenceWithHandleNative(long p0);
    public static native boolean nativeConceptPredictionSetUserPreference(byte[] p0);
    public static native boolean nativeConceptPredictionSetUserPreferenceWithHandleNative(long p0, byte[] p1);
    public static native byte[] nativeConceptPredictionStopwordList();
    public static native byte[] nativeConceptPredictionStopwordListWithHandleNative(long p0);
}
