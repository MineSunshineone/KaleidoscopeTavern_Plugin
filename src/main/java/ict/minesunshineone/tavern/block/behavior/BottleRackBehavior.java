package ict.minesunshineone.tavern.block.behavior;

import ict.minesunshineone.tavern.block.entity.*;
import ict.minesunshineone.tavern.plugin.KaleidoscopeTavernPlugin;
import net.momirealms.craftengine.bukkit.api.BukkitAdaptor;
import net.momirealms.craftengine.bukkit.block.behavior.BukkitBlockBehavior;
import net.momirealms.craftengine.bukkit.plugin.BukkitCraftEngine;
import net.momirealms.craftengine.bukkit.util.LocationUtils;
import net.momirealms.craftengine.core.block.*;
import net.momirealms.craftengine.core.block.behavior.EntityBlock;
import net.momirealms.craftengine.core.block.entity.*;
import net.momirealms.craftengine.core.block.property.Property;
import net.momirealms.craftengine.core.entity.player.*;
import net.momirealms.craftengine.core.plugin.config.ConfigSection;
import net.momirealms.craftengine.core.util.*;
import net.momirealms.craftengine.core.world.BlockPos;
import net.momirealms.craftengine.core.world.context.*;
import net.momirealms.craftengine.libraries.antigrieflib.Flag;
import net.momirealms.craftengine.proxy.minecraft.world.level.*;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import java.util.Locale;

public final class BottleRackBehavior extends BukkitBlockBehavior implements EntityBlock {
    private final KaleidoscopeTavernPlugin plugin;
    private final Key profile;
    private final Property<Direction> facing;
    private final Property<Boolean> powered;
    private int controllerId;
    public final BottleStorageKind layout;
    public BottleRackBehavior(BlockDefinition definition,KaleidoscopeTavernPlugin plugin,ConfigSection data) {
        super(definition);this.plugin=plugin;profile=data.getNonNullIdentifier("item_profile");
        layout=BottleStorageKind.valueOf(data.getNonNullString("layout").toUpperCase(Locale.ROOT));
        if(layout==BottleStorageKind.CELLAR)throw new IllegalArgumentException("Cellar cabinets require their connected block behavior");
        facing=definition.defaultState().getProperty("facing");powered=definition.defaultState().getProperty("powered");
    }
    @Override public void initControllerId(int id){controllerId=id;}
    @Override public BlockEntityController createBlockEntityController(BlockEntity entity){return new BottleStorageController(entity,plugin,profile,false,false,layout);}
    private BottleStorageController controller(org.bukkit.World world,BlockPos pos) {
        if(!plugin.cabinetItems().active()||!world.isChunkLoaded(pos.x()>>4,pos.z()>>4)||!Bukkit.isOwnedByCurrentRegion(world,pos.x()>>4,pos.z()>>4))return null;
        var storage=BukkitAdaptor.adapt(world).storageWorld();var entity=storage==null?null:storage.getBlockEntityAtIfLoaded(pos);return entity==null?null:entity.controller.get(BottleStorageController.class,controllerId);
    }
    @Override public ImmutableBlockState updateStateForPlacement(BlockPlaceContext context,ImmutableBlockState state){return state.with(facing,context.getHorizontalDirection().opposite()).with(powered,SignalGetterProxy.INSTANCE.hasNeighborSignal(context.getLevel().minecraftWorld(),LocationUtils.toBlockPos(context.getClickedPos())));}
    @Override public InteractionResult useOnBlock(UseOnContext context,ImmutableBlockState state) {
        if(!plugin.cabinetItems().active()||context.getPlayer()==null||context.getHand()!=InteractionHand.MAIN_HAND)return InteractionResult.PASS;
        var player=(org.bukkit.entity.Player)context.getPlayer().platformPlayer();var pos=context.getClickedPos();var world=(org.bukkit.World)context.getLevel().platformWorld();
        if(player.getGameMode()==GameMode.SPECTATOR||!Bukkit.isOwnedByCurrentRegion(player)||!Bukkit.isOwnedByCurrentRegion(world,pos.x()>>4,pos.z()>>4)
                ||!BukkitCraftEngine.instance().antiGriefProvider().test(player,Flag.INTERACT,new Location(world,pos.x(),pos.y(),pos.z())))return InteractionResult.FAIL;
        var hit=context.getClickedLocation();int slot=layout.slot(state.get(facing),context.getClickedFace(),hit.x()-pos.x(),hit.y()-pos.y(),hit.z()-pos.z());
        if(slot<0)return InteractionResult.FAIL;var controller=controller(world,pos);return controller==null?InteractionResult.PASS:controller.interact(player,slot);
    }
    @Override public void neighborChanged(Object block,Object[] args){var value=controller(LevelProxy.INSTANCE.getWorld(args[1]),LocationUtils.fromBlockPos(args[2]));if(value!=null)value.powerChanged(SignalGetterProxy.INSTANCE.hasNeighborSignal(args[1],args[2]));}
}
