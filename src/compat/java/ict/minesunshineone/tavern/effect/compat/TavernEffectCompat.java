package ict.minesunshineone.tavern.effect.compat;

import ict.minesunshineone.tavern.effect.EffectCompatBridge;
import ict.minesunshineone.tavern.effect.MovementRules;
import ict.minesunshineone.tavern.effect.PlayerRespawnBridge;
import ict.minesunshineone.tavern.effect.WaterWalkingBridge;
import ict.minesunshineone.tavern.effect.WaterWalkingHandle;
import java.lang.instrument.Instrumentation;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BiFunction;
import java.util.function.Consumer;
import net.kaleidoscope.lib.compat.ItemCompat;
import net.kaleidoscope.lib.compat.NativeHookInstaller;
import net.kaleidoscope.lib.hook.BridgeBytecode;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.network.protocol.game.ClientboundSetPlayerTeamPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Scoreboard;
import net.momirealms.craftengine.bukkit.api.BukkitAdaptor;
import net.momirealms.craftengine.core.util.VersionHelper;
import net.momirealms.craftengine.libraries.bytebuddy.ByteBuddy;
import net.momirealms.craftengine.libraries.bytebuddy.agent.builder.AgentBuilder;
import net.momirealms.craftengine.libraries.bytebuddy.agent.builder.ResettableClassFileTransformer;
import net.momirealms.craftengine.libraries.bytebuddy.asm.Advice;
import net.momirealms.craftengine.libraries.bytebuddy.description.type.TypeDescription;
import net.momirealms.craftengine.libraries.bytebuddy.dynamic.DynamicType;
import net.momirealms.craftengine.libraries.bytebuddy.dynamic.loading.ClassLoadingStrategy;
import net.momirealms.craftengine.libraries.bytebuddy.implementation.bytecode.assign.Assigner;
import net.momirealms.craftengine.libraries.bytebuddy.pool.TypePool;
import net.momirealms.craftengine.libraries.bytebuddy.utility.JavaModule;
import net.momirealms.craftengine.proxy.bukkit.craftbukkit.CraftWorldProxy;
import net.momirealms.craftengine.proxy.bukkit.craftbukkit.entity.CraftEntityProxy;
import org.bukkit.Location;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.bukkit.craftbukkit.event.CraftEventFactory;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.EntityTargetEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.util.Vector;

import static net.momirealms.craftengine.libraries.bytebuddy.matcher.ElementMatchers.named;
import static net.momirealms.craftengine.libraries.bytebuddy.matcher.ElementMatchers.takesArgument;
import static net.momirealms.craftengine.libraries.bytebuddy.matcher.ElementMatchers.takesArguments;

/**
 * Multi-version (1.21.1-26.3) NMS/CraftBukkit/ByteBuddy bridge for tavern effects.
 * Zero static links to Folia-only RegionizedWorldData or 26.3-only TeamColor/ItemInstance.
 */
public final class TavernEffectCompat implements EffectCompatBridge {
    private static final EquipmentSlot[] ARMOR_SLOTS = {
            EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET
    };
    private static final String RESPAWN_TARGET = "net.minecraft.server.level.ServerPlayer";
    private static final String RESPAWN_BRIDGE = "ict.minesunshineone.tavern.effect.PlayerRespawnBridge";
    private static final String WATER_TARGET = "net.minecraft.world.entity.Entity";
    private static final String WATER_BRIDGE = "ict.minesunshineone.tavern.effect.WaterWalkingBridge";

    private static final Method JUMP_POWER = declaredMethod(LivingEntity.class, "getJumpPower");
    private static final Field RECEIVED_MOVEMENT = optionalDeclaredField(ServerGamePacketListenerImpl.class, "receivedMovementThisTick");
    private static final Field RECEIVED_MOVE_PACKETS = RECEIVED_MOVEMENT != null ? null
            : optionalDeclaredField(ServerGamePacketListenerImpl.class, "receivedMovePacketCount");
    private static final Field KNOWN_MOVE_PACKETS = RECEIVED_MOVEMENT != null ? null
            : optionalDeclaredField(ServerGamePacketListenerImpl.class, "knownMovePacketCount");

    private static volatile MethodHandle hurtHandle;
    private static volatile boolean hurtInitialized;

