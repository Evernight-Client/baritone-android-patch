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
    private static final String RES_ROOT = "assets/baritone_android_patch/natives/";
    private static final String SO_NAME = "libnether_pathfinder.so";

    /** Magic value returned by the bundled native probe; see native/probe/bap_probe.cpp. */
    static final int PROBE_MAGIC = 0x42415031; // "BAP1"

    private static final Object LOCK = new Object();
    private static boolean attempted;
    private static boolean success;
    private static String status = "not attempted";

    private AndroidNativeSupport() {
    }

    /**
     * Called from the mixin at the head of
     * {@code <nether pathfinder class>.tryLoadLibrary()}.
     *
     * @param npfClassName the class the mixin was applied to.  Baritone used
     *                     {@code dev.babbaj.pathfinder.NetherPathfinder} for
     *                     years and later moved the pathfinder to
     *                     {@code baritone.process.elytra.pathfinder.NetherPathfinder};
     *                     both are supported.
     * @return {@code true} when a working Android native library was loaded, in
     *         which case the original loader (and its xz decompression) must be
     *         skipped.  {@code false} means "behave exactly like upstream".
     */
    public static boolean tryInstall(String npfClassName) {
        synchronized (LOCK) {
            if (attempted) {
                return success;
            }
            attempted = true;
            try {
                success = install(npfClassName);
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

    private static boolean install(String npfClassName) throws Exception {
        // Same platform switch nether-pathfinder itself uses: os.name + os.arch.
        // Android reports "Linux" + "aarch64", and Linux is the only OS whose
        // stock build (glibc) is incompatible with the phone's Bionic libc, so
        // Linux/64-bit is the only case we take over.  Everything else returns
        // false and keeps Baritone's own loader for that platform.
        final String abi = linuxAbi();
        if (abi == null) {
            status = "not Linux/64-bit, using Baritone's bundled " + System.getProperty("os.name");
            return false;
        }
        log("platform " + System.getProperty("os.name") + "/" + System.getProperty("os.arch")
                + " -> Android " + abi + " build");

        final Class<?> npf = loadNpfClass(npfClassName);
        if (npf == null) {
            status = "class " + npfClassName + " not found";
            return false;
        }

        if (!hasNativeMethods(npf)) {
            // Newer Baritone builds ship a pure-Java rewrite of nether-pathfinder
            // under baritone.process.elytra.pathfinder.  Nothing to load there.
            status = npfClassName + " is pure Java, nothing to do";
            return false;
        }

        final String api = detectApiVersion(npf);
        if (api == null) {
            status = "unrecognised nether-pathfinder API (" + npfClassName + ", no known fingerprint)";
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
        status = "loaded nether-pathfinder " + api + " for " + abi + " (" + npfClassName + ")";
        return true;
    }

    private static Class<?> loadNpfClass(String className) {
        try {
            return Class.forName(className, false, AndroidNativeSupport.class.getClassLoader());
        } catch (ClassNotFoundException e) {
            return null;
        }
    }

    private static boolean hasNativeMethods(Class<?> type) {
        for (Method method : type.getDeclaredMethods()) {
            if (java.lang.reflect.Modifier.isNative(method.getModifiers())) {
                return true;
            }
        }
        return false;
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
     * Mirrors nether-pathfinder's own platform switch ({@code os.name} +
     * {@code os.arch}): Android reports "Linux", so Linux is the platform whose
     * stock (glibc) build cannot work and the only one we take over.
     *
     * @return {@code arm64-v8a} or {@code x86_64}, or {@code null} for every
     *         other platform (Windows / macOS / 32-bit)
     */
    private static String linuxAbi() {
        final String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
        if (!os.contains("linux")) {
            return null;
        }
        final String arch = System.getProperty("os.arch", "").toLowerCase(Locale.ROOT);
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
            final String line = "[" + new java.util.Date() + "] platform=" + System.getProperty("os.name")
                    + "/" + System.getProperty("os.arch") + " java=" + System.getProperty("java.version")
                    + " -> " + status + System.lineSeparator();
            try (OutputStream out = new FileOutputStream(file, true)) {
                out.write(line.getBytes(StandardCharsets.UTF_8));
            }
        } catch (Throwable ignored) {
            // Diagnostics must never break the game.
        }
    }
}
