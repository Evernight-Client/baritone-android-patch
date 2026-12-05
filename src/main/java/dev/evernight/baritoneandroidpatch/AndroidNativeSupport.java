package dev.evernight.baritoneandroidpatch;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.PrintStream;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Locale;

/**
 * Runtime glue between Baritone's bundled nether-pathfinder and the Android JNI
 * libraries shipped inside this mod.
 *
 * <p>The upstream nether-pathfinder jar contains a {@code natives.zip.xz} with
 * glibc/macOS/Windows binaries only.  On Android (FCL, PojavLauncher, ...) the
 * JVM is a normal OpenJDK but the libc is Bionic, so the bundled Linux/arm64
 * binary cannot be loaded and Baritone silently disables elytra pathfinding.
 * This class loads a Bionic-compatible build that matches the nether-pathfinder
 * API version used by the installed Baritone.</p>
 *
 * <p>It is intentionally written against Java 8 + the JDK only: no Fabric or
 * Minecraft classes are referenced, so the same bytecode runs on every
 * supported Minecraft version and on every Fabric loader version.</p>
 */
public final class AndroidNativeSupport {

    public static final String MOD_ID = "baritone_android_patch";

    private static final String TAG = "[baritone-android-patch]";
    private static final String NPF_CLASS = "dev.babbaj.pathfinder.NetherPathfinder";
    private static final String RES_ROOT = "assets/baritone_android_patch/natives/";
    private static final String SO_NAME = "libnether_pathfinder.so";

    /** Magic value returned by the bundled native probe; see native/probe/bap_probe.cpp. */
    static final int PROBE_MAGIC = 0x42415031; // "BAP1"

    private static final Object LOCK = new Object();
    private static boolean attempted;
    private static boolean success;
    private static String status = "not attempted";
    private static String detection = "unknown";

    private AndroidNativeSupport() {
    }

    /**
     * Called from the mixin at the head of
     * {@code dev.babbaj.pathfinder.NetherPathfinder.tryLoadLibrary()}.
     *
     * @return {@code true} when a working Android native library was loaded, in
     *         which case the original loader (and its xz decompression) must be
     *         skipped.  {@code false} means "behave exactly like upstream".
     */
    public static boolean tryInstall() {
        synchronized (LOCK) {
            if (attempted) {
                return success;
            }
            attempted = true;
            try {
                success = install();
                status = success ? "loaded" : status;
            } catch (Throwable t) {
                status = "failed: " + t;
                success = false;
                log("Android native install failed: " + t);
                t.printStackTrace(System.out);
            }
            if (success) {
                log("nether-pathfinder is now running on the bundled Android native library");
            } else {
                log("falling back to Baritone's own loader (" + status + ")");
            }
            writeLogFile();
            return success;
        }
    }

    public static String status() {
        synchronized (LOCK) {
            return status;
        }
    }

    private static boolean install() throws Exception {
        final String android = detectAndroid();
        detection = android == null ? "none" : android;
        if (android == null) {
            // Deliberately a no-op: keep Baritone's stock loader, which picks the
            // glibc / macOS / Windows binary for this machine.
            status = "not Android";
            return false;
        }
        log("Android environment detected via " + android);

        final String arch = System.getProperty("os.arch", "").toLowerCase(Locale.ROOT);
        final String abi = androidAbi(arch);
        if (abi == null) {
            status = "unsupported Android ABI: " + arch + " (nether-pathfinder needs 64-bit)";
            return false;
        }

        final Class<?> npf = loadNpfClass();
        if (npf == null) {
            status = "Baritone / nether-pathfinder not installed";
            return false;
        }

        final String api = detectApiVersion(npf);
        if (api == null) {
            status = "unrecognised nether-pathfinder API (class " + NPF_CLASS + " found, no known fingerprint)";
            return false;
        }

        final String resource = RES_ROOT + "npf-" + api + "/" + abi + "/" + SO_NAME;
        final byte[] bytes = readResource(resource);
        if (bytes == null) {
            status = "no bundled native for nether-pathfinder " + api + " / " + abi;
            return false;
        }

        final File so = extract(resource, bytes, api, abi);
        log("loading " + so.getAbsolutePath() + " (nether-pathfinder " + api + ", " + abi + ", "
                + bytes.length + " bytes)");
        System.load(so.getAbsolutePath());

        // Verify that the library really is alive and its JNI entry points bind.
        final int probe = NativeProbe.probe();
        if (probe != PROBE_MAGIC) {
            status = "native probe returned 0x" + Integer.toHexString(probe) + " (expected 0x"
                    + Integer.toHexString(PROBE_MAGIC) + ")";
            return false;
        }
        status = "loaded nether-pathfinder " + api + " for " + abi;
        return true;
    }

