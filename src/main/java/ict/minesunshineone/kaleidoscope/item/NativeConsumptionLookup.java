package ict.minesunshineone.kaleidoscope.item;

import java.lang.reflect.Method;

/** Server-loader boundary: only JDK types. Caches zero-arg plugin hook methods per plugin class. */
public final class NativeConsumptionLookup extends ClassValue<Method[]> {
    public static final int GATE = 0;
    public static final int LUNCH_BAG = 1;
    public static final int BEFORE = 2;
    public static final int DISPATCHER = 3;
    private static final String[] NAMES = {
            "ictNativeConsumptionGate",
            "ictLunchBagHandler",
            "ictNativeConsumptionBefore",
            "ictNativeConsumptionDispatcher"
    };
    private static final NativeConsumptionLookup CACHE = new NativeConsumptionLookup();

    private NativeConsumptionLookup() {
    }

    @Override
    protected Method[] computeValue(Class<?> type) {
        Method[] methods = new Method[NAMES.length];
        for (int i = 0; i < NAMES.length; i++) {
            try {
                methods[i] = type.getMethod(NAMES[i]);
            } catch (NoSuchMethodException ignored) {
                methods[i] = null;
            }
        }
        return methods;
    }

    public static Object invoke(Object plugin, int slot) throws ReflectiveOperationException {
        Method method = CACHE.get(plugin.getClass())[slot];
        return method == null ? null : method.invoke(plugin);
    }
}
