package ict.minesunshineone.tavern.worldgen;

import java.util.function.BiFunction;

/** Adds a decoration call inside TreeFeature's existing context/bounds lifecycle. */
public final class NativeTreeGeneration implements AutoCloseable {
    private final AutoCloseable handle;

    public NativeTreeGeneration(ClassLoader pluginLoader, BiFunction<String, Object[], Object> handler) {
        this.handle = WorldgenCompatBridge.INSTANCE.installTreeGeneration(pluginLoader, handler);
    }

    @Override
    public void close() {
        try {
            this.handle.close();
        } catch (RuntimeException error) {
            throw error;
        } catch (Exception error) {
            throw new IllegalStateException("Could not restore TreeFeature", error);
        }
    }
}
