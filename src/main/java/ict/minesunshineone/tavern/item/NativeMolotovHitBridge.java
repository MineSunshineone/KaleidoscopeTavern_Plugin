package ict.minesunshineone.tavern.item;

import net.momirealms.craftengine.libraries.bytebuddy.agent.ByteBuddyAgent;
import net.momirealms.craftengine.libraries.bytebuddy.agent.builder.AgentBuilder;
import net.momirealms.craftengine.libraries.bytebuddy.agent.builder.ResettableClassFileTransformer;
import net.momirealms.craftengine.libraries.bytebuddy.asm.Advice;
import net.momirealms.craftengine.libraries.bytebuddy.utility.JavaModule;
import net.momirealms.craftengine.libraries.bytebuddy.description.type.TypeDescription;
import net.momirealms.craftengine.libraries.bytebuddy.dynamic.DynamicType;
import org.bukkit.*;
import org.bukkit.entity.Projectile;
import org.bukkit.persistence.PersistentDataType;
import java.lang.instrument.Instrumentation;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import static net.momirealms.craftengine.libraries.bytebuddy.matcher.ElementMatchers.*;

/** Tagged carrier snowballs use the source's no-damage hit and fire after native block interaction. */
public final class NativeMolotovHitBridge implements AutoCloseable {
    private final Instrumentation instrumentation;
    private final ResettableClassFileTransformer transformer;
    public NativeMolotovHitBridge() {
        String name = "net.minecraft.world.entity.projectile.throwableitemprojectile.Snowball";
        try {
            Class<?> snowball = Class.forName(name);
            snowball.getDeclaredMethod("onHit", Class.forName("net.minecraft.world.phys.HitResult"));
            snowball.getDeclaredMethod("onHitEntity", Class.forName("net.minecraft.world.phys.EntityHitResult"));
            Class.forName("net.minecraft.world.entity.Entity").getMethod("getBukkitEntity");
        } catch (ReflectiveOperationException error) { throw new IllegalStateException("Native molotov carrier API is unavailable", error); }
        Instrumentation agent;
        try { agent = ByteBuddyAgent.getInstrumentation(); }
        catch (IllegalStateException unavailable) { agent = ByteBuddyAgent.install(); }
        instrumentation = agent;
        AtomicReference<Throwable> failure = new AtomicReference<>();
        AtomicBoolean transformed = new AtomicBoolean();
        transformer = new AgentBuilder.Default().disableClassFormatChanges().with(AgentBuilder.RedefinitionStrategy.RETRANSFORMATION)
                .with(new AgentBuilder.Listener.Adapter() {
                    @Override public void onError(String type, ClassLoader loader, JavaModule module, boolean loaded, Throwable error) { failure.compareAndSet(null, error); }
                    @Override public void onTransformation(TypeDescription type, ClassLoader loader, JavaModule module, boolean loaded, DynamicType dynamic) { transformed.set(true); }
                }).type(named(name)).transform((builder, type, loader, module, domain) -> builder
                        .visit(Advice.to(DamageAdvice.class).on(named("onHitEntity").and(takesArguments(1))))
                        .visit(Advice.to(HitAdvice.class).on(named("onHit").and(takesArguments(1)))))
                .installOn(instrumentation);
        if (failure.get() != null || !transformed.get()) {
            transformer.reset(instrumentation, AgentBuilder.RedefinitionStrategy.RETRANSFORMATION);
            throw new IllegalStateException("Native molotov hit advice failed", failure.get());
        }
    }
    @Override public void close() {
        if (!transformer.reset(instrumentation, AgentBuilder.RedefinitionStrategy.RETRANSFORMATION)) throw new IllegalStateException("Could not restore native snowball hit methods");
    }
    public static final class DamageAdvice {
        @Advice.OnMethodEnter(skipOn = Advice.OnNonDefaultValue.class)
        public static boolean enter(@Advice.This Object entity) {
            try {
                Object bukkit = Class.forName("net.minecraft.world.entity.Entity").getMethod("getBukkitEntity").invoke(entity);
                return bukkit instanceof Projectile projectile && projectile.getPersistentDataContainer().has(
                        new NamespacedKey("kaleidoscope_tavern", "molotov_projectile"), PersistentDataType.BYTE);
            } catch (ReflectiveOperationException error) { throw new IllegalStateException("Cannot inspect molotov carrier", error); }
        }
    }
    public static final class HitAdvice {
        @Advice.OnMethodExit
        @SuppressWarnings("unchecked")
        public static void exit(@Advice.This Object entity) {
            try {
                Object bukkit = Class.forName("net.minecraft.world.entity.Entity").getMethod("getBukkitEntity").invoke(entity);
                if (!(bukkit instanceof Projectile projectile) || !projectile.getPersistentDataContainer().has(
                        new NamespacedKey("kaleidoscope_tavern", "molotov_projectile"), PersistentDataType.BYTE)) return;
                var plugin = Bukkit.getPluginManager().getPlugin("KaleidoscopeTavernPlugin");
                if (plugin == null || !plugin.isEnabled() || !plugin.getClass().getName().equals("ict.minesunshineone.tavern.plugin.KaleidoscopeTavernPlugin")) return;
                Object handler = plugin.getClass().getMethod("ictMolotovHitHandler").invoke(plugin);
                if (handler instanceof Consumer<?>) ((Consumer<Projectile>) handler).accept(projectile);
            } catch (Throwable error) { Bukkit.getLogger().log(java.util.logging.Level.SEVERE, "Native molotov hit callback failed", error); }
        }
    }
}