    private static volatile MethodHandle setTargetHandle;
    private static volatile boolean setTargetThreeArg;
    private static volatile boolean setTargetInitialized;

    private static volatile Method foliaWorldDataMethod;
    private static volatile Field foliaCaptureDropsField;
    private static volatile Field paperCaptureDropsField;

    private static volatile boolean foliaTeleportChecked;
    private static volatile Method foliaTeleportMethod;
    private static volatile long foliaTeleportBaseFlags;
    private static volatile long foliaTeleportUnmountFlag;

    private static final class TeamNative {
        static final Constructor<ClientboundSetPlayerTeamPacket> COPY;
        static final Field MODE;
        static final Method SET_COLOR;
        static final Object YELLOW_ARG;

        static {
            try {
                COPY = ClientboundSetPlayerTeamPacket.class.getDeclaredConstructor(
                        String.class, int.class, Optional.class, Collection.class);
                COPY.setAccessible(true);
                MODE = ClientboundSetPlayerTeamPacket.class.getDeclaredField("method");
                MODE.setAccessible(true);

                Method setColor;
                Object yellowArg;
                try {
                    Class<?> teamColorClass = Class.forName("net.minecraft.world.scores.TeamColor");
                    Object yellow = teamColorClass.getField("YELLOW").get(null);
                    setColor = PlayerTeam.class.getMethod("setColor", Optional.class);
                    yellowArg = Optional.of(yellow);
                } catch (ClassNotFoundException | NoSuchMethodException legacy) {
                    Class<?> chatFormattingClass = Class.forName("net.minecraft.ChatFormatting");
                    Object yellow = chatFormattingClass.getField("YELLOW").get(null);
                    setColor = PlayerTeam.class.getMethod("setColor", chatFormattingClass);
                    yellowArg = yellow;
                }
                SET_COLOR = setColor;
                YELLOW_ARG = yellowArg;
            } catch (ReflectiveOperationException error) {
                throw new IllegalStateException("Cannot initialize GoldTeams native bindings", error);
            }
        }
    }

    public TavernEffectCompat() { }

    @Override
    public Class<?> livingEntityClass() {
        return LivingEntity.class;
    }

    @Override
    public Class<?> mobEntityClass() {
        return Mob.class;
    }

    @Override
    public Class<?> experienceOrbEntityClass() {
        return ExperienceOrb.class;
    }

    @Override
    public float maxHealth(org.bukkit.entity.LivingEntity entity) {
        return ((LivingEntity) CraftEntityProxy.INSTANCE.getEntity(entity)).getMaxHealth();
    }

    @Override
    public void heal(org.bukkit.entity.LivingEntity entity, float amount) {
        ((LivingEntity) CraftEntityProxy.INSTANCE.getEntity(entity)).heal(amount);
    }

    @Override
    public int tickCount(Player player) {
        return ((net.minecraft.world.entity.player.Player) CraftEntityProxy.INSTANCE.getEntity(player)).tickCount;
    }

    @Override
    public void resetTakeXpDelay(Player player) {
        ((net.minecraft.world.entity.player.Player) CraftEntityProxy.INSTANCE.getEntity(player)).takeXpDelay = 0;
    }

    @Override
    public void playerTouchOrb(org.bukkit.entity.ExperienceOrb orb, Player player) {
        net.minecraft.world.entity.player.Player nativePlayer =
                (net.minecraft.world.entity.player.Player) CraftEntityProxy.INSTANCE.getEntity(player);
        ((ExperienceOrb) CraftEntityProxy.INSTANCE.getEntity(orb)).playerTouch(nativePlayer);
    }

    @Override
    public boolean isCropBlock(Object nmsBlock) {
        return nmsBlock instanceof CropBlock;
    }

    @Override
    public void causeFoodExhaustion(Player player, float exhaustion) {
        ((net.minecraft.world.entity.player.Player) CraftEntityProxy.INSTANCE.getEntity(player)).causeFoodExhaustion(exhaustion);
    }

