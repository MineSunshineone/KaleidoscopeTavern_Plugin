package ict.minesunshineone.tavern.item;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.momirealms.craftengine.bukkit.util.BlockStateUtils;
import net.momirealms.craftengine.proxy.bukkit.craftbukkit.entity.CraftEntityProxy;
import net.momirealms.craftengine.proxy.bukkit.craftbukkit.CraftWorldProxy;
import org.bukkit.*;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Snowball;

/** Uses native throwing/fire rules, including soul fire, attached fire and portal checks. */
final class NativeMolotov {
    private NativeMolotov() { }
    static void shoot(Snowball projectile, LivingEntity shooter) {
        Location direction = shooter.getLocation();
        ((Projectile) CraftEntityProxy.INSTANCE.getEntity(projectile)).shootFromRotation(
                (Entity) CraftEntityProxy.INSTANCE.getEntity(shooter), direction.getPitch(), direction.getYaw(), 0f, .8f, 1f);
    }
    static Direction facing(Snowball projectile) {
        return ((Entity) CraftEntityProxy.INSTANCE.getEntity(projectile)).getDirection();
    }
    private static boolean owns(World world, int x, int z, int radius) {
        int minX = (x - radius) >> 4, maxX = (x + radius) >> 4, minZ = (z - radius) >> 4, maxZ = (z + radius) >> 4;
        for (int cx = minX; cx <= maxX; cx++) for (int cz = minZ; cz <= maxZ; cz++) if (!world.isChunkLoaded(cx, cz)) return false;
        return Bukkit.isOwnedByCurrentRegion(world, minX, minZ, maxX, maxZ);
    }
    static BlockData fire(Location location, Object facing) {
        World world = location.getWorld();
        int x = location.getBlockX(), y = location.getBlockY(), z = location.getBlockZ();
        if (y < world.getMinHeight() || y >= world.getMaxHeight() || !owns(world, x, z, 1) || !world.getBlockAt(x, y, z).getType().isAir()) return null;
        Level level = (Level) CraftWorldProxy.INSTANCE.getWorld(world);
        BlockPos pos = new BlockPos(x, y, z);
        BlockState state = BaseFireBlock.getState(level, pos);
        if (state.canSurvive(level, pos)) return BlockStateUtils.fromBlockData(state);
        // PortalShape scans a full frame; do not force-load or read that frame from a foreign region.
        if (owns(world, x, z, 22) && BaseFireBlock.canBePlacedAt(level, pos, (Direction) facing)) return BlockStateUtils.fromBlockData(state);
        return null;
    }
}
