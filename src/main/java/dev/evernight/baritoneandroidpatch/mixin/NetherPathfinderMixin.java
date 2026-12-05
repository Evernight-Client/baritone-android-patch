package dev.evernight.baritoneandroidpatch.mixin;

import dev.evernight.baritoneandroidpatch.AndroidNativeSupport;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Hooks the upstream nether-pathfinder loader.
 *
 * <p>Every nether-pathfinder release from 1.0 to 1.6 loads its native library
 * inside {@code tryLoadLibrary()}.  Injecting at the head lets us skip the
 * (pointless, 4 MiB xz) glibc extraction on Android and load our Bionic build
 * instead.  On desktop the hook returns {@code false} and upstream behaviour is
 * preserved bit for bit.</p>
 *
 * <p>{@code @Pseudo} keeps the mod loadable when Baritone is not installed, and
 * {@code require = 0} (plus {@code injectors.defaultRequire = 0} in the config)
 * keeps it loadable if a future release renames the method.</p>
 */
@Pseudo
@Mixin(targets = "dev.babbaj.pathfinder.NetherPathfinder", remap = false)
public class NetherPathfinderMixin {

    @Inject(method = "tryLoadLibrary", at = @At("HEAD"), cancellable = true, require = 0)
    private static void baritoneandroidpatch$installAndroidNative(CallbackInfo ci) {
        if (AndroidNativeSupport.tryInstall("dev.babbaj.pathfinder.NetherPathfinder")) {
            // The native library is loaded and verified; skip the upstream
            // extraction of the incompatible glibc/macOS/Windows binaries.
            ci.cancel();
        }
    }
}