    @Override
    public void clearMobTarget(org.bukkit.entity.Mob mob) {
        Mob nativeMob = (Mob) CraftEntityProxy.INSTANCE.getEntity(mob);
        if (!setTargetInitialized) {
            synchronized (TavernEffectCompat.class) {
                if (!setTargetInitialized) {
                    MethodHandles.Lookup lookup = MethodHandles.publicLookup();
                    try {
                        setTargetHandle = lookup.unreflect(Mob.class.getMethod(
                                "setTarget", LivingEntity.class, EntityTargetEvent.TargetReason.class));
                        setTargetThreeArg = false;
                    } catch (NoSuchMethodException legacy) {
                        try {
                            setTargetHandle = lookup.unreflect(Mob.class.getMethod(
                                    "setTarget", LivingEntity.class, EntityTargetEvent.TargetReason.class, boolean.class));
                            setTargetThreeArg = true;
                        } catch (ReflectiveOperationException error) {
                            throw new IllegalStateException("Cannot resolve Mob.setTarget", error);
                        }
                    } catch (IllegalAccessException error) {
                        throw new IllegalStateException("Cannot unreflect Mob.setTarget", error);
                    }
                    setTargetInitialized = true;
                }
            }
        }
        try {
            if (setTargetThreeArg) {
                setTargetHandle.invoke(nativeMob, (LivingEntity) null, EntityTargetEvent.TargetReason.FORGOT_TARGET, true);
            } else {
                setTargetHandle.invoke(nativeMob, (LivingEntity) null, EntityTargetEvent.TargetReason.FORGOT_TARGET);
            }
        } catch (Throwable error) {
            if (error instanceof Error err) {
                throw err;
            }
            throw new IllegalStateException("Cannot clear mob target", error);
        }
    }

    @Override
    public double[] eyeAndLook(org.bukkit.entity.LivingEntity actor) {
        LivingEntity nativeActor = (LivingEntity) CraftEntityProxy.INSTANCE.getEntity(actor);
        Vec3 eye = nativeActor.getEyePosition();
        Vec3 look = nativeActor.getLookAngle();
        return new double[]{eye.x, eye.y, eye.z, look.x, look.y, look.z};
    }

    @Override
    public float health(org.bukkit.entity.LivingEntity actor) {
        return ((LivingEntity) CraftEntityProxy.INSTANCE.getEntity(actor)).getHealth();
    }

    @Override
    public float[] dimensions(org.bukkit.entity.LivingEntity entity) {
        LivingEntity nativeEntity = (LivingEntity) CraftEntityProxy.INSTANCE.getEntity(entity);
        return new float[]{nativeEntity.getBbHeight(), nativeEntity.getBbWidth()};
    }

    @Override
    public int sonicBoomHit(org.bukkit.entity.LivingEntity actor, org.bukkit.entity.LivingEntity target, float damage) {
        LivingEntity nativeActor = (LivingEntity) CraftEntityProxy.INSTANCE.getEntity(actor);
        LivingEntity nativeTarget = (LivingEntity) CraftEntityProxy.INSTANCE.getEntity(target);
        DamageSource source = nativeActor.level().damageSources().sonicBoom(nativeActor);
        nativeTarget.lastDamageCancelled = false;
        boolean accepted = invokeHurt(nativeTarget, source, damage);
        return (accepted ? 1 : 0) | (!nativeTarget.lastDamageCancelled ? 2 : 0);
    }

    private static boolean invokeHurt(LivingEntity target, DamageSource source, float damage) {
        if (!hurtInitialized) {
            synchronized (TavernEffectCompat.class) {
                if (!hurtInitialized) {
                    try {
                        Method method = VersionHelper.isOrAbove1_21_2
                                ? LivingEntity.class.getMethod("hurtServer", ServerLevel.class, DamageSource.class, float.class)
                                : LivingEntity.class.getMethod("hurt", DamageSource.class, float.class);
                        hurtHandle = MethodHandles.publicLookup().unreflect(method);
                        hurtInitialized = true;
                    } catch (ReflectiveOperationException error) {
                        throw new IllegalStateException("Cannot resolve LivingEntity hurt method", error);
                    }
                }
            }
        }
        try {
            if (VersionHelper.isOrAbove1_21_2) {
                return (boolean) hurtHandle.invoke(target, (ServerLevel) target.level(), source, damage);
            }
            return (boolean) hurtHandle.invoke(target, source, damage);
        } catch (Throwable error) {
            if (error instanceof Error err) {
                throw err;
            }
            throw new IllegalStateException("Cannot apply sonic boom damage", error);
        }
    }

