package ict.minesunshineone.tavern.worldgen;

import net.momirealms.craftengine.libraries.bytebuddy.ByteBuddy;
import net.momirealms.craftengine.libraries.bytebuddy.agent.ByteBuddyAgent;
import net.momirealms.craftengine.libraries.bytebuddy.agent.builder.*;
import net.momirealms.craftengine.libraries.bytebuddy.asm.*;
import net.momirealms.craftengine.libraries.bytebuddy.description.method.*;
import net.momirealms.craftengine.libraries.bytebuddy.description.type.TypeDescription;
import net.momirealms.craftengine.libraries.bytebuddy.dynamic.*;
import net.momirealms.craftengine.libraries.bytebuddy.dynamic.loading.ClassLoadingStrategy;
import net.momirealms.craftengine.libraries.bytebuddy.implementation.Implementation;
import net.momirealms.craftengine.libraries.bytebuddy.jar.asm.*;
import net.momirealms.craftengine.libraries.bytebuddy.pool.TypePool;
import net.momirealms.craftengine.libraries.bytebuddy.utility.JavaModule;
import java.lang.instrument.Instrumentation;
import java.lang.reflect.Field;
import java.util.concurrent.atomic.*;
import java.util.function.BiFunction;
import static net.momirealms.craftengine.libraries.bytebuddy.matcher.ElementMatchers.*;

/** Adds a decoration call inside TreeFeature's existing context/bounds lifecycle. */
public final class NativeTreeGeneration implements AutoCloseable {
    static final String TARGET = "net.minecraft.world.level.levelgen.feature.TreeFeature";
    static final String CONTEXT = "net/minecraft/world/level/levelgen/feature/treedecorators/TreeDecorator$Context";
    private static final String BRIDGE = "ict.minesunshineone.tavern.worldgen.TreeGenerationBridge";
    private final Field callback;
    private final Instrumentation instrumentation;
    private final ResettableClassFileTransformer transformer;
    public NativeTreeGeneration(ClassLoader pluginLoader, BiFunction<String, Object[], Object> handler) {
        try {
            ClassLoader serverLoader = Class.forName(TARGET).getClassLoader();
            Class<?> bridge;
            try { bridge = Class.forName(BRIDGE, false, serverLoader); }
            catch (ClassNotFoundException absent) {
                var locator = ict.minesunshineone.kaleidoscope.util.BridgeBytecode.locator(pluginLoader);
                bridge = new ByteBuddy().redefine(TypePool.Default.of(locator).describe(BRIDGE).resolve(), locator)
                        .make().load(serverLoader, ClassLoadingStrategy.Default.INJECTION).getLoaded();
            }
            for (String name : new String[]{"begin", "context"}) bridge.getMethod(name, Object.class);
            bridge.getMethod("empty", boolean.class); bridge.getMethod("decorate"); bridge.getMethod("end");
            callback = bridge.getField("handler");
            if (callback.get(null) != null) throw new IllegalStateException("A Tavern tree generation callback is already installed");
        } catch (ReflectiveOperationException error) { throw new IllegalStateException("Cannot inject server-loader tree bridge", error); }
        Instrumentation agent;
        try { agent = ByteBuddyAgent.getInstrumentation(); }
        catch (IllegalStateException unavailable) { agent = ByteBuddyAgent.install(); }
        instrumentation = agent;
        AtomicReference<Throwable> failure = new AtomicReference<>(); AtomicBoolean transformed = new AtomicBoolean();
        transformer = new AgentBuilder.Default().disableClassFormatChanges().with(AgentBuilder.RedefinitionStrategy.RETRANSFORMATION)
                .with(new AgentBuilder.Listener.Adapter() {
                    @Override public void onError(String name, ClassLoader loader, JavaModule module, boolean loaded, Throwable error) { failure.compareAndSet(null, error); }
                    @Override public void onTransformation(TypeDescription type, ClassLoader loader, JavaModule module, boolean loaded, DynamicType dynamic) { transformed.set(true); }
                }).type(named(TARGET)).transform((builder, type, loader, module, domain) -> visitor(builder, CONTEXT)).installOn(agent);
        if (failure.get() != null || !transformed.get()) {
            transformer.reset(instrumentation, AgentBuilder.RedefinitionStrategy.RETRANSFORMATION);
            throw new IllegalStateException("Tree decoration hook failed", failure.get());
        }
        try { callback.set(null, handler); }
        catch (ReflectiveOperationException error) { transformer.reset(instrumentation, AgentBuilder.RedefinitionStrategy.RETRANSFORMATION); throw new IllegalStateException(error); }
    }
    static DynamicType.Builder<?> visitor(DynamicType.Builder<?> builder, String contextOwner) {
        return builder.visit(Advice.to(FrameAdvice.class).on(named("place").and(takesArguments(4))))
                .visit(new AsmVisitorWrapper.ForDeclaredMethods().method(named("place").and(takesArguments(4)), new DecorationVisitor(contextOwner))
                        .writerFlags(ClassWriter.COMPUTE_MAXS | ClassWriter.COMPUTE_FRAMES));
    }
    static final class DecorationVisitor implements AsmVisitorWrapper.ForDeclaredMethods.MethodVisitorWrapper {
        private final String contextOwner;
        DecorationVisitor(String contextOwner) { this.contextOwner = contextOwner; }
        @Override public MethodVisitor wrap(TypeDescription type, MethodDescription method, MethodVisitor visitor,
                                             Implementation.Context implementation, TypePool pool, int writerFlags, int readerFlags) {
            return new MethodVisitor(Opcodes.ASM9, visitor) {
                int empty, context, decorate;
                private void hook(String name, String descriptor) { super.visitMethodInsn(Opcodes.INVOKESTATIC, BRIDGE.replace('.', '/'), name, descriptor, false); }
                @Override public void visitMethodInsn(int opcode, String owner, String name, String descriptor, boolean isInterface) {
                    super.visitMethodInsn(opcode, owner, name, descriptor, isInterface);
                    if (owner.equals("java/util/List") && name.equals("isEmpty") && descriptor.equals("()Z")) { hook("empty", "(Z)Z"); empty++; }
                    if (owner.equals(contextOwner) && name.equals("<init>")) { super.visitInsn(Opcodes.DUP); hook("context", "(Ljava/lang/Object;)V"); context++; }
                    if (owner.equals("java/util/List") && name.equals("forEach") && descriptor.equals("(Ljava/util/function/Consumer;)V")) { hook("decorate", "()V"); decorate++; }
                }
                @Override public void visitEnd() {
                    if (empty != 1 || context != 1 || decorate != 1) throw new IllegalStateException("Unexpected TreeFeature decoration bytecode " + empty + "/" + context + "/" + decorate);
                    super.visitEnd();
                }
            };
        }
    }
    public static final class FrameAdvice {
        @Advice.OnMethodEnter public static void begin(@Advice.This Object feature) { TreeGenerationBridge.begin(feature); }
        @Advice.OnMethodExit(onThrowable = Throwable.class) public static void end() { TreeGenerationBridge.end(); }
    }
    @Override public void close() {
        try { callback.set(null, null); } catch (ReflectiveOperationException error) { throw new IllegalStateException(error); }
        if (!transformer.reset(instrumentation, AgentBuilder.RedefinitionStrategy.RETRANSFORMATION)) throw new IllegalStateException("Could not restore TreeFeature");
    }
}
