package ict.minesunshineone.tavern.block.behavior;

import ict.minesunshineone.tavern.block.entity.*;
import ict.minesunshineone.tavern.plugin.KaleidoscopeTavernPlugin;
import net.momirealms.craftengine.bukkit.api.CraftEngineBlocks;
import net.momirealms.craftengine.bukkit.block.behavior.BukkitBlockBehavior;
import net.momirealms.craftengine.bukkit.plugin.BukkitCraftEngine;
import net.momirealms.craftengine.bukkit.util.LocationUtils;
import net.momirealms.craftengine.core.block.*;
import net.momirealms.craftengine.core.block.behavior.EntityBlock;
import net.momirealms.craftengine.core.block.entity.*;
import net.momirealms.craftengine.core.block.property.Property;
import net.momirealms.craftengine.core.entity.player.InteractionResult;
import net.momirealms.craftengine.core.plugin.CraftEngine;
import net.momirealms.craftengine.core.plugin.config.ConfigSection;
import net.momirealms.craftengine.core.util.Direction;
import net.momirealms.craftengine.core.world.context.*;
import net.momirealms.craftengine.libraries.antigrieflib.Flag;
import net.momirealms.craftengine.proxy.minecraft.world.level.*;
import org.bukkit.*;
import org.bukkit.event.block.BlockRedstoneEvent;
import java.util.Locale;

