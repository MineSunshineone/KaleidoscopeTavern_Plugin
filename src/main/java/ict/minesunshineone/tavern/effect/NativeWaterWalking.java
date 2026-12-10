package ict.minesunshineone.tavern.effect;

import java.util.UUID;
import java.util.function.BiFunction;

public final class NativeWaterWalking implements AutoCloseable {
    private final WaterWalkingHandle handle;

    public NativeWaterWalking(ClassLoader pluginLoader, BiFunction<Object, Object, Object> handler) {
        this.handle = EffectCompatBridge.INSTANCE.installWaterWalking(pluginLoader, handler);
    }

    public void active(UUID id, boolean value) {
        this.handle.active(id, value);
    }

    public void disableAll() {
        this.handle.disableAll();
    }

    public boolean ready() {
        return this.handle.ready();
    }

    @Override
    public void close() {
        this.handle.close();
    }
}
