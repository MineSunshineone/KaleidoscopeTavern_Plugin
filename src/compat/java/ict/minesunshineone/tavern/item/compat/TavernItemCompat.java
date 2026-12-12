package ict.minesunshineone.tavern.item.compat;

import ict.minesunshineone.tavern.item.ItemCompatBridge;
import ict.minesunshineone.tavern.item.LightMiningPackets;
import io.netty.buffer.ByteBuf;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.lang.instrument.Instrumentation;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BiConsumer;
import java.util.function.BiFunction;
import java.util.function.BiPredicate;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;
import net.kaleidoscope.lib.compat.EntityClassResolver;
import net.kaleidoscope.lib.compat.EnvironmentCompat;
import net.kaleidoscope.lib.compat.ItemCompat;
import net.kaleidoscope.lib.compat.NativeHookInstaller;
import net.kaleidoscope.lib.hook.NativeHookRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.SectionPos;
import net.minecraft.network.ProtocolInfo;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.protocol.BundleDelimiterPacket;
import net.minecraft.network.protocol.BundlePacket;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;
import net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket;
import net.minecraft.network.protocol.game.ClientboundBundlePacket;
import net.minecraft.network.protocol.game.ClientboundForgetLevelChunkPacket;
import net.minecraft.network.protocol.game.ClientboundLevelChunkWithLightPacket;
import net.minecraft.network.protocol.game.ClientboundLightUpdatePacket;
import net.minecraft.network.protocol.game.ClientboundRemoveEntitiesPacket;
import net.minecraft.network.protocol.game.ClientboundRespawnPacket;
import net.minecraft.network.protocol.game.ClientboundSectionBlocksUpdatePacket;
import net.minecraft.network.protocol.game.ClientboundStartConfigurationPacket;
import net.minecraft.network.protocol.game.GameProtocols;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerPlayerGameMode;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.PlayerModelPart;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUtils;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.BucketPickup;
import net.minecraft.world.level.block.LiquidBlockContainer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.momirealms.craftengine.bukkit.api.BukkitAdaptor;
import net.momirealms.craftengine.bukkit.plugin.BukkitCraftEngine;
import net.momirealms.craftengine.bukkit.util.BlockStateUtils;
import net.momirealms.craftengine.bukkit.util.BukkitItemUtils;
import net.momirealms.craftengine.bukkit.util.DirectionUtils;
import net.momirealms.craftengine.core.block.UpdateFlags;
import net.momirealms.craftengine.core.entity.furniture.Furniture;
import net.momirealms.craftengine.core.entity.player.InteractionResult;
import net.momirealms.craftengine.core.util.FriendlyByteBuf;
import net.momirealms.craftengine.core.util.VersionHelper;
import net.momirealms.craftengine.core.world.context.InteractEntityContext;
import net.momirealms.craftengine.libraries.antigrieflib.Flag;
import net.momirealms.craftengine.libraries.bytebuddy.agent.builder.AgentBuilder;
import net.momirealms.craftengine.libraries.bytebuddy.agent.builder.ResettableClassFileTransformer;
import net.momirealms.craftengine.libraries.bytebuddy.asm.Advice;
import net.momirealms.craftengine.libraries.bytebuddy.description.type.TypeDescription;
import net.momirealms.craftengine.libraries.bytebuddy.dynamic.DynamicType;
import net.momirealms.craftengine.libraries.bytebuddy.implementation.bytecode.assign.Assigner;
import net.momirealms.craftengine.libraries.bytebuddy.utility.JavaModule;
import net.momirealms.craftengine.proxy.bukkit.craftbukkit.CraftWorldProxy;
import net.momirealms.craftengine.proxy.bukkit.craftbukkit.entity.CraftEntityProxy;
import net.momirealms.craftengine.proxy.minecraft.network.protocol.game.ClientboundRemoveEntitiesPacketProxy;
import org.bukkit.Bukkit;
import org.bukkit.GameEvent;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.Statistic;
import org.bukkit.World;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Snowball;
import org.bukkit.event.player.PlayerBucketEmptyEvent;
import org.bukkit.event.player.PlayerBucketEvent;
import org.bukkit.event.player.PlayerBucketFillEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.persistence.PersistentDataType;

import static net.momirealms.craftengine.libraries.bytebuddy.matcher.ElementMatchers.named;
import static net.momirealms.craftengine.libraries.bytebuddy.matcher.ElementMatchers.takesArgument;
import static net.momirealms.craftengine.libraries.bytebuddy.matcher.ElementMatchers.takesArguments;

/**
 * Multi-version (1.21.1-26.3) NMS/ByteBuddy bridge for tavern items:
 * shaker, worn string lights, molotovs, light water/block/mining interactions, and NPC drink consumption.
 * Zero static links to 26.3-only ItemInstance, EnvironmentAttributes, throwableitemprojectile.Snowball,
 * or triggers.CriteriaTriggers; zero cross-plugin/internal ict* reflection.
 */
public final class TavernItemCompat implements ItemCompatBridge {
    public static final String KEY_MOLOTOV_HIT = "tavern:molotov_hit";
    public static final String KEY_NPC_BEGIN = "tavern:npc_drink_begin";
    public static final String KEY_NPC_PRESERVE = "tavern:npc_drink_preserve";
    public static final String KEY_SHAKER_TICK = "tavern:shaker_use_tick";

    @Retention(RetentionPolicy.RUNTIME)
    @Target(ElementType.PARAMETER)
    public @interface HookSlot { }

    private volatile ClassLoader molotovServerLoader;
    private volatile int molotovSlot = -1;
    private volatile boolean molotovInstalled;
    private volatile ClassLoader npcServerLoader;
    private volatile int shakerTickSlot = -1;
    private volatile boolean npcInstalled;

    private static final BlockState WATER_BLOCK = Blocks.WATER.defaultBlockState();
    private static final FluidState WATER_STATE = WATER_BLOCK.getFluidState();

    private static final class CriteriaNative {
        static final Object PLACED_BLOCK;
        static final MethodHandle PLACED_TRIGGER;
        static final Object FILLED_BUCKET;
        static final MethodHandle FILLED_TRIGGER;

        static {
            try {
                Class<?> triggers = EntityClassResolver.criteriaTriggers();
                MethodHandles.Lookup lookup = MethodHandles.publicLookup();
                PLACED_BLOCK = triggers.getField("PLACED_BLOCK").get(null);
                PLACED_TRIGGER = resolveTrigger(lookup, PLACED_BLOCK.getClass(), ServerPlayer.class, BlockPos.class);
                FILLED_BUCKET = triggers.getField("FILLED_BUCKET").get(null);
                FILLED_TRIGGER = resolveTrigger(lookup, FILLED_BUCKET.getClass(), ServerPlayer.class);
            } catch (ReflectiveOperationException error) {
                throw new IllegalStateException("Cannot resolve CriteriaTriggers bindings", error);
            }
        }

        private static MethodHandle resolveTrigger(MethodHandles.Lookup lookup, Class<?> owner, Class<?>... prefix)
                throws ReflectiveOperationException {
            Class<?>[] modern = new Class<?>[prefix.length + 1];
            System.arraycopy(prefix, 0, modern, 0, prefix.length);
            modern[prefix.length] = EntityClassResolver.itemInstanceOrStack();
            try {
                return lookup.unreflect(owner.getMethod("trigger", modern));
            } catch (NoSuchMethodException fallback) {
                modern[prefix.length] = ItemStack.class;
                return lookup.unreflect(owner.getMethod("trigger", modern));
            }
        }
    }

