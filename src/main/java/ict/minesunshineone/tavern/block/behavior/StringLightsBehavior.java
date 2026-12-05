package ict.minesunshineone.tavern.block.behavior;

import ict.minesunshineone.tavern.block.entity.StringLightsController;
import ict.minesunshineone.tavern.recipe.StringLightRules;
import net.momirealms.craftengine.bukkit.api.CraftEngineBlocks;
import net.momirealms.craftengine.bukkit.block.behavior.WaterloggedBlockBehavior;
import net.momirealms.craftengine.bukkit.util.LocationUtils;
import net.momirealms.craftengine.core.block.BlockDefinition;
import net.momirealms.craftengine.core.block.ImmutableBlockState;
import net.momirealms.craftengine.core.block.property.Property;
import net.momirealms.craftengine.core.entity.player.InteractionResult;
import net.momirealms.craftengine.core.world.context.UseOnContext;
import net.momirealms.craftengine.proxy.minecraft.world.level.LevelProxy;
import org.bukkit.*;

/** The real CE block owns light, water and normal block drops; furniture supplies the source-sized interaction area. */
public final class StringLightsBehavior extends WaterloggedBlockBehavior {
    @SuppressWarnings("unchecked")
    public StringLightsBehavior(BlockDefinition block) { super(block, (Property<Boolean>) block.getProperty("waterlogged")); }
    @Override public InteractionResult useOnBlock(UseOnContext context,ImmutableBlockState state){
        if(context.getPlayer()==null||context.isSecondaryUseActive())return InteractionResult.PASS;
        var point=context.getClickedPos();var location=new Location((World)context.getLevel().platformWorld(),point.x(),point.y(),point.z());
        if(!Bukkit.isOwnedByCurrentRegion(location))return InteractionResult.FAIL;
        var controller=StringLightsController.at(location);
        return controller==null?InteractionResult.FAIL:controller.dye((org.bukkit.entity.Player)context.getPlayer().platformPlayer(),context.getHand()==net.momirealms.craftengine.core.entity.player.InteractionHand.MAIN_HAND?org.bukkit.inventory.EquipmentSlot.HAND:org.bukkit.inventory.EquipmentSlot.OFF_HAND,(org.bukkit.inventory.ItemStack)context.getItem().platformItem(),state);
    }
    @Override public void affectNeighborsAfterRemoval(Object block, Object[] args) {
        super.affectNeighborsAfterRemoval(block, args);
        var pos = LocationUtils.fromBlockPos(args[2]);
        var location = new Location(LevelProxy.INSTANCE.getWorld(args[1]), pos.x(), pos.y(), pos.z());
        if (!Bukkit.isOwnedByCurrentRegion(location)) return;
        var state = CraftEngineBlocks.getCustomBlockState(location.getBlock());
        if (state != null && StringLightRules.light(state.owner().value().id().asString())) return;
        var controller = StringLightsController.at(location);
        if (controller != null) controller.removedFromBlock();
    }
}
