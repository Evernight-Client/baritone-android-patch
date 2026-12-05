/*
 * JNI symbol aliases for the relocated pathfinder class name used by newer
 * Baritone builds: baritone.process.elytra.pathfinder.NetherPathfinder.
 *
 * JNI resolves a native method by the symbol derived from its declaring class,
 * so a class that was moved out of dev.babbaj.* needs matching symbol names.
 * Every wrapper below forwards to the real nether-pathfinder implementation
 * that is compiled into the same shared object.  Signatures are the
 * nether-pathfinder 1.6 API.
 */
#include <jni.h>

extern "C" {
JNIEXPORT jlong JNICALL
Java_dev_babbaj_pathfinder_NetherPathfinder_newContext(JNIEnv*, jclass, jlong, jstring, jint, jint, jboolean);
JNIEXPORT void JNICALL
Java_dev_babbaj_pathfinder_NetherPathfinder_freeContext(JNIEnv*, jclass, jlong);
JNIEXPORT void JNICALL
Java_dev_babbaj_pathfinder_NetherPathfinder_insertChunkData(JNIEnv*, jclass, jlong, jint, jint, jbooleanArray);
JNIEXPORT jlong JNICALL
Java_dev_babbaj_pathfinder_NetherPathfinder_allocateAndInsertChunk(JNIEnv*, jclass, jlong, jint, jint);
JNIEXPORT jlong JNICALL
Java_dev_babbaj_pathfinder_NetherPathfinder_getChunkOrDefault(JNIEnv*, jclass, jlong, jint, jint, jboolean);
JNIEXPORT jlong JNICALL
Java_dev_babbaj_pathfinder_NetherPathfinder_getChunk(JNIEnv*, jclass, jlong, jint, jint);
JNIEXPORT jboolean JNICALL
Java_dev_babbaj_pathfinder_NetherPathfinder_setChunkState(JNIEnv*, jclass, jlong, jint, jint, jboolean);
JNIEXPORT jboolean JNICALL
Java_dev_babbaj_pathfinder_NetherPathfinder_hasChunkFromJava(JNIEnv*, jclass, jlong, jint, jint);
JNIEXPORT void JNICALL
Java_dev_babbaj_pathfinder_NetherPathfinder_cullFarChunks(JNIEnv*, jclass, jlong, jint, jint, jint);
JNIEXPORT jobject JNICALL
Java_dev_babbaj_pathfinder_NetherPathfinder_pathFind(JNIEnv*, jclass, jlong, jint, jint, jint, jint, jint, jint,
                                                     jboolean, jboolean, jint, jboolean, jdouble);
JNIEXPORT void JNICALL
Java_dev_babbaj_pathfinder_NetherPathfinder_raytrace0(JNIEnv*, jclass, jlong, jint, jint, jdoubleArray, jdoubleArray,
                                                      jbooleanArray, jdoubleArray);
JNIEXPORT jint JNICALL
Java_dev_babbaj_pathfinder_NetherPathfinder_isVisibleMulti0(JNIEnv*, jclass, jlong, jint, jint, jdoubleArray,
                                                            jdoubleArray, jboolean);
JNIEXPORT jboolean JNICALL
Java_dev_babbaj_pathfinder_NetherPathfinder_isVisible(JNIEnv*, jclass, jlong, jint, jdouble, jdouble, jdouble,
                                                      jdouble, jdouble, jdouble);
JNIEXPORT jboolean JNICALL
Java_dev_babbaj_pathfinder_NetherPathfinder_cancel(JNIEnv*, jclass, jlong);
JNIEXPORT jlong JNICALL
Java_dev_babbaj_pathfinder_NetherPathfinder_getX2Index(JNIEnv*, jclass);
}