    private static final class WaterNative {
        static final MethodHandle MAY_INTERACT;
        static final MethodHandle CAN_PLACE_LIQUID;
        static final MethodHandle PICKUP_BLOCK;

        static {
            MethodHandles.Lookup lookup = MethodHandles.publicLookup();
            MAY_INTERACT = resolveActorMethod(lookup, Level.class, "mayInteract",
                    net.minecraft.world.entity.Entity.class, BlockPos.class);
            CAN_PLACE_LIQUID = resolveActorMethod(lookup, LiquidBlockContainer.class, "canPlaceLiquid",
                    LivingEntity.class, BlockGetter.class, BlockPos.class, BlockState.class, Fluid.class);
            PICKUP_BLOCK = resolveActorMethod(lookup, BucketPickup.class, "pickupBlock",
                    LivingEntity.class, LevelAccessor.class, BlockPos.class, BlockState.class);
        }

        private static MethodHandle resolveActorMethod(MethodHandles.Lookup lookup, Class<?> owner, String name,
                                                       Class<?> modernActor, Class<?>... rest) {
            Class<?>[] params = new Class<?>[rest.length + 1];
            System.arraycopy(rest, 0, params, 1, rest.length);
            params[0] = modernActor;
            try {
                return lookup.unreflect(owner.getMethod(name, params));
            } catch (ReflectiveOperationException legacy) {
                params[0] = net.minecraft.world.entity.player.Player.class;
                try {
                    return lookup.unreflect(owner.getMethod(name, params));
                } catch (ReflectiveOperationException error) {
                    throw new IllegalStateException("Cannot resolve " + owner.getSimpleName() + "." + name, error);
                }
            }
        }

        static boolean mayInteract(Level level, net.minecraft.world.entity.Entity actor, BlockPos pos) {
            try {
                return (boolean) MAY_INTERACT.invoke(level, actor, pos);
            } catch (Throwable error) {
                if (error instanceof Error err) {
                    throw err;
                }
                throw new IllegalStateException("Cannot invoke Level.mayInteract", error);
            }
        }

        static boolean canPlaceLiquid(LiquidBlockContainer container, LivingEntity actor,
                                      Level level, BlockPos pos, BlockState state, Fluid fluid) {
            try {
                return (boolean) CAN_PLACE_LIQUID.invoke(container, actor, level, pos, state, fluid);
            } catch (Throwable error) {
                if (error instanceof Error err) {
                    throw err;
                }
                throw new IllegalStateException("Cannot invoke LiquidBlockContainer.canPlaceLiquid", error);
            }
        }

        static ItemStack pickupBlock(BucketPickup pickup, LivingEntity actor,
                                     Level level, BlockPos pos, BlockState state) {
            try {
                return (ItemStack) PICKUP_BLOCK.invoke(pickup, actor, level, pos, state);
            } catch (Throwable error) {
                if (error instanceof Error err) {
                    throw err;
                }
                throw new IllegalStateException("Cannot invoke BucketPickup.pickupBlock", error);
            }
        }
    }

    private static final class SwingNative {
        static final MethodHandle GET_SWING_ANIMATION;
        static final MethodHandle GET_CURRENT_SWING;
        static final MethodHandle SWING_HAND;
        static final MethodHandle GET_ATTACK_ANIM;
        static final Field SWINGING_ARM_FIELD;

        static {
            MethodHandle swingAnim = null;
            MethodHandle currentSwing = null;
            MethodHandle swingHand = null;
            MethodHandle attackAnim = null;
            Field swingingArm = null;
            MethodHandles.Lookup lookup = MethodHandles.publicLookup();
            try {
                Method animMethod = LivingEntity.class.getMethod("getSwingAnimation", float.class);
                Method curMethod = LivingEntity.class.getMethod("getCurrentSwing");
                swingAnim = lookup.unreflect(animMethod);
                currentSwing = lookup.unreflect(curMethod);
                swingHand = lookup.unreflect(curMethod.getReturnType().getMethod("hand"));
            } catch (ReflectiveOperationException legacy) {
                try {
                    attackAnim = lookup.unreflect(LivingEntity.class.getMethod("getAttackAnim", float.class));
                    swingingArm = LivingEntity.class.getField("swingingArm");
                } catch (ReflectiveOperationException error) {
                    throw new IllegalStateException("Cannot resolve LivingEntity swing API", error);
                }
            }
            GET_SWING_ANIMATION = swingAnim;
            GET_CURRENT_SWING = currentSwing;
            SWING_HAND = swingHand;
            GET_ATTACK_ANIM = attackAnim;
            SWINGING_ARM_FIELD = swingingArm;
        }
    }

    private static final class InteractionNative {
        static final Object FAIL;
        static final MethodHandle CONSUMES_ACTION;

        static {
            try {
                Class<?> type = net.minecraft.world.InteractionResult.class;
                FAIL = type.getField("FAIL").get(null);
                CONSUMES_ACTION = MethodHandles.publicLookup().unreflect(type.getMethod("consumesAction"))
                        .asType(MethodType.methodType(boolean.class, Object.class));
            } catch (ReflectiveOperationException error) {
                throw new ExceptionInInitializerError(error);
            }
        }

        static boolean isFail(Object result) {
            return FAIL.equals(result);
        }

        static boolean consumesAction(Object result) {
            if (result == null) {
                return false;
            }
            try {
                return (boolean) CONSUMES_ACTION.invokeExact(result);
            } catch (Throwable error) {
                if (error instanceof Error err) {
                    throw err;
                }
                throw new IllegalStateException("Cannot inspect InteractionResult.consumesAction()", error);
            }
        }
    }

    public TavernItemCompat() { }

    @Override
    public void releaseUsingItem(Player player) {
        ((LivingEntity) CraftEntityProxy.INSTANCE.getEntity(player)).releaseUsingItem();
    }

    @Override
    public Object rootVehicle(Entity entity) {
        return ((net.minecraft.world.entity.Entity) CraftEntityProxy.INSTANCE.getEntity(entity)).getRootVehicle();
    }

    @Override
    public boolean selectableEntity(Entity actor, Object playerVehicle) {
        net.minecraft.world.entity.Entity raw = (net.minecraft.world.entity.Entity) CraftEntityProxy.INSTANCE.getEntity(actor);
        return raw.getRootVehicle() != playerVehicle && raw.isPickable() && !raw.isSpectator();
    }

    @Override
    public WearSnapshot inspectWearer(org.bukkit.entity.LivingEntity actor, boolean isPlayer, boolean sleeping, boolean fallFlying) {
        LivingEntity nativeActor = (LivingEntity) CraftEntityProxy.INSTANCE.getEntity(actor);
        int fallTicks = fallFlying ? nativeActor.getFallFlyingTicks() : 0;
        int deathTicks = nativeActor.deathTime;
        int bed = -1;
        if (sleeping) {
            Direction direction = nativeActor.getBedOrientation();
            if (direction != null) {
                bed = switch (direction) {
                    case SOUTH -> 0;
                    case WEST -> 1;
                    case NORTH -> 2;
                    case EAST -> 3;
                    default -> -1;
                };
            }
        }
        float standingEyeHeight = bed >= 0 ? nativeActor.getEyeHeight(Pose.STANDING) : 0f;
        float scale = nativeActor.getScale();
        float swingProgress = 0f;
        boolean swingOffHand = false;
        if (isPlayer) {
            try {
                if (SwingNative.GET_SWING_ANIMATION != null) {
                    float progress = (float) SwingNative.GET_SWING_ANIMATION.invoke(nativeActor, 1f);
                    if (progress > 0f) {
                        Object swing = SwingNative.GET_CURRENT_SWING.invoke(nativeActor);
                        if (swing != null) {
                            swingProgress = progress;
                            swingOffHand = SwingNative.SWING_HAND.invoke(swing) == InteractionHand.OFF_HAND;
                        }
                    }
                } else {
                    float progress = (float) SwingNative.GET_ATTACK_ANIM.invoke(nativeActor, 1f);
                    if (progress > 0f) {
                        swingProgress = progress;
                        swingOffHand = SwingNative.SWINGING_ARM_FIELD.get(nativeActor) == InteractionHand.OFF_HAND;
                    }
                }
            } catch (Throwable error) {
                if (error instanceof Error err) {
                    throw err;
                }
                throw new IllegalStateException("Cannot inspect wearer swing state", error);
            }
        }
        boolean capeShown = !(nativeActor instanceof net.minecraft.world.entity.player.Player nativePlayer)
                || nativePlayer.isModelPartShown(PlayerModelPart.CAPE);
        return new WearSnapshot(fallTicks, deathTicks, bed, standingEyeHeight, scale, swingProgress, swingOffHand, capeShown);
    }

