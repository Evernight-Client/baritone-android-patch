package dev.evernight.baritoneandroidpatch;

/**
 * Tiny JNI probe compiled into every bundled nether-pathfinder build.
 *
 * <p>Loading a shared object can succeed while its JNI entry points are broken
 * (wrong ABI, missing libc++ symbols, ...).  Calling this method before handing
 * control back to Baritone turns that silent failure into a clear log line.</p>
 */
final class NativeProbe {

    private NativeProbe() {
    }

    static native int probe();
}
