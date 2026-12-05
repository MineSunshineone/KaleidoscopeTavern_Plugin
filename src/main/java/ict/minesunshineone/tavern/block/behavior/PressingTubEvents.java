package ict.minesunshineone.tavern.block.behavior;

import ict.minesunshineone.tavern.block.entity.PressingTubController;
import net.momirealms.craftengine.bukkit.api.*;
import net.momirealms.craftengine.core.world.BlockPos;
import org.bukkit.GameMode;
import org.bukkit.event.*;
import org.bukkit.event.block.BlockBreakEvent;

public final class PressingTubEvents implements Listener {
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void drops(BlockBreakEvent event) {
        var block = event.getBlock(); var state = CraftEngineBlocks.getCustomBlockState(block);
        if (state == null || state.behavior().getFirst(PressingTubBehavior.class) == null) return;
        var entity = BukkitAdaptor.adapt(block.getWorld()).storageWorld().getBlockEntityAtIfLoaded(new BlockPos(block.getX(), block.getY(), block.getZ()));
        var controller = entity == null ? null : entity.controller.get(PressingTubController.class, 0);
        if (controller != null) controller.suppressDrops(!event.isDropItems() || event.getPlayer().getGameMode() == GameMode.CREATIVE);
    }
}
