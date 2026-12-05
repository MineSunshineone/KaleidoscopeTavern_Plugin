package ict.minesunshineone.tavern.item;

import net.momirealms.craftengine.bukkit.api.BukkitAdaptor;
import net.momirealms.craftengine.bukkit.plugin.BukkitCraftEngine;
import net.momirealms.craftengine.bukkit.util.*;
import net.momirealms.craftengine.core.block.UpdateFlags;
import net.momirealms.craftengine.core.entity.player.InteractionResult;
import net.momirealms.craftengine.core.world.BlockPos;
import net.momirealms.craftengine.libraries.antigrieflib.Flag;
import net.momirealms.craftengine.proxy.minecraft.world.level.BlockGetterProxy;
import net.momirealms.craftengine.proxy.minecraft.world.level.LevelWriterProxy;
import net.momirealms.craftengine.proxy.minecraft.world.level.material.FluidsProxy;
import org.bukkit.*;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Player;
import org.bukkit.event.player.*;
import org.bukkit.inventory.*;
import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.BooleanSupplier;

/** Native bucket rules at the hitbox's real block, with a per-call Bukkit event result for Folia. */
public final class LightWaterInteraction {
    private LightWaterInteraction() { }
    private static final Native API = new Native();
    private static final class Native {
        final Class<?> container, pickup;
        final Method canPlace, place, take, replaceable, liquid, air, fluid, source, destroy, attributes, value, mayInteract, mayUse, border, withinBorder, filledResult, placedCriterion, filledCriterion;
        final Object waterBlock, waterState, evaporation, placedTrigger, filledTrigger;
        Native() {
            try {
                var level = Class.forName("net.minecraft.world.level.Level"); var player = Class.forName("net.minecraft.world.entity.player.Player");
                var pos = Class.forName("net.minecraft.core.BlockPos"); var direction = Class.forName("net.minecraft.core.Direction");
                var stack = Class.forName("net.minecraft.world.item.ItemStack"); var state = Class.forName("net.minecraft.world.level.block.state.BlockState");
                var fluidType = Class.forName("net.minecraft.world.level.material.Fluid"); var fluidState = Class.forName("net.minecraft.world.level.material.FluidState");
                container = Class.forName("net.minecraft.world.level.block.LiquidBlockContainer"); pickup = Class.forName("net.minecraft.world.level.block.BucketPickup");
                canPlace = method(container, "canPlaceLiquid", 5); place = method(container, "placeLiquid", 4); take = method(pickup, "pickupBlock", 4);
                replaceable = state.getMethod("canBeReplaced", fluidType); liquid = state.getMethod("liquid"); air = state.getMethod("isAir"); fluid = state.getMethod("getFluidState"); source = fluidState.getMethod("isSource");
                destroy = level.getMethod("destroyBlock", pos, boolean.class);
                attributes = level.getMethod("environmentAttributes");
                var attribute = Class.forName("net.minecraft.world.attribute.EnvironmentAttributes").getField("WATER_EVAPORATES"); evaporation = attribute.get(null);
                value = attributes.getReturnType().getMethod("getValue", attribute.getType(), pos);
                mayInteract = level.getMethod("mayInteract", Class.forName("net.minecraft.world.entity.Entity"), pos); mayUse = player.getMethod("mayUseItemAt", pos, direction, stack);
                border = level.getMethod("getWorldBorder"); withinBorder = border.getReturnType().getMethod("isWithinBounds", pos);
                filledResult = Class.forName("net.minecraft.world.item.ItemUtils").getMethod("createFilledResult", stack, player, stack);
                var criteria = Class.forName("net.minecraft.advancements.triggers.CriteriaTriggers"); var serverPlayer = Class.forName("net.minecraft.server.level.ServerPlayer");
                var placed = criteria.getField("PLACED_BLOCK"); placedTrigger = placed.get(null); placedCriterion = placed.getType().getMethod("trigger", serverPlayer, pos, Class.forName("net.minecraft.world.item.ItemInstance"));
                var filled = criteria.getField("FILLED_BUCKET"); filledTrigger = filled.get(null); filledCriterion = filled.getType().getMethod("trigger", serverPlayer, stack);
                waterBlock = BlockStateUtils.blockDataToBlockState(Material.WATER.createBlockData()); waterState = fluid.invoke(waterBlock);
            } catch (ReflectiveOperationException error) { throw new IllegalStateException("Native water-container API changed", error); }
        }
        private static Method method(Class<?> type, String name, int count) {
            var matches = Arrays.stream(type.getMethods()).filter(method -> method.getName().equals(name) && method.getParameterCount() == count).toList();
            if (matches.size() != 1) throw new IllegalStateException("Ambiguous water API: " + type.getName() + "." + name);
            return matches.getFirst();
        }
    }
    private static Object call(Method method, Object target, Object... args) {
        try { return method.invoke(target, args); }
        catch (ReflectiveOperationException error) { throw new IllegalStateException("Native water-container operation failed: " + method.getName(), error); }
    }
    private static Object pos(Location location) { return LocationUtils.toBlockPos(new BlockPos(location.getBlockX(), location.getBlockY(), location.getBlockZ())); }
    public static boolean permitted(Player player, Location location) {
        if (!Bukkit.isOwnedByCurrentRegion(player) || !owned(location)) return false;
        Object level = BukkitAdaptor.adapt(location.getWorld()).minecraftWorld(), position = pos(location);
        return Boolean.TRUE.equals(call(API.mayInteract, level, BukkitAdaptor.adapt(player).minecraftEntity(), position))
                && Boolean.TRUE.equals(call(API.withinBorder, call(API.border, level), position));
    }
    private static boolean owned(Location location) { return location.getBlockY() >= location.getWorld().getMinHeight() && location.getBlockY() < location.getWorld().getMaxHeight()
            && location.getWorld().isChunkLoaded(location.getBlockX() >> 4, location.getBlockZ() >> 4) && Bukkit.isOwnedByCurrentRegion(location); }
    private static boolean inside(Object block, Object state, Object level, Object position, Object player, boolean sneaking) {
        boolean replace = Boolean.TRUE.equals(call(API.replaceable, state, FluidsProxy.WATER));
        boolean accepts = API.container.isInstance(block) && Boolean.TRUE.equals(call(API.canPlace, block, player, level, position, state, FluidsProxy.WATER));
        return Boolean.TRUE.equals(call(API.air, state)) || !sneaking && (replace || accepts);
    }
    public static InteractionResult interact(Player player, EquipmentSlot hand, Location anchor, BlockFace face, BooleanSupplier valid) {
        ItemStack held = player.getInventory().getItem(hand);
        boolean filling = held.getType() == Material.BUCKET;
        if (!filling && held.getType() != Material.WATER_BUCKET || player.hasCooldown(held)) return InteractionResult.FAIL;
        Location adjacent = anchor.clone().add(face.getModX(), face.getModY(), face.getModZ());
        if (!permitted(player, anchor) || !owned(adjacent)) return InteractionResult.FAIL;
        Object level = BukkitAdaptor.adapt(anchor.getWorld()).minecraftWorld(), actor = BukkitAdaptor.adapt(player).minecraftEntity();
        Object root = pos(anchor), direction = DirectionUtils.toNMSDirection(net.momirealms.craftengine.core.util.Direction.valueOf(face.name()));
        if (!Boolean.TRUE.equals(call(API.mayInteract, level, actor, root)) || !Boolean.TRUE.equals(call(API.mayUse, actor, pos(adjacent), direction, ItemStackUtils.wrap(held).minecraftItem()))) return InteractionResult.FAIL;
        Location target = anchor; Object position = root, state = BlockGetterProxy.INSTANCE.getBlockState(level, root), block = BlockStateUtils.getBlockOwner(state);
        if (filling) {
            if (!API.pickup.isInstance(block) || !Boolean.TRUE.equals(call(API.source, call(API.fluid, state)))) return InteractionResult.FAIL;
        } else if (!inside(block, state, level, position, actor, player.isSneaking())) {
            target = adjacent; position = pos(target); state = BlockGetterProxy.INSTANCE.getBlockState(level, position); block = BlockStateUtils.getBlockOwner(state);
            if (!inside(block, state, level, position, actor, false)) return InteractionResult.FAIL;
        }
        if (!BukkitCraftEngine.instance().antiGriefProvider().test(player, filling ? Flag.INTERACT : Flag.PLACE, target)) return InteractionResult.FAIL;
        if (!Boolean.TRUE.equals(call(API.withinBorder, call(API.border, level), position))) return InteractionResult.FAIL;
        ItemStack before = held.clone();
        PlayerBucketEvent event = filling ? new PlayerBucketFillEvent(player, target.getBlock(), anchor.getBlock(), face, Material.BUCKET, new ItemStack(Material.WATER_BUCKET), hand)
                : new PlayerBucketEmptyEvent(player, target.getBlock(), anchor.getBlock(), face, Material.WATER_BUCKET, new ItemStack(Material.BUCKET), hand);
        Bukkit.getPluginManager().callEvent(event);
        if (event.isCancelled() || !valid.getAsBoolean() || !Bukkit.isOwnedByCurrentRegion(player) || !owned(target)
                || BlockGetterProxy.INSTANCE.getBlockState(level, position) != state || !before.equals(player.getInventory().getItem(hand))) return InteractionResult.FAIL;
        held = player.getInventory().getItem(hand);
        ItemStack output = event.getItemStack() == null ? ItemStack.empty() : event.getItemStack().clone();
        Object outputNative = ItemStackUtils.wrap(output).minecraftItem(), nativeHeld = ItemStackUtils.wrap(held).minecraftItem(), taken = null;
        boolean evaporates = !filling && Boolean.TRUE.equals(call(API.value, call(API.attributes, level), API.evaporation, position));
        if (filling) {
            taken = call(API.take, block, actor, level, position, state);
            if (ItemStackUtils.asCraftMirror(taken).isEmpty()) return InteractionResult.FAIL;
        } else if (!evaporates) {
            if (API.container.isInstance(block)) call(API.place, block, level, position, state, API.waterState);
            else {
                if (Boolean.TRUE.equals(call(API.replaceable, state, FluidsProxy.WATER)) && !Boolean.TRUE.equals(call(API.liquid, state))) call(API.destroy, level, position, true);
                if (!LevelWriterProxy.INSTANCE.setBlock(level, position, API.waterBlock, UpdateFlags.UPDATE_ALL_IMMEDIATE)
                        && !Boolean.TRUE.equals(call(API.source, call(API.fluid, state)))) return InteractionResult.FAIL;
            }
        }
        if (evaporates) {
            var random = ThreadLocalRandom.current();
            target.getWorld().playSound(target, Sound.BLOCK_FIRE_EXTINGUISH, SoundCategory.BLOCKS, .5f, 2.6f + (random.nextFloat() - random.nextFloat()) * .8f);
            for (int i = 0; i < 8; i++) player.spawnParticle(Particle.LARGE_SMOKE, target.clone().add(random.nextDouble(), random.nextDouble(), random.nextDouble()), 1, 0, 0, 0, 0);
        } else {
            target.getWorld().playSound(filling ? player.getLocation() : target.clone().add(.5, .5, .5), filling ? Sound.ITEM_BUCKET_FILL : Sound.ITEM_BUCKET_EMPTY,
                    filling ? SoundCategory.PLAYERS : SoundCategory.BLOCKS, 1, 1);
            target.getWorld().sendGameEvent(player, filling ? GameEvent.FLUID_PICKUP : GameEvent.FLUID_PLACE, target.clone().add(.5, .5, .5).toVector());
        }
        if (!filling) call(API.placedCriterion, API.placedTrigger, actor, root, nativeHeld);
        player.incrementStatistic(Statistic.USE_ITEM, before.getType());
        // Avoid BucketItem's static result cache: each region keeps its own event's container result.
        boolean keepDefaultCreativeBucket = !filling && player.getGameMode() == GameMode.CREATIVE && output.equals(new ItemStack(Material.BUCKET));
        Object returned = keepDefaultCreativeBucket ? nativeHeld : call(API.filledResult, null, nativeHeld, actor, outputNative);
        if (filling) call(API.filledCriterion, API.filledTrigger, actor, taken);
        player.getInventory().setItem(hand, ItemStackUtils.asCraftMirror(returned));
        return InteractionResult.SUCCESS_AND_CANCEL;
    }
}