    @Override
    public boolean isRemoved(org.bukkit.entity.LivingEntity actor) {
        return ((net.minecraft.world.entity.Entity) CraftEntityProxy.INSTANCE.getEntity(actor)).isRemoved();
    }

    @Override
    public void shootMolotov(Snowball projectile, org.bukkit.entity.LivingEntity shooter) {
        Location direction = shooter.getLocation();
        ((Projectile) CraftEntityProxy.INSTANCE.getEntity(projectile)).shootFromRotation(
                (net.minecraft.world.entity.Entity) CraftEntityProxy.INSTANCE.getEntity(shooter),
                direction.getPitch(), direction.getYaw(), 0f, .8f, 1f);
    }

    @Override
    public Object molotovFacing(Snowball projectile) {
        return ((net.minecraft.world.entity.Entity) CraftEntityProxy.INSTANCE.getEntity(projectile)).getDirection();
    }

    private static boolean ownsArea(World world, int x, int z, int radius) {
        int minX = (x - radius) >> 4, maxX = (x + radius) >> 4;
        int minZ = (z - radius) >> 4, maxZ = (z + radius) >> 4;
        for (int cx = minX; cx <= maxX; cx++) {
            for (int cz = minZ; cz <= maxZ; cz++) {
                if (!world.isChunkLoaded(cx, cz) || !Bukkit.isOwnedByCurrentRegion(world, cx, cz)) {
                    return false;
                }
            }
        }
        return true;
    }

    @Override
    public BlockData molotovFire(Location location, Object facing) {
        World world = location.getWorld();
        int x = location.getBlockX(), y = location.getBlockY(), z = location.getBlockZ();
        if (y < world.getMinHeight() || y >= world.getMaxHeight()
                || !ownsArea(world, x, z, 1) || !world.getBlockAt(x, y, z).getType().isAir()) {
            return null;
        }
        Level level = (Level) CraftWorldProxy.INSTANCE.getWorld(world);
        BlockPos pos = new BlockPos(x, y, z);
        BlockState state = BaseFireBlock.getState(level, pos);
        if (state.canSurvive(level, pos)) {
            return BlockStateUtils.fromBlockData(state);
        }
        if (ownsArea(world, x, z, 22) && BaseFireBlock.canBePlacedAt(level, pos, (Direction) facing)) {
            return BlockStateUtils.fromBlockData(state);
        }
        return null;
    }

    @Override
    public AutoCloseable installMolotovHit(Consumer<org.bukkit.entity.Projectile> onHit) {
        Class<?> snowballClass = EntityClassResolver.snowball();
        ClassLoader serverLoader = snowballClass.getClassLoader();
        int slot = NativeHookInstaller.allocateSlot(serverLoader, KEY_MOLOTOV_HIT);
        Object[] binding = new Object[]{new NamespacedKey("kaleidoscope_tavern", "molotov_projectile"), onHit};
        NativeHookInstaller.bindSlot(serverLoader, slot, binding);
        NativeHookInstaller.setSlotActive(serverLoader, slot, false);
        Instrumentation instrumentation = NativeHookInstaller.instrumentation();
        AtomicReference<Throwable> failure = new AtomicReference<>();
        AtomicBoolean transformed = new AtomicBoolean();
        ResettableClassFileTransformer transformer = new AgentBuilder.Default()
                .disableClassFormatChanges()
                .with(AgentBuilder.RedefinitionStrategy.RETRANSFORMATION)
                .with(new AgentBuilder.Listener.Adapter() {
                    @Override
                    public void onError(String type, ClassLoader loader, JavaModule module, boolean loaded, Throwable error) {
                        failure.compareAndSet(null, error);
                    }

                    @Override
                    public void onTransformation(TypeDescription type, ClassLoader loader, JavaModule module,
                                                 boolean loaded, DynamicType dynamic) {
                        transformed.set(true);
                    }
                })
                .type(named(snowballClass.getName()))
                .transform((builder, type, loader, module, domain) -> builder
                        .visit(Advice.withCustomMapping().bind(HookSlot.class, slot).to(MolotovDamageAdvice.class)
                                .on(named("onHitEntity").and(takesArguments(1))))
                        .visit(Advice.withCustomMapping().bind(HookSlot.class, slot).to(MolotovHitAdvice.class)
                                .on(named("onHit").and(takesArguments(1)))))
                .installOn(instrumentation);
        if (failure.get() != null || !transformed.get()) {
            transformer.reset(instrumentation, AgentBuilder.RedefinitionStrategy.RETRANSFORMATION);
            NativeHookInstaller.unbindSlot(serverLoader, slot, binding);
            throw new IllegalStateException("Native molotov hit advice failed", failure.get());
        }
        this.molotovServerLoader = serverLoader;
        this.molotovSlot = slot;
        this.molotovInstalled = true;
        return () -> {
            this.molotovInstalled = false;
            NativeHookInstaller.unbindSlot(serverLoader, slot, binding);
            if (!transformer.reset(instrumentation, AgentBuilder.RedefinitionStrategy.RETRANSFORMATION)) {
                throw new IllegalStateException("Could not restore native snowball hit methods");
            }
        };
    }

    @Override
    public void setMolotovActive(boolean active) {
        ClassLoader loader = this.molotovServerLoader;
        int slot = this.molotovSlot;
        if (this.molotovInstalled && loader != null && slot >= 0) {
            NativeHookInstaller.setSlotActive(loader, slot, active);
        }
    }

    private static BlockPos blockPos(Location location) {
        return new BlockPos(location.getBlockX(), location.getBlockY(), location.getBlockZ());
    }

    private static boolean ownedLocation(Location location) {
        return location.getBlockY() >= location.getWorld().getMinHeight()
                && location.getBlockY() < location.getWorld().getMaxHeight()
                && location.getWorld().isChunkLoaded(location.getBlockX() >> 4, location.getBlockZ() >> 4)
                && Bukkit.isOwnedByCurrentRegion(location);
    }

    private static boolean insideWater(Block block, BlockState state, Level level, BlockPos position, ServerPlayer player, boolean sneaking) {
        boolean replace = state.canBeReplaced(Fluids.WATER);
        boolean accepts = block instanceof LiquidBlockContainer container && WaterNative.canPlaceLiquid(container, player, level, position, state, Fluids.WATER);
        return state.isAir() || (!sneaking && (replace || accepts));
    }

