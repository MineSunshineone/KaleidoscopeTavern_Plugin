package ict.minesunshineone.tavern.item;

import net.minecraft.advancements.triggers.CriteriaTriggers;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.attribute.EnvironmentAttributes;
import net.minecraft.world.item.ItemUtils;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.BucketPickup;
import net.minecraft.world.level.block.LiquidBlockContainer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.momirealms.craftengine.bukkit.api.BukkitAdaptor;
import net.momirealms.craftengine.bukkit.plugin.BukkitCraftEngine;
import net.momirealms.craftengine.bukkit.util.*;
import net.momirealms.craftengine.core.block.UpdateFlags;
import net.momirealms.craftengine.core.entity.player.InteractionResult;
import net.momirealms.craftengine.libraries.antigrieflib.Flag;
import org.bukkit.*;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Player;
import org.bukkit.event.player.*;
import org.bukkit.inventory.*;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.BooleanSupplier;

/** Native bucket rules at the hitbox's real block, with a per-call Bukkit event result for Folia. */
public final class LightWaterInteraction {
    private static final BlockState WATER_BLOCK = Blocks.WATER.defaultBlockState();
    private static final FluidState WATER_STATE = WATER_BLOCK.getFluidState();
    private LightWaterInteraction() { }
    private static BlockPos pos(Location location) { return new BlockPos(location.getBlockX(), location.getBlockY(), location.getBlockZ()); }
    public static boolean permitted(Player player, Location location) {
        if (!Bukkit.isOwnedByCurrentRegion(player) || !owned(location)) return false;
        Level level = (Level) BukkitAdaptor.adapt(location.getWorld()).minecraftWorld();
        BlockPos position = pos(location);
        return level.mayInteract((net.minecraft.world.entity.Entity) BukkitAdaptor.adapt(player).minecraftEntity(), position)
                && level.getWorldBorder().isWithinBounds(position);
    }
    private static boolean owned(Location location) { return location.getBlockY() >= location.getWorld().getMinHeight() && location.getBlockY() < location.getWorld().getMaxHeight()
            && location.getWorld().isChunkLoaded(location.getBlockX() >> 4, location.getBlockZ() >> 4) && Bukkit.isOwnedByCurrentRegion(location); }
    private static boolean inside(Block block, BlockState state, Level level, BlockPos position, ServerPlayer player, boolean sneaking) {
        boolean replace = state.canBeReplaced(Fluids.WATER);
        boolean accepts = block instanceof LiquidBlockContainer container && container.canPlaceLiquid(player, level, position, state, Fluids.WATER);
        return state.isAir() || !sneaking && (replace || accepts);
    }
    public static InteractionResult interact(Player player, EquipmentSlot hand, Location anchor, BlockFace face, BooleanSupplier valid) {
        ItemStack held = player.getInventory().getItem(hand);
        boolean filling = held.getType() == Material.BUCKET;
        if (!filling && held.getType() != Material.WATER_BUCKET || player.hasCooldown(held)) return InteractionResult.FAIL;
        Location adjacent = anchor.clone().add(face.getModX(), face.getModY(), face.getModZ());
        if (!permitted(player, anchor) || !owned(adjacent)) return InteractionResult.FAIL;
        Level level = (Level) BukkitAdaptor.adapt(anchor.getWorld()).minecraftWorld();
        ServerPlayer actor = (ServerPlayer) BukkitAdaptor.adapt(player).minecraftEntity();
        BlockPos root = pos(anchor);
        Direction direction = (Direction) DirectionUtils.toNMSDirection(net.momirealms.craftengine.core.util.Direction.valueOf(face.name()));
        if (!level.mayInteract(actor, root) || !actor.mayUseItemAt(pos(adjacent), direction, (net.minecraft.world.item.ItemStack) ItemStackUtils.wrap(held).minecraftItem())) return InteractionResult.FAIL;
        Location target = anchor; BlockPos position = root; BlockState state = level.getBlockState(root); Block block = state.getBlock();
        if (filling) {
            if (!(block instanceof BucketPickup) || !state.getFluidState().isSource()) return InteractionResult.FAIL;
        } else if (!inside(block, state, level, position, actor, player.isSneaking())) {
            target = adjacent; position = pos(target); state = level.getBlockState(position); block = state.getBlock();
            if (!inside(block, state, level, position, actor, false)) return InteractionResult.FAIL;
        }
        if (!BukkitCraftEngine.instance().antiGriefProvider().test(player, filling ? Flag.INTERACT : Flag.PLACE, target)) return InteractionResult.FAIL;
        if (!level.getWorldBorder().isWithinBounds(position)) return InteractionResult.FAIL;
        ItemStack before = held.clone();
        PlayerBucketEvent event = filling ? new PlayerBucketFillEvent(player, target.getBlock(), anchor.getBlock(), face, Material.BUCKET, new ItemStack(Material.WATER_BUCKET), hand)
                : new PlayerBucketEmptyEvent(player, target.getBlock(), anchor.getBlock(), face, Material.WATER_BUCKET, new ItemStack(Material.BUCKET), hand);
        Bukkit.getPluginManager().callEvent(event);
        if (event.isCancelled() || !valid.getAsBoolean() || !Bukkit.isOwnedByCurrentRegion(player) || !owned(target)
                || level.getBlockState(position) != state || !before.equals(player.getInventory().getItem(hand))) return InteractionResult.FAIL;
        held = player.getInventory().getItem(hand);
        ItemStack output = event.getItemStack() == null ? ItemStack.empty() : event.getItemStack().clone();
        net.minecraft.world.item.ItemStack outputNative = (net.minecraft.world.item.ItemStack) ItemStackUtils.wrap(output).minecraftItem();
        net.minecraft.world.item.ItemStack nativeHeld = (net.minecraft.world.item.ItemStack) ItemStackUtils.wrap(held).minecraftItem();
        net.minecraft.world.item.ItemStack taken = null;
        boolean evaporates = !filling && Boolean.TRUE.equals(level.environmentAttributes().getValue(EnvironmentAttributes.WATER_EVAPORATES, position));
        if (filling) {
            taken = ((BucketPickup) block).pickupBlock(actor, level, position, state);
            if (taken.isEmpty()) return InteractionResult.FAIL;
        } else if (!evaporates) {
            if (block instanceof LiquidBlockContainer container) container.placeLiquid(level, position, state, WATER_STATE);
            else {
                if (state.canBeReplaced(Fluids.WATER) && !state.liquid()) level.destroyBlock(position, true);
                if (!level.setBlock(position, WATER_BLOCK, UpdateFlags.UPDATE_ALL_IMMEDIATE) && !state.getFluidState().isSource()) return InteractionResult.FAIL;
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
        if (!filling) CriteriaTriggers.PLACED_BLOCK.trigger(actor, root, nativeHeld);
        player.incrementStatistic(Statistic.USE_ITEM, before.getType());
        // Avoid BucketItem's static result cache: each region keeps its own event's container result.
        boolean keepDefaultCreativeBucket = !filling && player.getGameMode() == GameMode.CREATIVE && output.equals(new ItemStack(Material.BUCKET));
        net.minecraft.world.item.ItemStack returned = keepDefaultCreativeBucket ? nativeHeld : ItemUtils.createFilledResult(nativeHeld, actor, outputNative);
        if (filling) CriteriaTriggers.FILLED_BUCKET.trigger(actor, taken);
        player.getInventory().setItem(hand, ItemStackUtils.asCraftMirror(returned));
        return InteractionResult.SUCCESS_AND_CANCEL;
    }
}
