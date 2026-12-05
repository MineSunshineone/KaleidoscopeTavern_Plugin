package ict.minesunshineone.tavern.block.behavior;

import ict.minesunshineone.tavern.block.entity.StringLightsController;
import ict.minesunshineone.tavern.plugin.KaleidoscopeTavernPlugin;
import net.momirealms.craftengine.core.entity.furniture.*;
import net.momirealms.craftengine.core.entity.furniture.behavior.*;

public final class StringLightsFurniture extends FurnitureBehaviorTemplate {
    private final KaleidoscopeTavernPlugin plugin;
    public StringLightsFurniture(FurnitureDefinition definition, KaleidoscopeTavernPlugin plugin) { super(definition); this.plugin = plugin; }
    @Override public FurnitureController createController(Furniture furniture) { return new StringLightsController(furniture, plugin); }
}
