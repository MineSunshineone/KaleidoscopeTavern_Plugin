package ict.minesunshineone.tavern.block.entity;

import ict.minesunshineone.tavern.block.behavior.BarrelBehavior;
import ict.minesunshineone.kaleidoscope.plugin.AddonPlugin;
import net.momirealms.craftengine.bukkit.api.CraftEngineBlocks;
import net.momirealms.craftengine.core.block.ImmutableBlockState;
import net.momirealms.craftengine.core.block.entity.*;
import net.momirealms.craftengine.core.block.entity.tick.BlockEntityTicker;
import net.momirealms.craftengine.core.world.CEWorld;

/** Structural parts never own inventory or emit loot. */
public final class BarrelPartController extends BlockEntityController {
    private final AddonPlugin plugin;
    private int checks;
    public BarrelPartController(BlockEntity entity, AddonPlugin plugin) { super(entity); this.plugin = plugin; }
    @Override public void onRemove() {
        BarrelBehavior behavior = blockEntity.blockState.behavior().getFirst(BarrelBehavior.class);
        if (behavior != null) behavior.removeOthers((org.bukkit.World) blockEntity.world.world().platformWorld(), blockEntity.pos, blockEntity.blockState, true);
    }
    private void tick() {
        if (++checks % 97 != 0 || !plugin.isEnabled()) return;
        var world = (org.bukkit.World) blockEntity.world.world().platformWorld();
        var root = BarrelBehavior.origin(blockEntity.pos, blockEntity.blockState);
        if (!BarrelBehavior.owned(world, root)) return;
        var state = CraftEngineBlocks.getCustomBlockState(world.getBlockAt(root.x(), root.y(), root.z()));
        if (state == null || !state.owner().value().id().equals(blockEntity.blockState.owner().value().id()) || !BarrelBehavior.root(state) || !state.get(state.<Boolean>getProperty("formed"), false)) {
            CraftEngineBlocks.remove(world.getBlockAt(blockEntity.pos.x(), blockEntity.pos.y(), blockEntity.pos.z()), null, false, false, false);
        }
    }
    @Override public <C extends BlockEntityController> BlockEntityTicker<C> createBlockEntityTicker(CEWorld world, ImmutableBlockState state) {
        return createTickerHelper((BlockEntityTicker<BarrelPartController>) (level, pos, block, controller) -> controller.tick());
    }
}