    @Override
    public float entityRandomFloat(org.bukkit.entity.LivingEntity entity) {
        return ((LivingEntity) CraftEntityProxy.INSTANCE.getEntity(entity)).getRandom().nextFloat();
    }

    @Override
    public org.bukkit.inventory.ItemStack damageToOneRemaining(org.bukkit.inventory.ItemStack original) {
        ItemStack nativeCopy = (ItemStack) ItemCompat.asNMSCopy(original);
        if (nativeCopy.isDamageableItem()) {
            nativeCopy.setDamageValue(nativeCopy.getMaxDamage() - 1);
        }
        return ItemCompat.asBukkitCopy(nativeCopy);
    }

    @Override
    public SoundCategory entitySoundSource(Entity entity) {
        return SoundCategory.valueOf(((net.minecraft.world.entity.Entity) CraftEntityProxy.INSTANCE.getEntity(entity)).getSoundSource().name());
    }

    @Override
    public boolean zenithTeleport(org.bukkit.entity.LivingEntity actor, Location destination, Consumer<Entity> onDelivered) {
        ensureFoliaTeleportProbed();
        if (foliaTeleportMethod != null) {
            try {
                net.minecraft.world.entity.Entity nativeEntity = (net.minecraft.world.entity.Entity) CraftEntityProxy.INSTANCE.getEntity(actor);
                Vec3 motion = nativeEntity.getDeltaMovement();
                Vec3 position = new Vec3(destination.getX(), destination.getY(), destination.getZ());
                long flags = foliaTeleportBaseFlags | (actor.isInsideVehicle() ? foliaTeleportUnmountFlag : 0L);
                Consumer<Object> callback = delivered -> {
                    if (delivered instanceof net.minecraft.world.entity.Entity nativeDelivered) {
                        onDelivered.accept(nativeDelivered.getBukkitEntity());
                    }
                };
                return Boolean.TRUE.equals(foliaTeleportMethod.invoke(
                        nativeEntity,
                        BukkitAdaptor.adapt(destination.getWorld()).minecraftWorld(),
                        position,
                        destination.getYaw(),
                        destination.getPitch(),
                        motion,
                        PlayerTeleportEvent.TeleportCause.PLUGIN,
                        flags,
                        callback));
            } catch (ReflectiveOperationException error) {
                throw new IllegalStateException("Folia native teleportAsync failed", error);
            }
        }
        Vector preservedVelocity = actor.getVelocity().clone();
        if (actor.isInsideVehicle()) {
            actor.leaveVehicle();
        }
        actor.teleportAsync(destination, PlayerTeleportEvent.TeleportCause.PLUGIN).thenAccept(ok -> {
            if (Boolean.TRUE.equals(ok)) {
                actor.setVelocity(preservedVelocity);
                onDelivered.accept(actor);
            }
        });
        return true;
    }

    private static void ensureFoliaTeleportProbed() {
        if (foliaTeleportChecked) {
            return;
        }
        synchronized (TavernEffectCompat.class) {
            if (foliaTeleportChecked) {
                return;
            }
            if (VersionHelper.hasFoliaPatch) {
                try {
                    Class<?> entityClass = net.minecraft.world.entity.Entity.class;
                    Method method = entityClass.getMethod("teleportAsync",
                            ServerLevel.class, Vec3.class, Float.class, Float.class, Vec3.class,
                            PlayerTeleportEvent.TeleportCause.class, long.class, Consumer.class);
                    long loadChunk = entityClass.getField("TELEPORT_FLAG_LOAD_CHUNK").getLong(null);
                    long teleportPassengers = entityClass.getField("TELEPORT_FLAG_TELEPORT_PASSENGERS").getLong(null);
                    long unmount = entityClass.getField("TELEPORT_FLAG_UNMOUNT").getLong(null);
                    foliaTeleportBaseFlags = loadChunk | teleportPassengers;
                    foliaTeleportUnmountFlag = unmount;
                    foliaTeleportMethod = method;
                } catch (ReflectiveOperationException ignored) {
                    foliaTeleportMethod = null;
                }
            }
            foliaTeleportChecked = true;
        }
    }

