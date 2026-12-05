/*
 * Extra JNI entry point used by BaritoneAndroidPatch to verify, at runtime,
 * that the native library it just dlopen()ed is really the Android build and
 * that its code can execute.  This file is copied into every nether-pathfinder
 * source tree before the Android build; it never overrides JNI_OnLoad.
 */
#include <jni.h>

extern "C" JNIEXPORT jint JNICALL
Java_dev_evernight_baritoneandroidpatch_NativeProbe_probe(JNIEnv*, jclass) {
    return 0x42415031; /* "BAP1" */
}
