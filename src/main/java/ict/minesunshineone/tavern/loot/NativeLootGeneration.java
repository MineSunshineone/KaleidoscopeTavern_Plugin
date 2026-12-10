package ict.minesunshineone.tavern.loot;

import java.util.function.BiFunction;

public final class NativeLootGeneration implements AutoCloseable {
    private final AutoCloseable handle;

    public NativeLootGeneration(ClassLoader pluginLoader, BiFunction<String, Object[], Object> handler) {
        this.handle = LootCompatBridge.INSTANCE.install(pluginLoader, handler);
    }

    @Override
    public void close() {
        try {
            this.handle.close();
        } catch (RuntimeException error) {
            throw error;
        } catch (Exception error) {
            throw new IllegalStateException("Could not restore LootTable", error);
        }
    }
}