    @Override
    public void validateMovement() {
        if (JUMP_POWER.getReturnType() != float.class
                || (RECEIVED_MOVEMENT != null && RECEIVED_MOVEMENT.getType() != boolean.class)) {
            throw new IllegalStateException("Unsupported client movement bindings");
        }
    }

    @Override
    public boolean playerMoved(Player player) {
        try {
            Object connection = ((ServerPlayer) CraftEntityProxy.INSTANCE.getEntity(player)).connection;
            if (RECEIVED_MOVEMENT != null) {
                return RECEIVED_MOVEMENT.getBoolean(connection);
            }
            if (RECEIVED_MOVE_PACKETS != null && KNOWN_MOVE_PACKETS != null) {
                return RECEIVED_MOVE_PACKETS.getInt(connection) != KNOWN_MOVE_PACKETS.getInt(connection);
            }
            return true;
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException(error);
        }
    }

    @Override
    public MovementRules.Motion knownMovement(Player player) {
        Vec3 vector = ((ServerPlayer) CraftEntityProxy.INSTANCE.getEntity(player)).getKnownMovement();
        return new MovementRules.Motion(vector.x, vector.y, vector.z);
    }

    @Override
    public float jumpPower(Player player) {
        try {
            return ((Number) JUMP_POWER.invoke(CraftEntityProxy.INSTANCE.getEntity(player))).floatValue();
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException(error);
        }
    }

    @Override
    public void sendEntityMotion(Player player, int entityId, MovementRules.Motion velocity) {
        BukkitAdaptor.adapt(player).sendPacket(
                new ClientboundSetEntityMotionPacket(entityId, new Vec3(velocity.x(), velocity.y(), velocity.z())), false);
    }

    @Override
    public Object beginCaptureDrops(World world, List<Object> drops) {
        Level level = (Level) CraftWorldProxy.INSTANCE.getWorld(world);
        try {
            if (VersionHelper.hasFoliaPatch) {
                Method getter = foliaWorldDataMethod;
                if (getter == null) {
                    getter = Level.class.getMethod("getCurrentWorldData");
                    foliaWorldDataMethod = getter;
                }
                Object data = getter.invoke(level);
                if (data == null) {
                    return null;
                }
                Field field = foliaCaptureDropsField;
                if (field == null) {
                    field = data.getClass().getField("captureDrops");
                    foliaCaptureDropsField = field;
                }
                Object previous = field.get(data);
                field.set(data, drops);
                return new Object[]{data, previous};
            }
            Field field = paperCaptureDropsField;
            if (field == null) {
                field = Level.class.getField("captureDrops");
                paperCaptureDropsField = field;
            }
            Object previous = field.get(level);
            field.set(level, drops);
            return new Object[]{level, previous};
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException("Cannot swap level captureDrops", error);
        }
    }

    @Override
    public void endCaptureDrops(World world, Object token) {
        if (!(token instanceof Object[] pair) || pair.length < 2 || pair[0] == null) {
            return;
        }
        try {
            Field field = VersionHelper.hasFoliaPatch ? foliaCaptureDropsField : paperCaptureDropsField;
            if (field != null) {
                field.set(pair[0], pair[1]);
            }
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException("Cannot restore level captureDrops", error);
        }
    }

    @Override
    public boolean destroyBlock(World world, Player player, int x, int y, int z, boolean dropItems) {
        Level level = (Level) CraftWorldProxy.INSTANCE.getWorld(world);
        ServerPlayer actor = (ServerPlayer) CraftEntityProxy.INSTANCE.getEntity(player);
        return level.destroyBlock(new BlockPos(x, y, z), dropItems, actor, 512);
    }

    @Override
    @SuppressWarnings("unchecked")
    public void handleBlockDropItemEvent(Block block, BlockState before, Player player, List<Object> drops) {
        ServerPlayer actor = (ServerPlayer) CraftEntityProxy.INSTANCE.getEntity(player);
        CraftEventFactory.handleBlockDropItemEvent(block, before, actor, (List<ItemEntity>) (List<?>) drops);
    }

