package ict.minesunshineone.tavern.block.behavior;

import net.momirealms.craftengine.bukkit.block.behavior.WaterloggedBlockBehavior;
import net.momirealms.craftengine.core.block.BlockDefinition;
import net.momirealms.craftengine.core.block.behavior.BlockBehaviorFactory;
import net.momirealms.craftengine.core.block.ImmutableBlockState;
import net.momirealms.craftengine.core.block.property.Property;
import net.momirealms.craftengine.core.plugin.config.ConfigSection;
import net.momirealms.craftengine.core.util.Direction;
import net.momirealms.craftengine.core.world.context.BlockPlaceContext;

/** Solid painting in the adjacent block cell, independent of any legacy furniture instance. */
public final class PaintingBlockBehavior extends WaterloggedBlockBehavior {
    private final Property<String> face;
    private final Property<Direction> facing;

    public PaintingBlockBehavior(BlockDefinition block, ConfigSection cfg) {
        super(block, BlockBehaviorFactory.getProperty(cfg.path(), block, "waterlogged", Boolean.class));
        face = BlockBehaviorFactory.getProperty(cfg.path(), block, "face", String.class);
        facing = BlockBehaviorFactory.getProperty(cfg.path(), block, "facing", Direction.class);
    }

    @Override
    public ImmutableBlockState updateStateForPlacement(BlockPlaceContext context, ImmutableBlockState initial) {
        Direction clicked = context.getClickedFace();
        var placement = PaintingGeometry.placement(clicked, context.getHorizontalDirection());
        return super.updateStateForPlacement(context, initial)
                .with(face, placement.face())
                .with(facing, placement.facing());
    }

    double[][] outline(ImmutableBlockState state) {
        return new double[][]{PaintingGeometry.box(state.get(face), state.get(facing))};
    }
}