    @Override
    public boolean permittedWater(Player player, Location location) {
        if (!Bukkit.isOwnedByCurrentRegion(player) || !ownedLocation(location)) {
            return false;
        }
        Level level = (Level) BukkitAdaptor.adapt(location.getWorld()).minecraftWorld();
        BlockPos position = blockPos(location);
        return WaterNative.mayInteract(level, (net.minecraft.world.entity.Entity) BukkitAdaptor.adapt(player).minecraftEntity(), position)
                && level.getWorldBorder().isWithinBounds(position);
    }

    @Override
    public InteractionResult interactWater(Player player, EquipmentSlot hand, Location anchor, BlockFace face, BooleanSupplier valid) {
        org.bukkit.inventory.ItemStack held = player.getInventory().getItem(hand);
        boolean filling = held.getType() == Material.BUCKET;
        if ((!filling && held.getType() != Material.WATER_BUCKET) || player.hasCooldown(held.getType())) {
            return InteractionResult.FAIL;
        }
        Location adjacent = anchor.clone().add(face.getModX(), face.getModY(), face.getModZ());
        if (!permittedWater(player, anchor) || !ownedLocation(adjacent)) {
            return InteractionResult.FAIL;
        }
        Level level = (Level) BukkitAdaptor.adapt(anchor.getWorld()).minecraftWorld();
        ServerPlayer actor = (ServerPlayer) BukkitAdaptor.adapt(player).minecraftEntity();
        BlockPos root = blockPos(anchor);
        Direction direction = (Direction) DirectionUtils.toNMSDirection(net.momirealms.craftengine.core.util.Direction.valueOf(face.name()));
        if (!WaterNative.mayInteract(level, actor, root) || !actor.mayUseItemAt(blockPos(adjacent), direction, (ItemStack) ItemCompat.unwrap(held))) {
            return InteractionResult.FAIL;
        }
        Location target = anchor;
        BlockPos position = root;
        BlockState state = level.getBlockState(root);
        Block block = state.getBlock();
        if (filling) {
            if (!(block instanceof BucketPickup) || !state.getFluidState().isSource()) {
                return InteractionResult.FAIL;
            }
        } else if (!insideWater(block, state, level, position, actor, player.isSneaking())) {
            target = adjacent;
            position = blockPos(target);
            state = level.getBlockState(position);
            block = state.getBlock();
            if (!insideWater(block, state, level, position, actor, false)) {
                return InteractionResult.FAIL;
            }
        }
        if (!BukkitCraftEngine.instance().antiGriefProvider().test(player, filling ? Flag.INTERACT : Flag.PLACE, target)) {
            return InteractionResult.FAIL;
        }
        if (!level.getWorldBorder().isWithinBounds(position)) {
            return InteractionResult.FAIL;
        }
        org.bukkit.inventory.ItemStack before = held.clone();
        PlayerBucketEvent event = filling
                ? new PlayerBucketFillEvent(player, target.getBlock(), anchor.getBlock(), face, Material.BUCKET,
                new org.bukkit.inventory.ItemStack(Material.WATER_BUCKET), hand)
                : new PlayerBucketEmptyEvent(player, target.getBlock(), anchor.getBlock(), face, Material.WATER_BUCKET,
                new org.bukkit.inventory.ItemStack(Material.BUCKET), hand);
        Bukkit.getPluginManager().callEvent(event);
        if (event.isCancelled() || !valid.getAsBoolean() || !Bukkit.isOwnedByCurrentRegion(player) || !ownedLocation(target)
                || level.getBlockState(position) != state || !before.equals(player.getInventory().getItem(hand))) {
            return InteractionResult.FAIL;
        }
        held = player.getInventory().getItem(hand);
        org.bukkit.inventory.ItemStack output = event.getItemStack() == null
                ? org.bukkit.inventory.ItemStack.empty()
                : event.getItemStack().clone();
        ItemStack outputNative = (ItemStack) ItemCompat.unwrap(output);
        ItemStack nativeHeld = (ItemStack) ItemCompat.unwrap(held);
        ItemStack taken = null;
        boolean evaporates = !filling && EnvironmentCompat.waterEvaporates(target.getWorld(), target);
        if (filling) {
            taken = WaterNative.pickupBlock((BucketPickup) block, actor, level, position, state);
            if (taken.isEmpty()) {
                return InteractionResult.FAIL;
            }
        } else if (!evaporates) {
            if (block instanceof LiquidBlockContainer container) {
                container.placeLiquid(level, position, state, WATER_STATE);
            } else {
                if (state.canBeReplaced(Fluids.WATER) && !state.liquid()) {
                    level.destroyBlock(position, true);
                }
                if (!level.setBlock(position, WATER_BLOCK, UpdateFlags.UPDATE_ALL_IMMEDIATE) && !state.getFluidState().isSource()) {
                    return InteractionResult.FAIL;
                }
            }
        }
        if (evaporates) {
            ThreadLocalRandom random = ThreadLocalRandom.current();
            target.getWorld().playSound(target, Sound.BLOCK_FIRE_EXTINGUISH, SoundCategory.BLOCKS,
                    .5f, 2.6f + (random.nextFloat() - random.nextFloat()) * .8f);
            for (int i = 0; i < 8; i++) {
                player.spawnParticle(Particle.LARGE_SMOKE,
                        target.clone().add(random.nextDouble(), random.nextDouble(), random.nextDouble()), 1, 0, 0, 0, 0);
            }
        } else {
            target.getWorld().playSound(filling ? player.getLocation() : target.clone().add(.5, .5, .5),
                    filling ? Sound.ITEM_BUCKET_FILL : Sound.ITEM_BUCKET_EMPTY,
                    filling ? SoundCategory.PLAYERS : SoundCategory.BLOCKS, 1, 1);
            target.getWorld().sendGameEvent(player, filling ? GameEvent.FLUID_PICKUP : GameEvent.FLUID_PLACE,
                    target.clone().add(.5, .5, .5).toVector());
        }
        try {
            if (!filling) {
                CriteriaNative.PLACED_TRIGGER.invoke(CriteriaNative.PLACED_BLOCK, actor, root, nativeHeld);
            }
        } catch (Throwable error) {
            if (error instanceof Error err) {
                throw err;
            }
            throw new IllegalStateException("Cannot trigger PLACED_BLOCK advancement", error);
        }
        player.incrementStatistic(Statistic.USE_ITEM, before.getType());
        boolean keepDefaultCreativeBucket = !filling && player.getGameMode() == GameMode.CREATIVE
                && output.equals(new org.bukkit.inventory.ItemStack(Material.BUCKET));
        ItemStack returned = keepDefaultCreativeBucket ? nativeHeld : ItemUtils.createFilledResult(nativeHeld, actor, outputNative);
        try {
            if (filling) {
                CriteriaNative.FILLED_TRIGGER.invoke(CriteriaNative.FILLED_BUCKET, actor, taken);
            }
        } catch (Throwable error) {
            if (error instanceof Error err) {
                throw err;
            }
            throw new IllegalStateException("Cannot trigger FILLED_BUCKET advancement", error);
        }
        player.getInventory().setItem(hand, ItemCompat.asCraftMirror(returned));
        return InteractionResult.SUCCESS_AND_CANCEL;
    }

    private static final class GameModeFrame implements AutoCloseable {
        final ServerPlayerGameMode mode;
        final boolean interactResult, firedInteract;
        final BlockPos interactPosition;
        final InteractionHand interactHand;
        final ItemStack interactItemStack;

        GameModeFrame(ServerPlayerGameMode mode) {
            this.mode = mode;
            this.interactResult = mode.interactResult;
            this.firedInteract = mode.firedInteract;
            this.interactPosition = mode.interactPosition;
            this.interactHand = mode.interactHand;
            this.interactItemStack = mode.interactItemStack;
        }

