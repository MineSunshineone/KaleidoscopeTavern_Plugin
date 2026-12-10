package ict.minesunshineone.tavern.effect;

import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.BiFunction;

/** Defined in the server loader; 0 active entities short-circuits on a single volatile boolean. */
public final class WaterWalkingBridge {
    public static final ConcurrentMap<UUID, BiFunction<Object, Object, Object>> handlers = new ConcurrentHashMap<>();
    public static final AtomicBoolean installed = new AtomicBoolean();
    public static volatile boolean active;

    private WaterWalkingBridge() { }

    public static Object adjust(UUID id, Object actor, Object movement) {
        if (!active || id == null) {
            return movement;
        }
        var callback = handlers.get(id);
        return callback == null ? movement : callback.apply(actor, movement);
    }
}
