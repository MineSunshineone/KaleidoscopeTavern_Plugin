package ict.minesunshineone.tavern.loot.compat;

import ict.minesunshineone.tavern.loot.LootCompatBridge;
import ict.minesunshineone.tavern.loot.LootGenerationBridge;
import java.lang.instrument.Instrumentation;
import java.lang.reflect.Field;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BiFunction;
import java.util.function.Consumer;
import net.kaleidoscope.lib.compat.NativeHookInstaller;
import net.momirealms.craftengine.libraries.bytebuddy.agent.builder.AgentBuilder;
import net.momirealms.craftengine.libraries.bytebuddy.agent.builder.ResettableClassFileTransformer;
import net.momirealms.craftengine.libraries.bytebuddy.asm.Advice;
import net.momirealms.craftengine.libraries.bytebuddy.description.type.TypeDescription;
import net.momirealms.craftengine.libraries.bytebuddy.dynamic.DynamicType;
import net.momirealms.craftengine.libraries.bytebuddy.utility.JavaModule;

import static net.momirealms.craftengine.libraries.bytebuddy.matcher.ElementMatchers.named;
import static net.momirealms.craftengine.libraries.bytebuddy.matcher.ElementMatchers.namedOneOf;
import static net.momirealms.craftengine.libraries.bytebuddy.matcher.ElementMatchers.takesArgument;
import static net.momirealms.craftengine.libraries.bytebuddy.matcher.ElementMatchers.takesArguments;

/**
 * Multi-version (1.21.1-26.3) ByteBuddy hook on vanilla and CraftEngine LootTable generation.
 */
public final class NativeLootGenerationCompat implements LootCompatBridge {
    private static final String TARGET = "net.minecraft.world.level.storage.loot.LootTable";
    private static final String CE_TARGET = "net.momirealms.craftengine.core.loot.LootTable";
    private static final String BRIDGE = "ict.minesunshineone.tavern.loot.LootGenerationBridge";

    public NativeLootGenerationCompat() { }

    @Override
    public AutoCloseable install(ClassLoader pluginLoader, BiFunction<String, Object[], Object> handler) {
        Field callback;
        try {
            Class<?> bridge = inject(net.minecraft.world.level.storage.loot.LootTable.class.getClassLoader());
            callback = bridge.getField("handler");
            if (Class.forName(BRIDGE, false, net.momirealms.craftengine.core.loot.LootTable.class.getClassLoader()) != bridge) {
                throw new IllegalStateException("Native and CE loot must share one server-loader bridge");
            }
            if (callback.get(null) != null) {
                throw new IllegalStateException("A Tavern loot callback is already installed");
            }
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException("Cannot bind the native loot bridge", error);
        }
        NativeHookInstaller.InstalledHook hook = NativeHookInstaller.retransform(
                "Tavern native/CE loot",
                namedOneOf(TARGET, CE_TARGET),
                2,
                (builder, type, loader, module, domain) -> visitor(builder));
        try {
            callback.set(null, handler);
        } catch (ReflectiveOperationException error) {
            hook.close();
            throw new IllegalStateException(error);
        }
        return () -> {
            try {
                callback.set(null, null);
            } catch (ReflectiveOperationException error) {
                throw new IllegalStateException(error);
            } finally {
                hook.close();
            }
        };
    }

    private static Class<?> inject(ClassLoader serverLoader) throws ReflectiveOperationException {
        Class<?> bridge = NativeHookInstaller.injectClass(serverLoader, LootGenerationBridge.class);
        bridge.getMethod("begin", Object.class, Object.class, Consumer.class);
        bridge.getMethod("end", Object[].class, Throwable.class);
        return bridge;
    }

    private static DynamicType.Builder<?> visitor(DynamicType.Builder<?> builder) {
        boolean ce = builder.toTypeDescription().getName().equals(CE_TARGET);
        return builder.visit(Advice.to(GenerationAdvice.class).on(
                named(ce ? "getRandomItems" : "getRandomItemsRaw")
                        .and(takesArguments(2))
                        .and(takesArgument(0, named(ce
                                ? "net.momirealms.craftengine.core.loot.LootContext"
                                : "net.minecraft.world.level.storage.loot.LootContext")))));
    }

    public static final class GenerationAdvice {
        @Advice.OnMethodEnter
        @SuppressWarnings("unchecked")
        public static Object[] begin(@Advice.This Object table,
                                     @Advice.Argument(0) Object context,
                                     @Advice.Argument(value = 1, readOnly = false) Consumer<Object> output) {
            Object[] token = LootGenerationBridge.begin(table, context, output);
            if (token != null) {
                output = (Consumer<Object>) token[2];
            }
            return token;
        }

        @Advice.OnMethodExit(onThrowable = Throwable.class)
        public static void end(@Advice.Enter Object[] token, @Advice.Thrown Throwable failure) {
            LootGenerationBridge.end(token, failure);
        }
    }
}