        @Override
        public void close() {
            this.mode.interactResult = this.interactResult;
            this.mode.firedInteract = this.firedInteract;
            this.mode.interactPosition = this.interactPosition;
            this.mode.interactHand = this.interactHand;
            this.mode.interactItemStack = this.interactItemStack;
        }
    }

    @Override
    public InteractionResult interactBlock(InteractEntityContext context, Location anchor, BooleanSupplier valid) {
        if (context.getPlayer() == null) {
            return InteractionResult.FAIL;
        }
        var viewer = context.getPlayer();
        Player player = (Player) viewer.platformPlayer();
        var face = context.getClickedFace();
        if (player.isHandRaised() || BukkitItemUtils.isDebugStick(context.getItem())) {
            return InteractionResult.FAIL;
        }
        Location adjacent = anchor.clone().add(face.stepX(), face.stepY(), face.stepZ());
        World world = anchor.getWorld();
        var center = new net.momirealms.craftengine.core.world.Vec3d(anchor.getBlockX() + .5, anchor.getBlockY() + .5, anchor.getBlockZ() + .5);
        if (player.getWorld() != world || !permittedWater(player, anchor)
                || adjacent.getBlockY() < world.getMinHeight() || adjacent.getBlockY() >= world.getMaxHeight()
                || !viewer.canInteractPoint(center, 1)
                || !world.isChunkLoaded(adjacent.getBlockX() >> 4, adjacent.getBlockZ() >> 4)
                || !Bukkit.isOwnedByCurrentRegion(adjacent) || !valid.getAsBoolean()) {
            return InteractionResult.FAIL;
        }
        var at = context.getClickLocation();
        BlockPos position = new BlockPos(anchor.getBlockX(), anchor.getBlockY(), anchor.getBlockZ());
        BlockHitResult hit = new BlockHitResult(new Vec3(at.x, at.y, at.z), (Direction) DirectionUtils.toNMSDirection(face), position, false);
        ServerPlayer actor = (ServerPlayer) BukkitAdaptor.adapt(player).minecraftEntity();
        Level level = (Level) BukkitAdaptor.adapt(world).minecraftWorld();
        InteractionHand hand = context.getHand() == net.momirealms.craftengine.core.entity.player.InteractionHand.MAIN_HAND
                ? InteractionHand.MAIN_HAND
                : InteractionHand.OFF_HAND;
        BooleanSupplier stillValid = () -> player.getWorld() == world
                && Bukkit.isOwnedByCurrentRegion(player)
                && Bukkit.isOwnedByCurrentRegion(anchor)
                && viewer.canInteractPoint(center, 1)
                && !player.isHandRaised()
                && valid.getAsBoolean();
        if (!stillValid.getAsBoolean() || viewer.hasInteractionInThisTick()) {
            return InteractionResult.FAIL;
        }
        ServerPlayerGameMode mode = actor.gameMode;
        try (GameModeFrame ignored = new GameModeFrame(mode)) {
            mode.interactResult = false;
            mode.firedInteract = false;
            ItemStack held = actor.getItemInHand(hand);
            Object result = mode.useItemOn(actor, level, held, hand, hit);
            if (mode.interactResult || InteractionNative.isFail(result)) {
                return InteractionResult.FAIL;
            }
            if (InteractionNative.consumesAction(result) || viewer.hasInteractionInThisTick()) {
                return InteractionResult.SUCCESS_AND_CANCEL;
            }
            if (!stillValid.getAsBoolean()) {
                return InteractionResult.FAIL;
            }
            held = actor.getItemInHand(hand);
            if (!held.isEmpty()) {
                result = mode.useItem(actor, level, held, hand);
                if (InteractionNative.isFail(result)) {
                    return InteractionResult.FAIL;
                }
                if (InteractionNative.consumesAction(result) || viewer.hasInteractionInThisTick()) {
                    return InteractionResult.SUCCESS_AND_CANCEL;
                }
            }
            return InteractionResult.PASS;
        }
    }

    @Override
    public LightMiningPacketHandle createLightMiningPackets() {
        return new LightMiningPacketsImpl();
    }

