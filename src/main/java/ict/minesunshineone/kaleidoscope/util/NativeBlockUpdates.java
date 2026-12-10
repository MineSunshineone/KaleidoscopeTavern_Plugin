package ict.minesunshineone.kaleidoscope.util;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.momirealms.craftengine.bukkit.api.BukkitAdaptor;
import net.momirealms.craftengine.core.block.UpdateFlags;
import org.bukkit.Bukkit;
import org.bukkit.Location;

/** Publish a quiet block commit with the native client, neighbour and physics notifications. */
public final class NativeBlockUpdates {
    private NativeBlockUpdates(){ }
    public static boolean publish(Location location,Object before,Object after){
        if(!location.getWorld().isChunkLoaded(location.getBlockX()>>4,location.getBlockZ()>>4)||!Bukkit.isOwnedByCurrentRegion(location))return false;
        Level level=(Level)BukkitAdaptor.adapt(location.getWorld()).minecraftWorld();
        BlockPos pos=new BlockPos(location.getBlockX(),location.getBlockY(),location.getBlockZ());
        BlockState current=level.getBlockState(pos);if(current!=after)return false;
        level.notifyAndUpdatePhysics(pos,null,(BlockState)before,(BlockState)after,current,UpdateFlags.UPDATE_ALL,512);
        return true;
    }
}