extern "C" {
JNIEXPORT jlong JNICALL
Java_baritone_process_elytra_pathfinder_NetherPathfinder_newContext(JNIEnv* env, jclass cls, jlong seed, jstring dir,
                                                                    jint dim, jint maxHeight, jboolean alloc) {
    return Java_dev_babbaj_pathfinder_NetherPathfinder_newContext(env, cls, seed, dir, dim, maxHeight, alloc);
}

JNIEXPORT void JNICALL
Java_baritone_process_elytra_pathfinder_NetherPathfinder_freeContext(JNIEnv* env, jclass cls, jlong ctx) {
    Java_dev_babbaj_pathfinder_NetherPathfinder_freeContext(env, cls, ctx);
}

JNIEXPORT void JNICALL
Java_baritone_process_elytra_pathfinder_NetherPathfinder_insertChunkData(JNIEnv* env, jclass cls, jlong ctx, jint x,
                                                                         jint z, jbooleanArray data) {
    Java_dev_babbaj_pathfinder_NetherPathfinder_insertChunkData(env, cls, ctx, x, z, data);
}

JNIEXPORT jlong JNICALL
Java_baritone_process_elytra_pathfinder_NetherPathfinder_allocateAndInsertChunk(JNIEnv* env, jclass cls, jlong ctx,
                                                                                jint x, jint z) {
    return Java_dev_babbaj_pathfinder_NetherPathfinder_allocateAndInsertChunk(env, cls, ctx, x, z);
}

JNIEXPORT jlong JNICALL
Java_baritone_process_elytra_pathfinder_NetherPathfinder_getChunkOrDefault(JNIEnv* env, jclass cls, jlong ctx, jint x,
                                                                           jint z, jboolean solid) {
    return Java_dev_babbaj_pathfinder_NetherPathfinder_getChunkOrDefault(env, cls, ctx, x, z, solid);
}

JNIEXPORT jlong JNICALL
Java_baritone_process_elytra_pathfinder_NetherPathfinder_getChunk(JNIEnv* env, jclass cls, jlong ctx, jint x, jint z) {
    return Java_dev_babbaj_pathfinder_NetherPathfinder_getChunk(env, cls, ctx, x, z);
}

JNIEXPORT jboolean JNICALL
Java_baritone_process_elytra_pathfinder_NetherPathfinder_setChunkState(JNIEnv* env, jclass cls, jlong ctx, jint x,
                                                                       jint z, jboolean fromJava) {
    return Java_dev_babbaj_pathfinder_NetherPathfinder_setChunkState(env, cls, ctx, x, z, fromJava);
}

JNIEXPORT jboolean JNICALL
Java_baritone_process_elytra_pathfinder_NetherPathfinder_hasChunkFromJava(JNIEnv* env, jclass cls, jlong ctx, jint x,
                                                                          jint z) {
    return Java_dev_babbaj_pathfinder_NetherPathfinder_hasChunkFromJava(env, cls, ctx, x, z);
}

JNIEXPORT void JNICALL
Java_baritone_process_elytra_pathfinder_NetherPathfinder_cullFarChunks(JNIEnv* env, jclass cls, jlong ctx, jint x,
                                                                       jint z, jint maxDistance) {
    Java_dev_babbaj_pathfinder_NetherPathfinder_cullFarChunks(env, cls, ctx, x, z, maxDistance);
}

JNIEXPORT jobject JNICALL
Java_baritone_process_elytra_pathfinder_NetherPathfinder_pathFind(JNIEnv* env, jclass cls, jlong ctx, jint x1, jint y1,
                                                                  jint z1, jint x2, jint y2, jint z2, jboolean atLeastX4,
                                                                  jboolean refine, jint timeoutMs, jboolean defaultAir,
                                                                  jdouble fakeChunkCost) {
    return Java_dev_babbaj_pathfinder_NetherPathfinder_pathFind(env, cls, ctx, x1, y1, z1, x2, y2, z2, atLeastX4, refine,
                                                                timeoutMs, defaultAir, fakeChunkCost);
}

JNIEXPORT void JNICALL
Java_baritone_process_elytra_pathfinder_NetherPathfinder_raytrace0(JNIEnv* env, jclass cls, jlong ctx, jint fakeChunkMode,
                                                                   jint inputs, jdoubleArray start, jdoubleArray end,
                                                                   jbooleanArray hitsOut, jdoubleArray hitPosOut) {
    Java_dev_babbaj_pathfinder_NetherPathfinder_raytrace0(env, cls, ctx, fakeChunkMode, inputs, start, end, hitsOut,
                                                          hitPosOut);
}

JNIEXPORT jint JNICALL
Java_baritone_process_elytra_pathfinder_NetherPathfinder_isVisibleMulti0(JNIEnv* env, jclass cls, jlong ctx,
                                                                         jint fakeChunkMode, jint inputs,
                                                                         jdoubleArray start, jdoubleArray end,
                                                                         jboolean anyIfTrueElseAll) {
    return Java_dev_babbaj_pathfinder_NetherPathfinder_isVisibleMulti0(env, cls, ctx, fakeChunkMode, inputs, start, end,
                                                                       anyIfTrueElseAll);
}

JNIEXPORT jboolean JNICALL
Java_baritone_process_elytra_pathfinder_NetherPathfinder_isVisible(JNIEnv* env, jclass cls, jlong ctx, jint fakeChunkMode,
                                                                   jdouble x1, jdouble y1, jdouble z1, jdouble x2,
                                                                   jdouble y2, jdouble z2) {
    return Java_dev_babbaj_pathfinder_NetherPathfinder_isVisible(env, cls, ctx, fakeChunkMode, x1, y1, z1, x2, y2, z2);
}

JNIEXPORT jboolean JNICALL
Java_baritone_process_elytra_pathfinder_NetherPathfinder_cancel(JNIEnv* env, jclass cls, jlong ctx) {
    return Java_dev_babbaj_pathfinder_NetherPathfinder_cancel(env, cls, ctx);
}

JNIEXPORT jlong JNICALL
Java_baritone_process_elytra_pathfinder_NetherPathfinder_getX2Index(JNIEnv* env, jclass cls) {
    return Java_dev_babbaj_pathfinder_NetherPathfinder_getX2Index(env, cls);
}
}
