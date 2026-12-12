package ict.minesunshineone.tavern.worldgen.compat;

import ict.minesunshineone.tavern.worldgen.ResolvedVine;
import ict.minesunshineone.tavern.worldgen.TreeGenerationBridge;
import ict.minesunshineone.tavern.worldgen.VineDecoration;
import ict.minesunshineone.tavern.worldgen.WorldgenCompatBridge;
import java.lang.instrument.Instrumentation;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CancellationException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BiFunction;
import java.util.function.BooleanSupplier;
import net.kaleidoscope.lib.compat.NativeHookInstaller;
import net.kaleidoscope.lib.hook.BridgeBytecode;
import net.kaleidoscope.lib.util.compat.CapturedBlockWrite;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.TreeFeature;
import net.minecraft.world.level.levelgen.feature.treedecorators.TreeDecorator;
import net.momirealms.craftengine.core.util.VersionHelper;
import net.momirealms.craftengine.libraries.bytebuddy.ByteBuddy;
import net.momirealms.craftengine.libraries.bytebuddy.agent.builder.AgentBuilder;
import net.momirealms.craftengine.libraries.bytebuddy.agent.builder.ResettableClassFileTransformer;
import net.momirealms.craftengine.libraries.bytebuddy.asm.Advice;
import net.momirealms.craftengine.libraries.bytebuddy.asm.AsmVisitorWrapper;
import net.momirealms.craftengine.libraries.bytebuddy.description.method.MethodDescription;
import net.momirealms.craftengine.libraries.bytebuddy.description.type.TypeDescription;
import net.momirealms.craftengine.libraries.bytebuddy.dynamic.DynamicType;
import net.momirealms.craftengine.libraries.bytebuddy.dynamic.loading.ClassLoadingStrategy;
import net.momirealms.craftengine.libraries.bytebuddy.implementation.Implementation;
import net.momirealms.craftengine.libraries.bytebuddy.jar.asm.ClassWriter;
import net.momirealms.craftengine.libraries.bytebuddy.jar.asm.MethodVisitor;
import net.momirealms.craftengine.libraries.bytebuddy.jar.asm.Opcodes;
import net.momirealms.craftengine.libraries.bytebuddy.pool.TypePool;
import net.momirealms.craftengine.libraries.bytebuddy.utility.JavaModule;

import static net.momirealms.craftengine.libraries.bytebuddy.matcher.ElementMatchers.named;
import static net.momirealms.craftengine.libraries.bytebuddy.matcher.ElementMatchers.takesArguments;

/**
 * Multi-version (1.21.1-26.3) TreeFeature decoration hook and wild-vine decorator.
 * Adapts 26.3's 4-arg TreeFeature.place + direct TreeFeature registry vs
 * 1.21.1-26.2's 1-arg TreeFeature.place(FeaturePlaceContext) + ConfiguredFeature.config().
 */
public final class WorldgenCompat implements WorldgenCompatBridge {
    private static final String TARGET = "net.minecraft.world.level.levelgen.feature.TreeFeature";
    private static final String CONTEXT = "net/minecraft/world/level/levelgen/feature/treedecorators/TreeDecorator$Context";
    private static final String BRIDGE = "ict.minesunshineone.tavern.worldgen.TreeGenerationBridge";

    private static final MethodHandle CONTEXT_LEVEL = resolveContextLevel();
    private static volatile MethodHandle configuredFeatureGetter;
    private static volatile MethodHandle configuredConfigGetter;
    private static volatile MethodHandle placeContextConfigGetter;

    private static MethodHandle resolveContextLevel() {
        try {
            return MethodHandles.publicLookup().unreflect(TreeDecorator.Context.class.getMethod("level"))
                    .asType(MethodType.methodType(Object.class, TreeDecorator.Context.class));
        } catch (ReflectiveOperationException error) {
            throw new ExceptionInInitializerError(error);
        }
    }

    private record Written(BlockPos pos, BlockState before, BlockState after, CapturedBlockWrite capture) { }

    public WorldgenCompat() { }

