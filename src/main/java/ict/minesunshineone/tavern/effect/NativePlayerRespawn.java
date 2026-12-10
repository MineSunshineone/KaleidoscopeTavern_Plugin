package ict.minesunshineone.tavern.effect;

import java.util.function.Consumer;

/** Folia's async completion and the legacy player-clone path have different native entry points. */
final class NativePlayerRespawn implements AutoCloseable {
    private final AutoCloseable handle;

    NativePlayerRespawn(ClassLoader pluginLoader, Consumer<Object> handler) {
        this.handle = EffectCompatBridge.INSTANCE.installPlayerRespawn(pluginLoader, handler);
    }

    @Override
    public void close() {
        try {
            this.handle.close();
        } catch (RuntimeException error) {
            throw error;
        } catch (Exception error) {
            throw new IllegalStateException("Could not restore player respawn methods", error);
        }
    }
}