    @Override
    public AutoCloseable installNpcDrinks(
            BiFunction<org.bukkit.entity.LivingEntity, Object, Function<Throwable, org.bukkit.inventory.ItemStack>> onFinish,
            BiPredicate<org.bukkit.entity.LivingEntity, Object> onPortion,
            Supplier<BiConsumer<Player, Object>> onShakerTick) {
        ClassLoader serverLoader = ItemStack.class.getClassLoader();
        int beginSlot = NativeHookInstaller.allocateSlot(serverLoader, KEY_NPC_BEGIN);
        int preserveSlot = NativeHookInstaller.allocateSlot(serverLoader, KEY_NPC_PRESERVE);
        int tickSlot = NativeHookInstaller.allocateSlot(serverLoader, KEY_SHAKER_TICK);
        BiFunction<org.bukkit.entity.LivingEntity, Object, Function<Throwable, Object>> wrappedBegin = (actor, nativeStack) -> {
            Function<Throwable, org.bukkit.inventory.ItemStack> end = onFinish.apply(actor, nativeStack);
            if (end == null) {
                return null;
            }
            return failure -> {
                org.bukkit.inventory.ItemStack replacement = end.apply(failure);
                return replacement == null ? null : ItemCompat.asNMSCopy(replacement);
            };
        };
        BiConsumer<Player, Object> wrappedShakerTick = (player, nativeStack) -> {
            BiConsumer<Player, Object> active = onShakerTick == null ? null : onShakerTick.get();
            if (active != null) {
                active.accept(player, nativeStack);
            }
        };
        NativeHookInstaller.bindSlot(serverLoader, beginSlot, wrappedBegin);
        NativeHookInstaller.bindSlot(serverLoader, preserveSlot, onPortion);
        NativeHookInstaller.bindSlot(serverLoader, tickSlot, wrappedShakerTick);
        NativeHookInstaller.setSlotActive(serverLoader, tickSlot, false);
        Instrumentation instrumentation = NativeHookInstaller.instrumentation();
        AtomicReference<Throwable> failure = new AtomicReference<>();
        AtomicInteger applied = new AtomicInteger();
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
                        if ("net.minecraft.world.item.ItemStack".equals(type.getName())) {
                            applied.incrementAndGet();
                        }
                    }
                })
                .type(named("net.minecraft.world.item.ItemStack"))
                .transform((builder, type, loader, module, domain) -> builder
                        .visit(Advice.withCustomMapping().bind(HookSlot.class, beginSlot).to(NpcFinishAdvice.class)
                                .on(named("finishUsingItem").and(takesArguments(2))))
                        .visit(Advice.withCustomMapping().bind(HookSlot.class, preserveSlot).to(NpcPortionAdvice.class)
                                .on(named("consume").and(takesArguments(2))
                                        .and(takesArgument(0, int.class))
                                        .and(takesArgument(1, named("net.minecraft.world.entity.LivingEntity")))))
                        .visit(Advice.withCustomMapping().bind(HookSlot.class, tickSlot).to(ShakerTickAdvice.class)
                                .on(named("onUseTick").and(takesArguments(3)))))
                .installOn(instrumentation);
        if (failure.get() != null || applied.get() != 1) {
            transformer.reset(instrumentation, AgentBuilder.RedefinitionStrategy.RETRANSFORMATION);
            NativeHookInstaller.unbindSlot(serverLoader, beginSlot, wrappedBegin);
            NativeHookInstaller.unbindSlot(serverLoader, preserveSlot, onPortion);
            NativeHookInstaller.unbindSlot(serverLoader, tickSlot, wrappedShakerTick);
            throw new IllegalStateException("NPC drink advice not fully installed", failure.get());
        }
        this.npcServerLoader = serverLoader;
        this.shakerTickSlot = tickSlot;
        this.npcInstalled = true;
        return () -> {
            this.npcInstalled = false;
            NativeHookInstaller.unbindSlot(serverLoader, beginSlot, wrappedBegin);
            NativeHookInstaller.unbindSlot(serverLoader, preserveSlot, onPortion);
            NativeHookInstaller.unbindSlot(serverLoader, tickSlot, wrappedShakerTick);
            if (!transformer.reset(instrumentation, AgentBuilder.RedefinitionStrategy.RETRANSFORMATION)) {
                throw new IllegalStateException("NPC drink advice reset rejected");
            }
        };
    }

    @Override
    public void setShakerTickActive(boolean active) {
        ClassLoader loader = this.npcServerLoader;
        int slot = this.shakerTickSlot;
        if (this.npcInstalled && loader != null && slot >= 0) {
            NativeHookInstaller.setSlotActive(loader, slot, active);
        }
    }

    @Override
    public int activeHand(org.bukkit.entity.LivingEntity actor, Object nmsStack) {
        LivingEntity raw = (LivingEntity) BukkitAdaptor.adapt(actor).minecraftEntity();
        if (raw.getItemInHand(InteractionHand.MAIN_HAND) == nmsStack) {
            return 1;
        }
        if (raw.getItemInHand(InteractionHand.OFF_HAND) == nmsStack) {
            return 2;
        }
        return 0;
    }

    @Override
    public Object handStack(org.bukkit.entity.LivingEntity actor, int hand) {
        LivingEntity raw = (LivingEntity) BukkitAdaptor.adapt(actor).minecraftEntity();
        if (hand == 1) {
            return raw.getItemInHand(InteractionHand.MAIN_HAND);
        }
        if (hand == 2) {
            return raw.getItemInHand(InteractionHand.OFF_HAND);
        }
        return null;
    }

    @Override
    public boolean isConsumeCallerPortion() {
        return StackWalker.getInstance().walk(frames -> {
            var iterator = frames.iterator();
            while (iterator.hasNext()) {
                var frame = iterator.next();
                if ("net.minecraft.world.item.ItemStack".equals(frame.getClassName())
                        && "consume".equals(frame.getMethodName())) {
                    if (!iterator.hasNext()) {
                        return false;
                    }
                    var caller = iterator.next();
                    if (VersionHelper.isOrAbove1_21_2) {
                        return "net.minecraft.world.item.component.Consumable".equals(caller.getClassName())
                                && "onConsume".equals(caller.getMethodName());
                    }
                    String cls = caller.getClassName();
                    return "finishUsingItem".equals(caller.getMethodName())
                            && ("net.minecraft.world.item.Item".equals(cls)
                            || "net.minecraft.world.item.PotionItem".equals(cls)
                            || "net.minecraft.world.item.HoneyBottleItem".equals(cls));
                }
            }
            return false;
        });
    }

    @Override
    public net.kyori.adventure.text.Component noShadow(net.kyori.adventure.text.Component component) {
        if (!VersionHelper.isOrAbove1_21_4) {
            return component;
        }
        return ShadowSupport.clear(component);
    }

    @Override
    public void spawnEffectParticle(World world, Location location, int count,
                                    double dx, double dy, double dz, double extra, org.bukkit.Color color, float power) {
        if (Particle.EFFECT.getDataType() == Void.class) {
            world.spawnParticle(Particle.EFFECT, location, count, dx, dy, dz, extra);
        } else {
            SpellSupport.spawn(world, location, count, dx, dy, dz, extra, color, power);
        }
    }

    private static final class ShadowSupport {
        static net.kyori.adventure.text.Component clear(net.kyori.adventure.text.Component component) {
            return component.shadowColor(net.kyori.adventure.text.format.ShadowColor.none());
        }
    }

    private static final class SpellSupport {
        static void spawn(World world, Location location, int count,
                          double dx, double dy, double dz, double extra, org.bukkit.Color color, float power) {
            world.spawnParticle(Particle.EFFECT, location, count, dx, dy, dz, extra, new Particle.Spell(color, power));
        }
    }

    private static final class LightMiningPacketsImpl implements LightMiningPacketHandle {
        private final int rawBlock, rawSection, rawChunk, rawForget, rawSpawn, rawRemove, rawRespawn, rawConfiguration;
        private final Packet<?> delimiter;
        private final MethodHandle sectionPos, positions, states;
        private final MethodHandle chunkPacketX, chunkPacketZ;
        private final MethodHandle chunkPosX, chunkPosZ;

        LightMiningPacketsImpl() {
            try {
                Map<String, Integer> ids = clientIds();
                this.rawBlock = id(ids, "block_update");
                this.rawSection = id(ids, "section_blocks_update");
                this.rawChunk = id(ids, "level_chunk_with_light");
                this.rawForget = id(ids, "forget_level_chunk");
                this.rawSpawn = id(ids, "add_entity");
                this.rawRemove = id(ids, "remove_entities");
                this.rawRespawn = id(ids, "respawn");
                this.rawConfiguration = id(ids, "start_configuration");
                this.delimiter = bundleDelimiter();
                MethodHandles.Lookup lookup = MethodHandles.lookup();
                this.sectionPos = fieldGetter(lookup, ClientboundSectionBlocksUpdatePacket.class, "sectionPos");
                this.positions = fieldGetter(lookup, ClientboundSectionBlocksUpdatePacket.class, "positions");
                this.states = fieldGetter(lookup, ClientboundSectionBlocksUpdatePacket.class, "states");

                MethodHandles.Lookup pub = MethodHandles.publicLookup();
                this.chunkPacketX = resolveIntGetter(pub, ClientboundLevelChunkWithLightPacket.class, "x", "getX");
                this.chunkPacketZ = resolveIntGetter(pub, ClientboundLevelChunkWithLightPacket.class, "z", "getZ");
                this.chunkPosX = resolveChunkPosCoord(pub, "x");
                this.chunkPosZ = resolveChunkPosCoord(pub, "z");
            } catch (ReflectiveOperationException error) {
                throw new IllegalStateException("Native lamp mining packet API changed", error);
            }
        }

        private static MethodHandle resolveIntGetter(MethodHandles.Lookup lookup, Class<?> owner, String modern, String legacy)
                throws ReflectiveOperationException {
            try {
                return lookup.unreflect(owner.getMethod(modern));
            } catch (NoSuchMethodException fallback) {
                return lookup.unreflect(owner.getMethod(legacy));
            }
        }

        private static MethodHandle resolveChunkPosCoord(MethodHandles.Lookup lookup, String name)
                throws ReflectiveOperationException {
            try {
                return lookup.unreflect(ChunkPos.class.getMethod(name));
            } catch (NoSuchMethodException fallback) {
                return lookup.unreflectGetter(ChunkPos.class.getField(name));
            }
        }

        private static int id(Map<String, Integer> ids, String name) {
            Integer result = ids.get("minecraft:" + name);
            if (result == null) {
                throw new IllegalStateException("Missing native play packet " + name);
            }
            return result;
        }

        private static Packet<?> bundleDelimiter() {
            try {
                Object template = GameProtocols.class.getField("CLIENTBOUND_TEMPLATE").get(null);
                Method bind = template.getClass().getMethod("bind", Function.class);
                bind.setAccessible(true);
                ProtocolInfo<?> protocol = (ProtocolInfo<?>) bind.invoke(
                        template, RegistryFriendlyByteBuf.decorator(RegistryAccess.EMPTY));
                List<Packet<?>> output = new ArrayList<>();
                protocol.bundlerInfo().unbundlePacket(new ClientboundBundlePacket(List.of()), output::add);
                if (output.size() != 2 || output.getFirst() != output.getLast() || !(output.getFirst() instanceof BundleDelimiterPacket<?>)) {
                    throw new IllegalStateException("Cannot resolve canonical play bundle delimiter");
                }
                return output.getFirst();
            } catch (ReflectiveOperationException error) {
                throw new IllegalStateException("Cannot bind GameProtocols.CLIENTBOUND_TEMPLATE", error);
            }
        }

        private static Map<String, Integer> clientIds() {
            try {
                Map<String, Integer> result = new HashMap<>();
                Object template = GameProtocols.class.getField("CLIENTBOUND_TEMPLATE").get(null);
                Object target = template;
                try {
                    Method details = template.getClass().getMethod("details");
                    details.setAccessible(true);
                    target = details.invoke(template);
                } catch (NoSuchMethodException legacyBefore1215) {
                    // MC 1.21.1-1.21.4 exposes listPackets directly on ProtocolInfo.Unbound
                }
                Method listPackets = null;
                for (Method candidate : target.getClass().getMethods()) {
                    if ("listPackets".equals(candidate.getName()) && candidate.getParameterCount() == 1) {
                        listPackets = candidate;
                        break;
                    }
                }
                if (listPackets == null) {
                    throw new NoSuchMethodException("listPackets on " + target.getClass().getName());
                }
                listPackets.setAccessible(true);
                Class<?> visitorType = listPackets.getParameterTypes()[0];
                Object visitor = Proxy.newProxyInstance(
                        visitorType.getClassLoader(),
                        new Class<?>[]{visitorType},
                        (proxy, method, args) -> {
                            if (args != null && args.length == 2) {
                                Method idMethod = args[0].getClass().getMethod("id");
                                idMethod.setAccessible(true);
                                Object id = idMethod.invoke(args[0]);
                                result.put(id.toString(), (Integer) args[1]);
                            }
                            return null;
                        });
                listPackets.invoke(target, visitor);
                return Map.copyOf(result);
            } catch (ReflectiveOperationException error) {
                throw new IllegalStateException("Cannot read GameProtocols clientbound packet IDs", error);
            }
        }

        private static MethodHandle fieldGetter(MethodHandles.Lookup lookup, Class<?> type, String name) throws ReflectiveOperationException {
            Field field = type.getDeclaredField(name);
            field.setAccessible(true);
            return lookup.unreflectGetter(field).asType(MethodType.methodType(Object.class, Object.class));
        }

        @Override public boolean isRespawnOrConfiguration(Object packet) {
            return packet instanceof ClientboundRespawnPacket || packet instanceof ClientboundStartConfigurationPacket;
        }

        @Override public boolean isForgotten(Object packet) { return packet instanceof ClientboundForgetLevelChunkPacket; }

        @Override public boolean isRemoved(Object packet) { return packet instanceof ClientboundRemoveEntitiesPacket; }

        @Override public boolean isSpawn(Object packet) { return packet instanceof ClientboundAddEntityPacket; }

        @Override public boolean isBlockUpdate(Object packet) { return packet instanceof ClientboundBlockUpdatePacket; }

        @Override public boolean isSectionUpdate(Object packet) { return packet instanceof ClientboundSectionBlocksUpdatePacket; }

        @Override public Object update(Object pos, Object state) {
            return new ClientboundBlockUpdatePacket((BlockPos) pos, (BlockState) state);
        }

        @Override public Object lighting(Location point) {
            return new ClientboundLightUpdatePacket(
                    new ChunkPos(point.getBlockX() >> 4, point.getBlockZ() >> 4),
                    ((Level) BukkitAdaptor.adapt(point.getWorld()).minecraftWorld()).getLightEngine(), null, null);
        }

        @Override public Object position(Object packet) { return ((ClientboundBlockUpdatePacket) packet).getPos(); }

        @Override public Object state(Object packet) { return ((ClientboundBlockUpdatePacket) packet).getBlockState(); }

        @Override public int spawnId(Object packet) { return ((ClientboundAddEntityPacket) packet).getId(); }

        @Override public boolean removes(Object packet, int id) {
            return ClientboundRemoveEntitiesPacketProxy.INSTANCE.getEntityIds(packet).contains(id);
        }

        @Override public boolean sameChunk(Object packet, net.momirealms.craftengine.core.world.BlockPos point) {
            try {
                if (packet instanceof ClientboundLevelChunkWithLightPacket chunkPacket) {
                    int cx = (int) this.chunkPacketX.invoke(chunkPacket);
                    int cz = (int) this.chunkPacketZ.invoke(chunkPacket);
                    return cx == (point.x() >> 4) && cz == (point.z() >> 4);
                }
                if (packet instanceof ClientboundForgetLevelChunkPacket forgetPacket) {
                    ChunkPos at = forgetPacket.pos();
                    int cx = (int) this.chunkPosX.invoke(at);
                    int cz = (int) this.chunkPosZ.invoke(at);
                    return cx == (point.x() >> 4) && cz == (point.z() >> 4);
                }
                return false;
            } catch (Throwable error) {
                throw failure(error);
            }
        }

        @Override public void emit(Object packet, Consumer<Object> sink) {
            if (packet instanceof BundlePacket<?>) {
                sink.accept(this.delimiter);
                flat(packet, sink);
                sink.accept(this.delimiter);
            } else {
                sink.accept(packet);
            }
        }

        private void flat(Object packet, Consumer<Object> sink) {
            if (packet instanceof BundlePacket<?> bundled) {
                for (Object part : bundled.subPackets()) {
                    flat(part, sink);
                }
            } else {
                sink.accept(packet);
            }
        }

        @Override public LightMiningPackets.Raw raw(ByteBuf packet, net.momirealms.craftengine.core.world.BlockPos point, int expected, Furniture furniture) {
            if (!packet.isReadable()) return LightMiningPackets.Raw.PASS;
            FriendlyByteBuf reader = new FriendlyByteBuf(packet.duplicate());
            int type = reader.readVarInt();
            if (type == this.rawRespawn || type == this.rawConfiguration) return LightMiningPackets.Raw.LEAVE;
            if (type == this.rawBlock) {
                var at = reader.readBlockPos();
                int state = reader.readVarInt();
                return point.equals(at) ? (state == expected ? LightMiningPackets.Raw.REPLACE : LightMiningPackets.Raw.RESTORE) : LightMiningPackets.Raw.PASS;
            }
            if (type == this.rawSpawn) {
                return furniture.hitboxByEntityId(reader.readVarInt()) != null ? LightMiningPackets.Raw.HIDE : LightMiningPackets.Raw.PASS;
            }
            if (type == this.rawRemove) {
                int count = reader.readVarInt();
                if (count < 0 || count > reader.readableBytes()) throw new IllegalArgumentException("Invalid entity removal count");
                for (int i = 0; i < count; i++) {
                    if (reader.readVarInt() == furniture.metaDataEntityId) return LightMiningPackets.Raw.REMOVED;
                }
                return LightMiningPackets.Raw.PASS;
            }
            if (type == this.rawChunk) {
                return reader.readInt() == (point.x() >> 4) && reader.readInt() == (point.z() >> 4)
                        ? LightMiningPackets.Raw.RESTORE : LightMiningPackets.Raw.PASS;
            }
            if (type == this.rawForget) {
                return reader.readLong() == (((long) (point.x() >> 4) & 0xffffffffL) | (((long) (point.z() >> 4) & 0xffffffffL) << 32))
                        ? LightMiningPackets.Raw.LEAVE : LightMiningPackets.Raw.PASS;
            }
            if (type == this.rawSection) {
                if (reader.readLong() != sectionAt(point)) return LightMiningPackets.Raw.PASS;
                int count = reader.readVarInt();
                if (count < 0 || count > reader.readableBytes()) throw new IllegalArgumentException("Invalid section update count");
                int local = localAt(point);
                for (int i = 0; i < count; i++) {
                    long entry = reader.readVarLong();
                    if ((entry & 0xfff) == local) {
                        return (entry >>> 12) == expected ? LightMiningPackets.Raw.APPEND : LightMiningPackets.Raw.RESTORE;
                    }
                }
            }
            return LightMiningPackets.Raw.PASS;
        }

        private static long sectionAt(net.momirealms.craftengine.core.world.BlockPos point) {
            return (((long) (point.x() >> 4) & 0x3fffffL) << 42)
                    | (((long) (point.z() >> 4) & 0x3fffffL) << 20)
                    | ((long) (point.y() >> 4) & 0xfffffL);
        }

        private static int localAt(net.momirealms.craftengine.core.world.BlockPos point) {
            return ((point.x() & 15) << 8) | ((point.z() & 15) << 4) | (point.y() & 15);
        }

        @Override public Object sectionState(Object packet, net.momirealms.craftengine.core.world.BlockPos point) {
            try {
                long expected = sectionAt(point);
                SectionPos section = (SectionPos) (Object) this.sectionPos.invokeExact(packet);
                if (section.asLong() != expected) return null;
                short[] at = (short[]) (Object) this.positions.invokeExact(packet);
                BlockState[] values = (BlockState[]) (Object) this.states.invokeExact(packet);
                int local = localAt(point);
                for (int i = 0; i < at.length; i++) {
                    if ((at[i] & 0xfff) == local) return values[i];
                }
                return null;
            } catch (Throwable error) {
                throw failure(error);
            }
        }

        private static RuntimeException failure(Throwable error) {
            return error instanceof RuntimeException value
                    ? value
                    : new IllegalStateException("Cannot inspect lamp mining packet", error);
        }
    }

    public static final class MolotovDamageAdvice {
        @Advice.OnMethodEnter(skipOn = Advice.OnNonDefaultValue.class)
        public static boolean enter(@Advice.This Object entity, @HookSlot int slot) {
            if ((NativeHookRegistry.activeMask & (1L << slot)) == 0L) {
                return false;
            }
            Object raw = NativeHookRegistry.getSlot(slot);
            if (!(raw instanceof Object[] binding) || binding.length < 1 || !(binding[0] instanceof NamespacedKey key)) {
                return false;
            }
            Entity bukkit = ((net.minecraft.world.entity.Entity) entity).getBukkitEntity();
            return bukkit instanceof org.bukkit.entity.Projectile projectile
                    && !projectile.getPersistentDataContainer().isEmpty()
                    && projectile.getPersistentDataContainer().has(key, PersistentDataType.BYTE);
        }
    }

    public static final class MolotovHitAdvice {
        @Advice.OnMethodExit
        @SuppressWarnings("unchecked")
        public static void exit(@Advice.This Object entity, @HookSlot int slot) {
            if ((NativeHookRegistry.activeMask & (1L << slot)) == 0L) {
                return;
            }
            try {
                Object raw = NativeHookRegistry.getSlot(slot);
                if (!(raw instanceof Object[] binding) || binding.length < 2
                        || !(binding[0] instanceof NamespacedKey key)
                        || !(binding[1] instanceof Consumer<?> handler)) {
                    return;
                }
                Entity bukkit = ((net.minecraft.world.entity.Entity) entity).getBukkitEntity();
                if (!(bukkit instanceof org.bukkit.entity.Projectile projectile)
                        || projectile.getPersistentDataContainer().isEmpty()
                        || !projectile.getPersistentDataContainer().has(key, PersistentDataType.BYTE)) {
                    return;
                }
                ((Consumer<org.bukkit.entity.Projectile>) handler).accept(projectile);
            } catch (Throwable error) {
                Bukkit.getLogger().log(java.util.logging.Level.SEVERE, "Native molotov hit callback failed", error);
            }
        }
    }

    public static final class NpcFinishAdvice {
        @Advice.OnMethodEnter
        @SuppressWarnings({"rawtypes", "unchecked"})
        public static Function enter(@Advice.This Object stack,
                                     @Advice.Argument(1) Object nativeActor,
                                     @HookSlot int slot) {
            if ((NativeHookRegistry.activeMask & (1L << slot)) == 0L || nativeActor == null
                    || nativeActor instanceof net.minecraft.world.entity.player.Player) {
                return null;
            }
            Entity value = ((net.minecraft.world.entity.Entity) nativeActor).getBukkitEntity();
            if (!(value instanceof org.bukkit.entity.LivingEntity actor)) {
                return null;
            }
            Object callback = NativeHookRegistry.getSlot(slot);
            if (!(callback instanceof BiFunction begin)) {
                return null;
            }
            return (Function) begin.apply(actor, stack);
        }

        @Advice.OnMethodExit(onThrowable = Throwable.class)
        @SuppressWarnings({"rawtypes", "unchecked"})
        public static void exit(@Advice.Enter Function end,
                                @Advice.Thrown Throwable failure,
                                @Advice.Return(readOnly = false, typing = Assigner.Typing.DYNAMIC) Object result) {
            if (end == null) {
                return;
            }
            Object replacement = end.apply(failure);
            if (failure == null && replacement != null) {
                result = replacement;
            }
        }
    }

    public static final class NpcPortionAdvice {
        @Advice.OnMethodEnter(skipOn = Advice.OnNonDefaultValue.class)
        @SuppressWarnings({"rawtypes", "unchecked"})
        public static boolean enter(@Advice.This Object stack,
                                    @Advice.Argument(0) int count,
                                    @Advice.Argument(1) Object nativeActor,
                                    @HookSlot int slot) {
            if (count != 1 || (NativeHookRegistry.activeMask & (1L << slot)) == 0L || nativeActor == null
                    || nativeActor instanceof net.minecraft.world.entity.player.Player) {
                return false;
            }
            Entity value = ((net.minecraft.world.entity.Entity) nativeActor).getBukkitEntity();
            if (!(value instanceof org.bukkit.entity.LivingEntity actor)) {
                return false;
            }
            Object callback = NativeHookRegistry.getSlot(slot);
            return callback instanceof BiPredicate predicate && predicate.test(actor, stack);
        }
    }

    public static final class ShakerTickAdvice {
        @Advice.OnMethodEnter
        @SuppressWarnings({"rawtypes", "unchecked"})
        public static void enter(@Advice.This Object stack,
                                 @Advice.Argument(1) Object nativeActor,
                                 @HookSlot int slot) {
            if ((NativeHookRegistry.activeMask & (1L << slot)) == 0L || nativeActor == null) {
                return;
            }
            Object callback = NativeHookRegistry.getSlot(slot);
            if (!(callback instanceof BiConsumer tick)) {
                return;
            }
            Entity actor = ((net.minecraft.world.entity.Entity) nativeActor).getBukkitEntity();
            if (actor instanceof Player player) {
                tick.accept(player, stack);
            }
        }
    }
}
