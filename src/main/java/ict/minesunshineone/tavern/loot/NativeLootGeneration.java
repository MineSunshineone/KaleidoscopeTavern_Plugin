package ict.minesunshineone.tavern.loot;

import net.momirealms.craftengine.libraries.bytebuddy.ByteBuddy;
import net.momirealms.craftengine.libraries.bytebuddy.agent.ByteBuddyAgent;
import net.momirealms.craftengine.libraries.bytebuddy.agent.builder.*;
import net.momirealms.craftengine.libraries.bytebuddy.asm.Advice;
import net.momirealms.craftengine.libraries.bytebuddy.description.type.TypeDescription;
import net.momirealms.craftengine.libraries.bytebuddy.dynamic.*;
import net.momirealms.craftengine.libraries.bytebuddy.dynamic.loading.ClassLoadingStrategy;
import net.momirealms.craftengine.libraries.bytebuddy.pool.TypePool;
import net.momirealms.craftengine.libraries.bytebuddy.utility.JavaModule;
import java.lang.instrument.Instrumentation;
import java.lang.reflect.Field;
import java.util.concurrent.atomic.*;
import java.util.function.*;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import static net.momirealms.craftengine.libraries.bytebuddy.matcher.ElementMatchers.*;

public final class NativeLootGeneration implements AutoCloseable {
    static final String TARGET="net.minecraft.world.level.storage.loot.LootTable";
    static final String CE_TARGET="net.momirealms.craftengine.core.loot.LootTable";
    private static final String BRIDGE="ict.minesunshineone.tavern.loot.LootGenerationBridge";
    private final Field callback;
    private final Instrumentation instrumentation;
    private final ResettableClassFileTransformer transformer;
    public NativeLootGeneration(ClassLoader pluginLoader,BiFunction<String,Object[],Object> handler) {
        try {
            Class<?> table=Class.forName(TARGET), context=Class.forName("net.minecraft.world.level.storage.loot.LootContext");
            table.getMethod("getRandomItemsRaw",context,Consumer.class);
            Class<?> bridge=inject(pluginLoader,table.getClassLoader()); callback=bridge.getField("handler");
            Class<?> ce=Class.forName(CE_TARGET);
            ce.getMethod("getRandomItems",Class.forName("net.momirealms.craftengine.core.loot.LootContext"),Consumer.class);
            if(Class.forName(BRIDGE,false,ce.getClassLoader())!=bridge) throw new IllegalStateException("Native and CE loot must share one server-loader bridge");
            if (callback.get(null)!=null) throw new IllegalStateException("A Tavern loot callback is already installed");
        } catch(ReflectiveOperationException error) { throw new IllegalStateException("Cannot bind the native loot bridge",error); }
        Instrumentation agent; try { agent=ByteBuddyAgent.getInstrumentation(); } catch(IllegalStateException missing) { agent=ByteBuddyAgent.install(); }
        instrumentation=agent; AtomicReference<Throwable> failure=new AtomicReference<>(); Set<String> transformed=ConcurrentHashMap.newKeySet();
        transformer=new AgentBuilder.Default().disableClassFormatChanges().with(AgentBuilder.RedefinitionStrategy.RETRANSFORMATION)
                .with(new AgentBuilder.Listener.Adapter() {
                    @Override public void onError(String name,ClassLoader loader,JavaModule module,boolean loaded,Throwable error) { failure.compareAndSet(null,error); }
                    @Override public void onTransformation(TypeDescription type,ClassLoader loader,JavaModule module,boolean loaded,DynamicType dynamic) { transformed.add(type.getName()); }
                }).type(namedOneOf(TARGET,CE_TARGET)).transform((builder,type,loader,module,domain)->visitor(builder)).installOn(agent);
        if (failure.get()!=null || !transformed.containsAll(Set.of(TARGET,CE_TARGET))) {
            transformer.reset(instrumentation,AgentBuilder.RedefinitionStrategy.RETRANSFORMATION);
            throw new IllegalStateException("Native/CE loot hook incomplete: "+transformed,failure.get());
        }
        try { callback.set(null,handler); }
        catch(ReflectiveOperationException error) { transformer.reset(instrumentation,AgentBuilder.RedefinitionStrategy.RETRANSFORMATION); throw new IllegalStateException(error); }
    }
    static Class<?> inject(ClassLoader pluginLoader,ClassLoader serverLoader) throws ReflectiveOperationException {
        Class<?> bridge;
        try { bridge=Class.forName(BRIDGE,false,serverLoader); }
        catch(ClassNotFoundException absent) {
            var locator=ict.minesunshineone.kaleidoscope.util.BridgeBytecode.locator(pluginLoader);
            bridge=new ByteBuddy().redefine(TypePool.Default.of(locator).describe(BRIDGE).resolve(),locator).make()
                    .load(serverLoader,ClassLoadingStrategy.Default.INJECTION).getLoaded();
        }
        bridge.getMethod("begin",Object.class,Object.class,Consumer.class); bridge.getMethod("end",Object[].class,Throwable.class);
        return bridge;
    }
    static DynamicType.Builder<?> visitor(DynamicType.Builder<?> builder) {
        boolean ce=builder.toTypeDescription().getName().equals(CE_TARGET);
        return builder.visit(Advice.to(GenerationAdvice.class).on(named(ce?"getRandomItems":"getRandomItemsRaw")
                .and(takesArguments(2)).and(takesArgument(0,named(ce?"net.momirealms.craftengine.core.loot.LootContext":"net.minecraft.world.level.storage.loot.LootContext")))));
    }
    public static final class GenerationAdvice {
        @Advice.OnMethodEnter @SuppressWarnings("unchecked")
        public static Object[] begin(@Advice.This Object table,@Advice.Argument(0) Object context,@Advice.Argument(value=1,readOnly=false) Consumer<Object> output) {
            Object[] token=LootGenerationBridge.begin(table,context,output);
            if (token!=null) output=(Consumer<Object>)token[2];
            return token;
        }
        @Advice.OnMethodExit(onThrowable=Throwable.class)
        public static void end(@Advice.Enter Object[] token,@Advice.Thrown Throwable failure) { LootGenerationBridge.end(token,failure); }
    }
    @Override public void close() {
        try { callback.set(null,null); } catch(ReflectiveOperationException error) { throw new IllegalStateException(error); }
        if (!transformer.reset(instrumentation,AgentBuilder.RedefinitionStrategy.RETRANSFORMATION)) throw new IllegalStateException("Could not restore LootTable");
    }
}
