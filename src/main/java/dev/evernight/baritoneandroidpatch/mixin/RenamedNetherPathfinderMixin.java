package dev.evernight.baritoneandroidpatch.mixin;

import dev.evernight.baritoneandroidpatch.AndroidNativeSupport;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Current Baritone moved the nether pathfinder from
 * {@code dev.babbaj.pathfinder.NetherPathfinder} to
 * {@code baritone.process.elytra.pathfinder.NetherPathfinder}.
 *
 * <p>That rewrite is pure Java, so there is normally nothing to load.  The hook
 * only fires if a build keeps the name and still declares native methods; then
 * {@link AndroidNativeSupport} treats it exactly like the legacy class.  On a
 * pure-Java build the injection point does not exist and, thanks to
 * {@code require = 0} + {@code injectors.defaultRequire = 0}, nothing happens.</p>
 */
@Pseudo
@Mixin(targets = "baritone.process.elytra.pathfinder.NetherPathfinder", remap = false)
public class RenamedNetherPathfinderMixin {

    @Inject(method = "tryLoadLibrary", at = @At("HEAD"), cancellable = true, require = 0)
    private static void baritoneandroidpatch$installAndroidNative(CallbackInfo ci) {
        if (AndroidNativeSupport.tryInstall("baritone.process.elytra.pathfinder.NetherPathfinder")) {
            ci.cancel();
        }
    }
}