    private static Class<?> loadNpfClass() {
        try {
            return Class.forName(NPF_CLASS, false, AndroidNativeSupport.class.getClassLoader());
        } catch (ClassNotFoundException e) {
            return null;
        }
    }

    /**
     * Identifies which nether-pathfinder ABI the installed Baritone expects by
     * looking at the native method signatures.  The JNI symbols have the same
     * names in every release but their parameters changed over time, so using
     * the wrong build would corrupt the stack.
     *
     * @return a directory suffix such as {@code 1.6}, or {@code null} if unknown
     */
    static String detectApiVersion(Class<?> npf) {
        final Method newContext = findMethod(npf, "newContext");
        if (newContext == null) {
            return null;
        }
        final int newContextArgs = newContext.getParameterTypes().length;
        if (newContextArgs == 5) {
            return "1.6";
        }
        if (newContextArgs == 4) {
            // 0.x line: newContext(long, String, int, int)
            return "0.42";
        }
        if (newContextArgs == 2) {
            return "1.5";
        }

        final Method pathFind = findMethod(npf, "pathFind");
        final int pathFindArgs = pathFind == null ? -1 : pathFind.getParameterTypes().length;
        if (findMethod(npf, "hasChunkFromJava") != null) {
            return "1.4.1";
        }
        final Method raytrace0 = findMethod(npf, "raytrace0");
        final boolean intCacheMiss = raytrace0 != null
                && raytrace0.getParameterTypes().length > 1
                && raytrace0.getParameterTypes()[1] == int.class;
        if (intCacheMiss) {
            return "1.3.0";
        }
        if (pathFindArgs == 11) {
            return "1.2";
        }
        if (pathFindArgs == 10) {
            return "1.1";
        }
        if (pathFindArgs == 9) {
            return "1.0";
        }
        return null;
    }

    private static Method findMethod(Class<?> type, String name) {
        final Method[] methods = type.getDeclaredMethods();
        Method fallback = null;
        for (Method method : methods) {
            if (method.getName().equals(name)) {
                // Prefer the overload with the most parameters: all versions only
                // add trailing arguments, never remove them.
                if (fallback == null
                        || method.getParameterTypes().length > fallback.getParameterTypes().length) {
                    fallback = method;
                }
            }
        }
        return fallback;
    }

    /**
     * @return why this looks like Android, or {@code null} when it does not.
     *         The reason is logged so a device report immediately shows which
     *         signal matched.
     */
    private static String detectAndroid() {
        final String forced = System.getProperty("baritoneandroidpatch.android");
        if (forced != null && !forced.isEmpty()) {
            return Boolean.parseBoolean(forced) ? "system property override" : null;
        }
        // Android always exports these to app processes; desktop Linux does not.
        if (System.getenv("ANDROID_ROOT") != null && System.getenv("ANDROID_DATA") != null) {
            return "ANDROID_ROOT/ANDROID_DATA environment";
        }
        if (new File("/system/build.prop").exists()) {
            return "/system/build.prop";
        }
        final String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
        if (!os.contains("linux")) {
            return null;
        }
        final String home = System.getProperty("java.home", "");
        if (home.startsWith("/data/")
                || home.contains("/data/user/")
                || home.contains("/data/data/")
                || home.contains("/storage/emulated/")) {
            return "java.home=" + home;
        }
        return null;
    }

