package ict.minesunshineone.tavern.worldgen;

import ict.minesunshineone.tavern.compat.CompatLoader;
import java.util.List;
import java.util.function.BiFunction;
import java.util.function.BooleanSupplier;

/**
 * Isolated ByteBuddy/NMS worldgen operations for wild grapevines across 1.21.1-26.3,
 * implemented in src/compat/java.
 */
public interface WorldgenCompatBridge {
    WorldgenCompatBridge INSTANCE = CompatLoader.create(
            "ict.minesunshineone.tavern.worldgen.compat.WorldgenCompat", WorldgenCompatBridge.class);

    AutoCloseable installTreeGeneration(ClassLoader pluginLoader, BiFunction<String, Object[], Object> handler);

    Object resolveTreeBindingKey(Object registryValue);

    Object resolveTreeRuntimeKey(Object beginArg);

    void decorateTree(Object treeContext, List<ResolvedVine> decorators, BooleanSupplier stillValid);
}