    @Override
    public void wearRandomArmor(Player player, World world, Runnable onNoArmor) {
        ServerPlayer actor = (ServerPlayer) CraftEntityProxy.INSTANCE.getEntity(player);
        Level level = (Level) CraftWorldProxy.INSTANCE.getWorld(world);
        List<EquipmentSlot> slots = new ArrayList<>(4);
        for (EquipmentSlot slot : ARMOR_SLOTS) {
            if (!actor.getItemBySlot(slot).isEmpty()) {
                slots.add(slot);
            }
        }
        if (!slots.isEmpty()) {
            EquipmentSlot selected = slots.get(level.getRandom().nextInt(slots.size()));
            ItemStack armor = actor.getItemBySlot(selected);
            if (armor.isDamageableItem()) {
                armor.hurtAndBreak(1, actor, selected);
            }
        } else {
            onNoArmor.run();
        }
    }

    @Override
    public boolean isTeamPacket(Object packet) {
        return packet instanceof ClientboundSetPlayerTeamPacket;
    }

    @Override
    public String teamPacketName(Object packet) {
        return ((ClientboundSetPlayerTeamPacket) packet).getName();
    }

    @Override
    public int teamPacketMode(Object packet) {
        try {
            return TeamNative.MODE.getInt(packet);
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException(error);
        }
    }

    @Override
    public Collection<String> teamPacketPlayers(Object packet) {
        return ((ClientboundSetPlayerTeamPacket) packet).getPlayers();
    }

    @Override
    public Object teamPacketParameters(Object packet) {
        return ((ClientboundSetPlayerTeamPacket) packet).getParameters();
    }

    @Override
    public Object copyTeamPacket(String team, int mode, Object parameters, Collection<String> players) {
        try {
            return TeamNative.COPY.newInstance(team, mode, parameters, players);
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException(error);
        }
    }

    @Override
    public Object createYellowTeamParameters(String name) {
        try {
            PlayerTeam team = new PlayerTeam(new Scoreboard(), name);
            TeamNative.SET_COLOR.invoke(team, TeamNative.YELLOW_ARG);
            return ClientboundSetPlayerTeamPacket.createAddOrModifyPacket(team, true).getParameters();
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException(error);
        }
    }