    private static String androidAbi(String arch) {
        if (arch.contains("aarch64") || arch.contains("arm64")) {
            return "arm64-v8a";
        }
        if (arch.equals("x86_64") || arch.equals("amd64")) {
            return "x86_64";
        }
        return null;
    }

    private static byte[] readResource(String path) throws IOException {
        final ClassLoader loader = AndroidNativeSupport.class.getClassLoader();
        try (InputStream in = loader.getResourceAsStream(path)) {
            if (in == null) {
                return null;
            }
            final ByteArrayOutputStream out = new ByteArrayOutputStream(1 << 20);
            final byte[] buffer = new byte[1 << 16];
            int read;
            while ((read = in.read(buffer)) != -1) {
                out.write(buffer, 0, read);
            }
            return out.toByteArray();
        }
    }

    private static File extract(String resource, byte[] bytes, String api, String abi) throws IOException {
        final String hash = sha256(bytes, 12);
        final String dirName = "npf-" + api + "-" + abi + "-" + hash;
        final File base = pickWritableBase();
        final File dir = new File(base, dirName);
        final File target = new File(dir, SO_NAME);
        if (target.isFile() && target.length() == bytes.length) {
            return target;
        }
        if (!dir.isDirectory() && !dir.mkdirs() && !dir.isDirectory()) {
            throw new IOException("cannot create " + dir);
        }
        final File tmp = new File(dir, SO_NAME + ".tmp");
        try (OutputStream out = new FileOutputStream(tmp)) {
            out.write(bytes);
        }
        if (!tmp.renameTo(target)) {
            // Some Android file systems refuse rename over an existing file.
            if (target.exists() && !target.delete()) {
                throw new IOException("cannot replace " + target);
            }
            if (!tmp.renameTo(target)) {
                throw new IOException("cannot move " + tmp + " to " + target);
            }
        }
        // dlopen() only needs read access, but some launchers are happier with +x.
        //noinspection ResultOfMethodCallIgnored
        target.setReadable(true, false);
        //noinspection ResultOfMethodCallIgnored
        target.setExecutable(true, false);
        return target;
    }

    private static File pickWritableBase() {
        final String[] candidates = {
                System.getProperty("java.io.tmpdir"),
                new File(System.getProperty("user.dir", "."), ".baritone-android-patch").getAbsolutePath(),
                "/data/local/tmp",
        };
        for (String candidate : candidates) {
            if (candidate == null || candidate.isEmpty()) {
                continue;
            }
            final File dir = new File(candidate, "baritone-android-patch");
            if (dir.isDirectory() || dir.mkdirs()) {
                return dir;
            }
        }
        return new File(System.getProperty("java.io.tmpdir", "."), "baritone-android-patch");
    }

    private static String sha256(byte[] data, int hexChars) {
        try {
            final MessageDigest digest = MessageDigest.getInstance("SHA-256");
            final byte[] hash = digest.digest(data);
            final StringBuilder sb = new StringBuilder(hash.length * 2);
            for (byte b : hash) {
                sb.append(Character.forDigit((b >> 4) & 0xF, 16));
                sb.append(Character.forDigit(b & 0xF, 16));
            }
            return sb.substring(0, hexChars);
        } catch (NoSuchAlgorithmException e) {
            // SHA-256 is mandatory on every Java platform.
            throw new IllegalStateException(e);
        }
    }

    private static void log(String message) {
        System.out.println(TAG + " " + message);
    }

    private static void writeLogFile() {
        try {
            final File dir = new File(System.getProperty("user.dir", "."), "logs");
            if (!dir.isDirectory() && !dir.mkdirs()) {
                return;
            }
            final File file = new File(dir, "baritone-android-patch.log");
            final String line = "[" + new java.util.Date() + "] detection=" + detection
                    + " os=" + System.getProperty("os.name") + " arch=" + System.getProperty("os.arch")
                    + " java=" + System.getProperty("java.version")
                    + " -> " + status + System.lineSeparator();
            try (OutputStream out = new FileOutputStream(file, true)) {
                out.write(line.getBytes(StandardCharsets.UTF_8));
            }
        } catch (Throwable ignored) {
            // Diagnostics must never break the game.
        }
    }
}
