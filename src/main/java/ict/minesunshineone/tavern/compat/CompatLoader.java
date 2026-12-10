package ict.minesunshineone.tavern.compat;

import java.lang.reflect.Constructor;

/**
 * Instantiates isolated src/compat/java adapters from main classes without compile-time NMS coupling.
 */
public final class CompatLoader {
    private CompatLoader() { }

    public static <T> T create(String className, Class<T> iface) {
        try {
            Class<?> impl = Class.forName(className, true, iface.getClassLoader());
            Constructor<?> ctor = impl.getDeclaredConstructor();
            ctor.setAccessible(true);
            return iface.cast(ctor.newInstance());
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException("Cannot instantiate compat adapter " + className, error);
        }
    }
}