    @Override
    public AutoCloseable installTreeGeneration(ClassLoader pluginLoader, BiFunction<String, Object[], Object> handler) {
        Field callback;
        try {
            ClassLoader serverLoader = Class.forName(TARGET).getClassLoader();
            Class<?> bridge;
            try {
                bridge = Class.forName(BRIDGE, false, serverLoader);
            } catch (ClassNotFoundException absent) {
                var locator = BridgeBytecode.locator(pluginLoader);
                bridge = new ByteBuddy()
                        .redefine(TypePool.Default.of(locator).describe(BRIDGE).resolve(), locator)
                        .make()
                        .load(serverLoader, ClassLoadingStrategy.Default.INJECTION)
                        .getLoaded();
            }
            for (String name : new String[]{"begin", "context"}) {
                bridge.getMethod(name, Object.class);
            }
            bridge.getMethod("empty", boolean.class);
            bridge.getMethod("decorate");
            bridge.getMethod("end");
            callback = bridge.getField("handler");
            if (callback.get(null) != null) {
                throw new IllegalStateException("A Tavern tree generation callback is already installed");
            }
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException("Cannot inject server-loader tree bridge", error);
        }
        Instrumentation instrumentation = NativeHookInstaller.instrumentation();
        AtomicReference<Throwable> failure = new AtomicReference<>();
        AtomicBoolean transformed = new AtomicBoolean();
        ResettableClassFileTransformer transformer = new AgentBuilder.Default()
                .disableClassFormatChanges()
                .with(AgentBuilder.RedefinitionStrategy.RETRANSFORMATION)
                .with(new AgentBuilder.Listener.Adapter() {
                    @Override
                    public void onError(String name, ClassLoader loader, JavaModule module, boolean loaded, Throwable error) {
                        failure.compareAndSet(null, error);
                    }

                    @Override
                    public void onTransformation(TypeDescription type, ClassLoader loader, JavaModule module,
                                                 boolean loaded, DynamicType dynamic) {
                        transformed.set(true);
                    }
                })
                .type(named(TARGET))
                .transform((builder, type, loader, module, domain) -> visitor(builder))
                .installOn(instrumentation);
        if (failure.get() != null || !transformed.get()) {
            transformer.reset(instrumentation, AgentBuilder.RedefinitionStrategy.RETRANSFORMATION);
            throw new IllegalStateException("Tree decoration hook failed", failure.get());
        }
        try {
            callback.set(null, handler);
        } catch (ReflectiveOperationException error) {
            transformer.reset(instrumentation, AgentBuilder.RedefinitionStrategy.RETRANSFORMATION);
            throw new IllegalStateException(error);
        }
        return () -> {
            try {
                callback.set(null, null);
            } catch (ReflectiveOperationException error) {
                throw new IllegalStateException(error);
            }
            if (!transformer.reset(instrumentation, AgentBuilder.RedefinitionStrategy.RETRANSFORMATION)) {
                throw new IllegalStateException("Could not restore TreeFeature");
            }
        };
    }

    @Override
    public Object resolveTreeBindingKey(Object registryValue) {
        if (registryValue == null) {
            return null;
        }
        if (VersionHelper.isOrAbove26_3) {
            return registryValue instanceof TreeFeature ? registryValue : null;
        }
        try {
            MethodHandle featGetter = configuredFeatureGetter;
            MethodHandle cfgGetter = configuredConfigGetter;
            if (featGetter == null || cfgGetter == null) {
                MethodHandles.Lookup lookup = MethodHandles.publicLookup();
                featGetter = lookup.unreflect(registryValue.getClass().getMethod("feature"));
                cfgGetter = lookup.unreflect(registryValue.getClass().getMethod("config"));
                configuredFeatureGetter = featGetter;
                configuredConfigGetter = cfgGetter;
            }
            Object feature = featGetter.invoke(registryValue);
            return feature instanceof TreeFeature ? cfgGetter.invoke(registryValue) : null;
        } catch (Throwable error) {
            if (error instanceof Error err) {
                throw err;
            }
            throw new IllegalStateException("Cannot inspect ConfiguredFeature for grape tree binding", error);
        }
    }

    @Override
    public Object resolveTreeRuntimeKey(Object beginArg) {
        if (beginArg == null) {
            return null;
        }
        if (VersionHelper.isOrAbove26_3) {
            return beginArg;
        }
        try {
            MethodHandle cfgGetter = placeContextConfigGetter;
            if (cfgGetter == null) {
                cfgGetter = MethodHandles.publicLookup().unreflect(beginArg.getClass().getMethod("config"));
                placeContextConfigGetter = cfgGetter;
            }
            return cfgGetter.invoke(beginArg);
        } catch (Throwable error) {
            if (error instanceof Error err) {
                throw err;
            }
            throw new IllegalStateException("Cannot inspect FeaturePlaceContext.config()", error);
        }
    }