    @Override
    @SuppressWarnings("unchecked")
    public AutoCloseable installPlayerRespawn(ClassLoader pluginLoader, Consumer<Object> handler) {
        boolean hasFoliaRespawn;
        AtomicReference<Consumer<Object>> handlers;
        AtomicBoolean installed;
        try {
            Class<?> playerClass = Class.forName(RESPAWN_TARGET);
            if (playerClass.getDeclaredMethod("restoreFrom", playerClass, boolean.class).getReturnType() != void.class) {
                throw new IllegalStateException("Native ServerPlayer.restoreFrom signature changed");
            }
            boolean foliaMethod = false;
            try {
                Class<?> reasonClass = Class.forName("org.bukkit.event.player.PlayerRespawnEvent$RespawnReason");
                foliaMethod = playerClass.getDeclaredMethod("respawn", Consumer.class, reasonClass, boolean.class).getReturnType() == void.class;
            } catch (ClassNotFoundException | NoSuchMethodException nonFolia) {
                foliaMethod = false;
            }
            hasFoliaRespawn = foliaMethod;
            Class<?> bridge = injectBridge(pluginLoader, playerClass.getClassLoader(), RESPAWN_BRIDGE);
            handlers = (AtomicReference<Consumer<Object>>) bridge.getField("handler").get(null);
            installed = (AtomicBoolean) bridge.getField("installed").get(null);
            if (handlers.get() != null) {
                throw new IllegalStateException("A player respawn callback is already active");
            }
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException("Cannot bind native player respawn", error);
        }
        Instrumentation instrumentation = NativeHookInstaller.instrumentation();
        if (!installed.compareAndSet(false, true)) {
            throw new IllegalStateException("A player respawn transformer is already installed");
        }
        AtomicReference<Throwable> failure = new AtomicReference<>();
        AtomicInteger changed = new AtomicInteger();
        boolean hookRespawn = hasFoliaRespawn;
        ResettableClassFileTransformer transformer = new AgentBuilder.Default()
                .disableClassFormatChanges()
                .with(AgentBuilder.RedefinitionStrategy.RETRANSFORMATION)
                .with(new AgentBuilder.Listener.Adapter() {
                    @Override
                    public void onError(String name, ClassLoader loader, JavaModule module, boolean loaded, Throwable error) {
                        if (name.equals(RESPAWN_TARGET)) {
                            failure.compareAndSet(null, error);
                        }
                    }

                    @Override
                    public void onTransformation(TypeDescription type, ClassLoader loader, JavaModule module,
                                                 boolean loaded, DynamicType dynamic) {
                        if (type.getName().equals(RESPAWN_TARGET)) {
                            changed.incrementAndGet();
                        }
                    }
                })
                .type(named(RESPAWN_TARGET))
                .transform((builder, type, loader, module, domain) -> {
                    DynamicType.Builder<?> out = builder.visit(Advice.to(CloneAdvice.class).on(
                            named("restoreFrom").and(takesArguments(2))
                                    .and(takesArgument(0, named(RESPAWN_TARGET)))
                                    .and(takesArgument(1, boolean.class))));
                    if (hookRespawn) {
                        out = out.visit(Advice.to(CompletionAdvice.class).on(
                                named("respawn").and(takesArguments(3))
                                        .and(takesArgument(0, Consumer.class))
                                        .and(takesArgument(1, named("org.bukkit.event.player.PlayerRespawnEvent$RespawnReason")))
                                        .and(takesArgument(2, boolean.class))));
                    }
                    return out;
                })
                .installOn(instrumentation);
        if (failure.get() != null || changed.get() != 1) {
            if (transformer.reset(instrumentation, AgentBuilder.RedefinitionStrategy.RETRANSFORMATION)) {
                installed.set(false);
            }
            throw new IllegalStateException("Native player respawn hook incomplete", failure.get());
        }
        if (!handlers.compareAndSet(null, handler)) {
            if (transformer.reset(instrumentation, AgentBuilder.RedefinitionStrategy.RETRANSFORMATION)) {
                installed.set(false);
            }
            throw new IllegalStateException("Player respawn callback changed during installation");
        }
        AtomicBoolean closed = new AtomicBoolean();
        return () -> {
            if (!closed.compareAndSet(false, true)) {
                return;
            }
            handlers.compareAndSet(handler, null);
            if (!transformer.reset(instrumentation, AgentBuilder.RedefinitionStrategy.RETRANSFORMATION)) {
                throw new IllegalStateException("Could not restore player respawn methods");
            }
            installed.set(false);
        };
    }