public final class IncenseBehavior extends BukkitBlockBehavior implements EntityBlock {
    private static final Particle FIREFLY_OR_GLOW = resolveOptionalParticle("FIREFLY", Particle.GLOW);
    private final KaleidoscopeTavernPlugin plugin;
    private final Property<Boolean> open,powered;
    private final Particle large;
    private final Object largeData;
    private final double offset,range;
    public IncenseBehavior(BlockDefinition definition,KaleidoscopeTavernPlugin plugin,ConfigSection config){
        super(definition);this.plugin=plugin;open=definition.defaultState().getProperty("open");powered=definition.defaultState().getProperty("powered");
        String particle=config.getString("native_large_particle","");
        if(!particle.isEmpty()){
            large=resolveOptionalParticle(particle.toUpperCase(Locale.ROOT),Particle.END_ROD);
            largeData=null;
        }else{
            String path=definition.id().value();
            switch(path){
                case "sakura_incense"->{large=Particle.CHERRY_LEAVES;largeData=null;}
                case "spore_incense"->{large=Particle.SPORE_BLOSSOM_AIR;largeData=null;}
                case "pine_incense"->{large=Particle.DUST;largeData=new Particle.DustOptions(Color.fromRGB(0x2E7D32),1.1f);}
                case "ginkgo_incense"->{large=Particle.DUST;largeData=new Particle.DustOptions(Color.fromRGB(0xF5C542),1.15f);}
                case "catnip_incense"->{large=Particle.HAPPY_VILLAGER;largeData=null;}
                case "snow_incense"->{large=Particle.SNOWFLAKE;largeData=null;}
                case "butterfly_incense"->{large=Particle.DUST;largeData=new Particle.DustOptions(Color.fromRGB(0xC084FC),1.15f);}
                case "firefly_incense"->{large=FIREFLY_OR_GLOW;largeData=null;}
                default->{large=Particle.END_ROD;largeData=null;}
            }
        }
        offset=config.getDouble("large_y_offset",-2);range=config.getDouble("large_y_range",16);
        if(!Double.isFinite(offset)||!Double.isFinite(range)||Math.abs(offset)>64||range<=0||range>64)throw new IllegalArgumentException("Invalid incense particle bounds");
        if(large!=null&&largeData==null&&large.getDataType()!=Void.class)throw new IllegalArgumentException("Incense needs a simple native particle provider");
    }
    private static Particle resolveOptionalParticle(String name,Particle fallback){
        try{return Particle.valueOf(name);}catch(IllegalArgumentException absent){return fallback;}
    }
    private boolean active(){return plugin.isEnabled()&&!CraftEngine.instance().isReloading();}
    @Override public void initControllerId(int id){ }
    @Override public BlockEntityController createBlockEntityController(BlockEntity entity){return new IncenseController(entity,plugin,plugin.incenseParticles(),large,largeData,offset,range);}
    @Override public ImmutableBlockState updateStateForPlacement(BlockPlaceContext context,ImmutableBlockState state){
        if(!active())return null;boolean signal=SignalGetterProxy.INSTANCE.hasNeighborSignal(context.getLevel().minecraftWorld(),LocationUtils.toBlockPos(context.getClickedPos()));
        return state.with(state.<Direction>getProperty("facing"),context.getHorizontalDirection().opposite()).with(open,signal).with(powered,signal);
    }
    private IncenseRules.Mode mode(ImmutableBlockState state){return new IncenseRules.Mode(state.get(open),state.get(powered));}
    private boolean set(Object level,Object pos,ImmutableBlockState before,IncenseRules.Mode mode){return LevelWriterProxy.INSTANCE.setBlock(level,pos,before.with(open,mode.open()).with(powered,mode.powered()).customBlockState().minecraftState(),UpdateFlags.UPDATE_CLIENTS);}
    private static void sound(World world,net.momirealms.craftengine.core.world.BlockPos pos,boolean open){world.playSound(new Location(world,pos.x()+.5,pos.y()+.5,pos.z()+.5),open?"minecraft:block.stone_button.click_on":"minecraft:block.stone_button.click_off",SoundCategory.BLOCKS,1,1);}
    @Override public InteractionResult useOnBlock(UseOnContext context,ImmutableBlockState state){
        if(!active()||context.getPlayer()==null)return InteractionResult.PASS;
        var player=(org.bukkit.entity.Player)context.getPlayer().platformPlayer();var pos=context.getClickedPos();World world=(World)context.getLevel().platformWorld();var location=new Location(world,pos.x(),pos.y(),pos.z());
        if(!Bukkit.isOwnedByCurrentRegion(player)||!Bukkit.isOwnedByCurrentRegion(location)||player.getGameMode()==GameMode.SPECTATOR)return InteractionResult.FAIL;
        long generation=plugin.contentGeneration(),activation=plugin.activation();
        if(!BukkitCraftEngine.instance().antiGriefProvider().test(player,Flag.INTERACT,location)||!active()||plugin.contentGeneration()!=generation||plugin.activation()!=activation
                ||!Bukkit.isOwnedByCurrentRegion(player)||player.getWorld()!=world||CraftEngineBlocks.getCustomBlockState(location.getBlock())!=state)return InteractionResult.FAIL;
        var next=mode(state).toggle();if(set(context.getLevel().minecraftWorld(),LocationUtils.toBlockPos(pos),state,next))sound(world,pos,next.open());
        return InteractionResult.SUCCESS_AND_CANCEL;
    }
    @Override public void neighborChanged(Object block,Object[] args){
        if(!active())return;World world=LevelProxy.INSTANCE.getWorld(args[1]);var pos=LocationUtils.fromBlockPos(args[2]);
        if(!world.isChunkLoaded(pos.x()>>4,pos.z()>>4)||!Bukkit.isOwnedByCurrentRegion(world,pos.x()>>4,pos.z()>>4))return;
        var target=world.getBlockAt(pos.x(),pos.y(),pos.z());var state=CraftEngineBlocks.getCustomBlockState(target);if(state==null||state.owner().value()!=blockDefinition)return;
        boolean signal=SignalGetterProxy.INSTANCE.hasNeighborSignal(args[1],args[2]);var before=mode(state);if(signal==before.powered())return;
        long generation=plugin.contentGeneration(),activation=plugin.activation();var event=new BlockRedstoneEvent(target,before.powered()?15:0,signal?15:0);event.callEvent();
        if(!active()||plugin.contentGeneration()!=generation||plugin.activation()!=activation||CraftEngineBlocks.getCustomBlockState(target)!=state)return;
        var next=before.power(event.getNewCurrent()>0);if(next==before)return;
        if(set(args[1],args[2],state,next)&&next.open()!=before.open())sound(world,pos,next.open());
    }
}
