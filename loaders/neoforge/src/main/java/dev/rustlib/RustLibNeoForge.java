package dev.rustlib;

import net.neoforged.fml.common.Mod;
import net.neoforged.fml.loading.FMLPaths;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.file.Path;

/**
 * NeoForge entrypoint. Loads the native engine when the game starts; if that fails, it leaves a clear warning
 * in the log and the game continues (dependent mods can query {@link RustLibAPI#isAvailable()}).
 */
@Mod("rustlib")
public class RustLibNeoForge {
    private static final Logger LOG = LoggerFactory.getLogger("RustLib");

    public RustLibNeoForge() {
        Path cache = FMLPaths.GAMEDIR.get().resolve(".rustlib");
        NativeBridge.State state = NativeBridge.load(cache);
        if (state == NativeBridge.State.LOADED) {
            LOG.info("RustLib ready: {}", NativeBridge.statusMessage());
        } else {
            LOG.warn("RustLib running in degraded mode ({}): {}", state, NativeBridge.statusMessage());
        }
    }
}