    @Override
    public void decorateTree(Object treeContext, List<ResolvedVine> decorators, BooleanSupplier stillValid) {
        TreeDecorator.Context context = (TreeDecorator.Context) treeContext;
        RandomSource random = context.random();
        WorldGenLevel level;
        try {
            level = (WorldGenLevel) CONTEXT_LEVEL.invokeExact(context);
        } catch (Throwable error) {
            if (error instanceof Error err) {
                throw err;
            }
            throw new IllegalStateException("Cannot read TreeDecorator.Context.level()", error);
        }
        Iterable<BlockPos> leaves = context.leaves();
        List<Written> written = new ArrayList<>();
        try {
            for (ResolvedVine decoration : decorators) {
                BlockState headState = (BlockState) decoration.headState();
                BlockState bodyState = (BlockState) decoration.bodyState();
                decoration.decoration().place(new VineDecoration.Space<BlockPos>() {
                    @Override public Iterable<BlockPos> leaves() { return leaves; }
                    @Override public BlockPos below(BlockPos pos, int count) { return pos.below(count); }
                    @Override public boolean air(BlockPos pos) { return context.isAir(pos); }
                    @Override public void set(BlockPos pos, boolean head) {
                        if (!stillValid.getAsBoolean()) {
                            throw new CancellationException();
                        }
                        if (!level.ensureCanWrite(pos)) {
                            throw new CancellationException("Grape target is outside the writable generation area");
                        }
                        BlockState before = level.getBlockState(pos);
                        BlockState after = head ? headState : bodyState;
                        if (!before.isAir()) {
                            throw new CancellationException("Grape target changed during generation");
                        }
                        var states = CapturedBlockWrite.activeStates(level);
                        var capture = states == null ? null : new CapturedBlockWrite(states, pos, after);
                        written.add(new Written(pos, before, after, capture));
                        try {
                            context.setBlock(pos, after);
                        } finally {
                            if (capture != null) {
                                capture.capture();
                            }
                        }
                        if (!stillValid.getAsBoolean()) {
                            throw new CancellationException();
                        }
                        if (level.getBlockState(pos) != after) {
                            throw new IllegalStateException("Native grape write rejected");
                        }
                    }
                    @Override public int nextInt(int bound) { return random.nextInt(bound); }
                    @Override public float nextFloat() { return random.nextFloat(); }
                });
            }
            if (!stillValid.getAsBoolean()) {
                throw new CancellationException();
            }
        } catch (RuntimeException error) {
            for (int index = written.size() - 1; index >= 0; index--) {
                Written value = written.get(index);
                try {
                    if (value.capture != null) {
                        value.capture.restore();
                        continue;
                    }
                    if (level.getBlockState(value.pos) != value.after) {
                        continue;
                    }
                    context.setBlock(value.pos, value.before);
                    if (level.getBlockState(value.pos) != value.before) {
                        error.addSuppressed(new IllegalStateException("Native grape rollback rejected"));
                    }
                } catch (RuntimeException rollback) {
                    error.addSuppressed(rollback);
                }
            }
            throw error;
        }
    }

    private static DynamicType.Builder<?> visitor(DynamicType.Builder<?> builder) {
        if (VersionHelper.isOrAbove26_3) {
            return builder
                    .visit(Advice.to(FrameAdvice263.class).on(named("place").and(takesArguments(4))))
                    .visit(new AsmVisitorWrapper.ForDeclaredMethods()
                            .method(named("place").and(takesArguments(4)), new DecorationVisitor())
                            .writerFlags(ClassWriter.COMPUTE_MAXS | ClassWriter.COMPUTE_FRAMES));
        }
        return builder
                .visit(Advice.to(FrameAdviceLegacy.class).on(named("place").and(takesArguments(1))))
                .visit(new AsmVisitorWrapper.ForDeclaredMethods()
                        .method(named("place").and(takesArguments(1)), new DecorationVisitor())
                        .writerFlags(ClassWriter.COMPUTE_MAXS | ClassWriter.COMPUTE_FRAMES));
    }

    private static final class DecorationVisitor implements AsmVisitorWrapper.ForDeclaredMethods.MethodVisitorWrapper {
        @Override
        public MethodVisitor wrap(TypeDescription type, MethodDescription method, MethodVisitor visitor,
                                  Implementation.Context implementation, TypePool pool, int writerFlags, int readerFlags) {
            return new MethodVisitor(Opcodes.ASM9, visitor) {
                int empty, context, decorate;

                private void hook(String name, String descriptor) {
                    super.visitMethodInsn(Opcodes.INVOKESTATIC, BRIDGE.replace('.', '/'), name, descriptor, false);
                }

                @Override
                public void visitMethodInsn(int opcode, String owner, String name, String descriptor, boolean isInterface) {
                    super.visitMethodInsn(opcode, owner, name, descriptor, isInterface);
                    if (owner.equals("java/util/List") && name.equals("isEmpty") && descriptor.equals("()Z")) {
                        hook("empty", "(Z)Z");
                        this.empty++;
                    }
                    if (owner.equals(CONTEXT) && name.equals("<init>")) {
                        super.visitInsn(Opcodes.DUP);
                        hook("context", "(Ljava/lang/Object;)V");
                        this.context++;
                    }
                    if (owner.equals("java/util/List") && name.equals("forEach") && descriptor.equals("(Ljava/util/function/Consumer;)V")) {
                        hook("decorate", "()V");
                        this.decorate++;
                    }
                }

                @Override
                public void visitEnd() {
                    if (this.empty != 1 || this.context != 1 || this.decorate != 1) {
                        throw new IllegalStateException("Unexpected TreeFeature decoration bytecode "
                                + this.empty + "/" + this.context + "/" + this.decorate);
                    }
                    super.visitEnd();
                }
            };
        }
    }

    public static final class FrameAdvice263 {
        @Advice.OnMethodEnter
        public static void begin(@Advice.This Object feature) {
            TreeGenerationBridge.begin(feature);
        }

        @Advice.OnMethodExit(onThrowable = Throwable.class)
        public static void end() {
            TreeGenerationBridge.end();
        }
    }

    public static final class FrameAdviceLegacy {
        @Advice.OnMethodEnter
        public static void begin(@Advice.Argument(0) Object placeContext) {
            TreeGenerationBridge.begin(placeContext);
        }

        @Advice.OnMethodExit(onThrowable = Throwable.class)
        public static void end() {
            TreeGenerationBridge.end();
        }
    }
}
