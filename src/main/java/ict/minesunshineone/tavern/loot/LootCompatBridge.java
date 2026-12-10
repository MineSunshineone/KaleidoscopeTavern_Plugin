package ict.minesunshineone.tavern.loot;

import ict.minesunshineone.tavern.compat.CompatLoader;
import java.util.function.BiFunction;

/**
 * Isolated ByteBuddy/NMS loot hook bridge, implemented in src/compat/java.
 */
public interface LootCompatBridge {
    LootCompatBridge INSTANCE = CompatLoader.create(
            "ict.minesunshineone.tavern.loot.compat.NativeLootGenerationCompat", LootCompatBridge.class);

    AutoCloseable install(ClassLoader pluginLoader, BiFunction<String, Object[], Object> handler);
}