    @Override
    @SuppressWarnings("unchecked")
    public WaterWalkingHandle installWaterWalking(ClassLoader pluginLoader, BiFunction<Object, Object, Object> handler) {
        ConcurrentMap<UUID, BiFunction<Object, Object, Object>> handlers;
        AtomicBoolean installed;
        Field activeField;
        try {
            Class<?> actorClass = Class.forName(WATER_TARGET);
            Class<?> vectorClass = Class.forName("net.minecraft.world.phys.Vec3");
            if (actorClass.getDeclaredMethod("collide", vectorClass).getReturnType() != vectorClass
                    || actorClass.getDeclaredField("uuid").getType() != UUID.class) {
                throw new IllegalStateException("Incompatible native collision method/UUID field");
            }
            Class<?> bridge = injectBridge(pluginLoader, actorClass.getClassLoader(), WATER_BRIDGE);
            handlers = (ConcurrentMap<UUID, BiFunction<Object, Object, Object>>) bridge.getField("handlers").get(null);
            installed = (AtomicBoolean) bridge.getField("installed").get(null);
            activeField = bridge.getField("active");
            if (!handlers.isEmpty()) {
                throw new IllegalStateException("A water walking callback is already active");
            }
            activeField.setBoolean(null, false);
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException("Cannot bind native water walking", error);
        }
        Instrumentation instrumentation = NativeHookInstaller.instrumentation();
        if (!installed.compareAndSet(false, true)) {
            throw new IllegalStateException("An entity water collision transformer is already installed");
        }
        AtomicReference<Throwable> failure = new AtomicReference<>();
        AtomicInteger applied = new AtomicInteger();
        ResettableClassFileTransformer transformer = new AgentBuilder.Default()
                .disableClassFormatChanges()
                .with(AgentBuilder.RedefinitionStrategy.RETRANSFORMATION)
                .with(new AgentBuilder.Listener.Adapter() {
                    @Override
                    public void onError(String name, ClassLoader loader, JavaModule module, boolean loaded, Throwable error) {
                        if (name.equals(WATER_TARGET)) {
                            failure.compareAndSet(null, error);
                        }
                    }

                    @Override
                    public void onTransformation(TypeDescription type, ClassLoader loader, JavaModule module,
                                                 boolean loaded, DynamicType dynamic) {
                        if (type.getName().equals(WATER_TARGET)) {
                            applied.incrementAndGet();
                        }
                    }
                })
                .type(named(WATER_TARGET))
                .transform((builder, type, loader, module, domain) -> builder.visit(
                        Advice.to(CollisionAdvice.class).on(
                                named("collide").and(takesArguments(1))
                                        .and(takesArgument(0, named("net.minecraft.world.phys.Vec3"))))))
                .installOn(instrumentation);
        if (failure.get() != null || applied.get() != 1) {
            if (transformer.reset(instrumentation, AgentBuilder.RedefinitionStrategy.RETRANSFORMATION)) {
                installed.set(false);
            }
            throw new IllegalStateException("Native water collision hook was not installed", failure.get());
        }
        return new WaterWalkingHandle() {
            private volatile boolean closed;

            private void syncActive() {
                try {
                    activeField.setBoolean(null, !handlers.isEmpty());
                } catch (IllegalAccessException error) {
                    throw new IllegalStateException("Cannot toggle WaterWalkingBridge.active", error);
                }
            }

            @Override
            public synchronized void active(UUID id, boolean value) {
                if (!this.closed && value) {
                    handlers.put(id, handler);
                    if (this.closed) {
                        handlers.remove(id, handler);
                    }
                } else {
                    handlers.remove(id, handler);
                }
                syncActive();
            }

            @Override
            public synchronized void disableAll() {
                handlers.entrySet().removeIf(entry -> entry.getValue() == handler);
                syncActive();
            }

            @Override
            public boolean ready() {
                return !this.closed;
            }

            @Override
            public synchronized void close() {
                if (this.closed) {
                    return;
                }
                this.closed = true;
                disableAll();
                if (!transformer.reset(instrumentation, AgentBuilder.RedefinitionStrategy.RETRANSFORMATION)) {
                    throw new IllegalStateException("Could not restore entity collision");
                }
                installed.set(false);
            }
        };
    }

    private static Class<?> injectBridge(ClassLoader pluginLoader, ClassLoader serverLoader, String bridgeName)
            throws ReflectiveOperationException {
        try {
            return Class.forName(bridgeName, false, serverLoader);
        } catch (ClassNotFoundException absent) {
            var locator = BridgeBytecode.locator(pluginLoader);
            return new ByteBuddy()
                    .redefine(TypePool.Default.of(locator).describe(bridgeName).resolve(), locator)
                    .make()
                    .load(serverLoader, ClassLoadingStrategy.Default.INJECTION)
                    .getLoaded();
        }
    }

    private static Method declaredMethod(Class<?> owner, String name) {
        try {
            Method method = owner.getDeclaredMethod(name);
            method.setAccessible(true);
            return method;
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException(error);
        }
    }

    private static Field optionalDeclaredField(Class<?> owner, String name) {
        try {
            Field field = owner.getDeclaredField(name);
            field.setAccessible(true);
            return field;
        } catch (NoSuchFieldException absent) {
            return null;
        }
    }

    public static final class CompletionAdvice {
        @Advice.OnMethodEnter
        public static void enter(@Advice.Argument(value = 0, readOnly = false) Consumer<Object> callback) {
            callback = PlayerRespawnBridge.wrap(callback);
        }
    }

    public static final class CloneAdvice {
        @Advice.OnMethodExit
        public static void exit(@Advice.This Object actor) {
            PlayerRespawnBridge.restored(actor);
        }
    }

    public static final class CollisionAdvice {
        @Advice.OnMethodExit
        public static void exit(@Advice.This Object actor,
                                @Advice.FieldValue("uuid") UUID id,
                                @Advice.Return(readOnly = false, typing = Assigner.Typing.DYNAMIC) Object movement) {
            movement = WaterWalkingBridge.adjust(id, actor, movement);
        }
    }
}
