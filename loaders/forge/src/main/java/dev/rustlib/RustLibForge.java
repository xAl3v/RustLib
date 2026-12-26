package dev.rustlib;

import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.fml.loading.FMLPaths;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.file.Path;

/**
 * Forge entrypoint. Loads the native engine when the game starts; if that fails, it leaves a clear warning
 * in the log and the game continues (dependent mods can query {@link RustLibAPI#isAvailable()}).
 */
@Mod("rustlib")
public final class RustLibForge {
    private static final Logger LOG = LoggerFactory.getLogger("RustLib");

    public RustLibForge(FMLJavaModLoadingContext context) {
        Path cache = FMLPaths.GAMEDIR.get().resolve(".rustlib");
        NativeBridge.State state = NativeBridge.load(cache);
        if (state == NativeBridge.State.LOADED) {
            LOG.info("RustLib ready: {}", NativeBridge.statusMessage());
        } else {
            LOG.warn("RustLib running in degraded mode ({}): {}", state, NativeBridge.statusMessage());
        }
    }
}
