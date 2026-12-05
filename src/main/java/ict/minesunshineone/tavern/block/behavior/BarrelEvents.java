package ict.minesunshineone.tavern.block.behavior;

import net.momirealms.craftengine.bukkit.api.CraftEngineBlocks;
import net.momirealms.craftengine.bukkit.plugin.BukkitCraftEngine;
import net.momirealms.craftengine.core.world.BlockPos;
import net.momirealms.craftengine.libraries.antigrieflib.Flag;
import org.bukkit.Location;
import org.bukkit.event.*;
import org.bukkit.event.block.BlockBreakEvent;

public final class BarrelEvents implements Listener {
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void breakBarrel(BlockBreakEvent event) {
        var block = event.getBlock();
        var state = CraftEngineBlocks.getCustomBlockState(block);
        if (state == null || state.behavior().getFirst(BarrelBehavior.class) == null || !state.get(state.<Boolean>getProperty("formed"), false)) return;
        BlockPos origin = BarrelBehavior.origin(new BlockPos(block.getX(), block.getY(), block.getZ()), state);
        for (int y = 0; y < 3; y++) for (int z = -1; z <= 1; z++) for (int x = -1; x <= 1; x++) {
            BlockPos pos = origin.offset(x, y, z);
            if (!BarrelBehavior.owned(block.getWorld(), pos) || !BukkitCraftEngine.instance().antiGriefProvider().test(event.getPlayer(), Flag.BREAK,
                    new Location(block.getWorld(), pos.x(), pos.y(), pos.z()))) {
                event.setCancelled(true); event.getPlayer().sendMessage("酒桶结构尚未全部加载，或其中一部分受到保护，暂时无法拆除。"); return;
            }
        }
    }
}
