package ict.minesunshineone.tavern.block.behavior;

import ict.minesunshineone.kaleidoscope.plugin.AddonPlugin;
import net.momirealms.craftengine.core.block.BlockDefinition;

/** Source counters have full-block collision and neither a seat nor waterlogging. */
public final class BarCounterBehavior extends ConnectedDecorationBehavior {
    public BarCounterBehavior(BlockDefinition definition,AddonPlugin plugin){super(definition,plugin,BarCounterBehavior.class,plugin::isEnabled);}
}
