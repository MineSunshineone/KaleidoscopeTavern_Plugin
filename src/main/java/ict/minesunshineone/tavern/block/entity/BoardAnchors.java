package ict.minesunshineone.tavern.block.entity;

import ict.minesunshineone.kaleidoscope.util.NativeBlockUpdates;
import ict.minesunshineone.tavern.plugin.KaleidoscopeTavernPlugin;
import net.momirealms.craftengine.bukkit.api.*;
import net.momirealms.craftengine.bukkit.entity.furniture.BukkitFurniture;
import net.momirealms.craftengine.bukkit.util.BlockStateUtils;
import net.momirealms.craftengine.core.block.*;
import net.momirealms.craftengine.core.block.property.type.DoubleBlockHalf;
import net.momirealms.craftengine.core.entity.furniture.Furniture;
import net.momirealms.craftengine.core.item.Item;
import net.momirealms.craftengine.core.plugin.CraftEngine;
import net.momirealms.craftengine.core.util.Key;
import net.momirealms.craftengine.core.world.BlockPos;
import org.bukkit.*;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.inventory.EquipmentSlot;
import net.momirealms.craftengine.core.entity.player.InteractionResult;
import net.momirealms.craftengine.core.world.context.InteractEntityContext;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Supplier;

/** Two quiet block writes commit together before native physics; one furniture owns all text/model/drop data. */
public final class BoardAnchors {
    public static final Key BLOCK=Key.of("kaleidoscope_tavern:board_anchor");
    private static final Map<UUID,BoardAnchors> LIVE=new ConcurrentHashMap<>();
    private static final Map<UUID,BoardAnchors> WAITING=new ConcurrentHashMap<>();
    private record Cell(UUID world,int x,int y,int z){ }
    private static final Map<Cell,BoardAnchors> AT=new ConcurrentHashMap<>();
    private static Cell key(Location at){return new Cell(at.getWorld().getUID(),at.getBlockX(),at.getBlockY(),at.getBlockZ());}
    public static final class PlacementRejected extends RuntimeException {
        private final Furniture furniture;
        public PlacementRejected(Furniture furniture,Throwable cause){super("Board half placement rejected",cause);this.furniture=furniture;}
        public void abort(){if(furniture.isValid())furniture.destroy();}
    }
    private final KaleidoscopeTavernPlugin plugin;private final Furniture furniture;private final Supplier<Item> output;
    private Location origin;private BlockData[] before;private ImmutableBlockState[] prepared;
    private boolean installed,removing,claimed;
    private final AtomicBoolean reconnecting=new AtomicBoolean();
    private static final class Removal {
        static final java.lang.reflect.Method REASON,DESTROYS;
        static{try{REASON=Class.forName("net.minecraft.world.entity.Entity").getMethod("getRemovalReason");DESTROYS=Class.forName("net.minecraft.world.entity.Entity$RemovalReason").getMethod("shouldDestroy");}catch(ReflectiveOperationException error){throw new ExceptionInInitializerError(error);}}
    }
    public BoardAnchors(KaleidoscopeTavernPlugin plugin,Furniture furniture,Supplier<Item> output){this.plugin=plugin;this.furniture=furniture;this.output=output;}
    private boolean owned(){return plugin.isEnabled()&&!CraftEngine.instance().isReloading()&&furniture.isValid()&&Bukkit.isOwnedByCurrentRegion((Entity)furniture.metaDataEntity.platformEntity());}
    private Location cell(int half){return origin.clone().add(0,half,0);}
    private BoardAnchorPart part(int half){return partAt(cell(half));}
    public static BoardAnchorPart partAt(Location at){
        if(!Bukkit.isOwnedByCurrentRegion(at)||!at.getWorld().isChunkLoaded(at.getBlockX()>>4,at.getBlockZ()>>4))return null;
        var storage=BukkitAdaptor.adapt(at.getWorld()).storageWorld();var entity=storage==null?null:storage.getBlockEntityAtIfLoaded(new BlockPos(at.getBlockX(),at.getBlockY(),at.getBlockZ()));
        return entity==null?null:entity.controller.get(BoardAnchorPart.class,0);
    }
    public boolean stage(){
        if(!owned())return false;var at=((BukkitFurniture)furniture).location();origin=at.getBlock().getLocation();
        if(origin.getBlockY()>=origin.getWorld().getMaxHeight()-1||!Bukkit.isOwnedByCurrentRegion(origin))return false;
        var definition=CraftEngineBlocks.byId(BLOCK);if(definition==null)return false;
        before=new BlockData[2];prepared=new ImmutableBlockState[2];
        for(int half=0;half<2;half++){
            var block=cell(half).getBlock();if(!block.isReplaceable()||CraftEngineBlocks.getCustomBlockState(block)!=null)return false;
            before[half]=block.getBlockData();var state=definition.defaultState();
            prepared[half]=state.with(state.<DoubleBlockHalf>getProperty("half"),half==0?DoubleBlockHalf.LOWER:DoubleBlockHalf.UPPER).with(state.<Boolean>getProperty("waterlogged"),block.isLiquid()&&block.getType()==Material.WATER);
        }
        return true;
    }
    public void commit(){
        if(installed)return;if(before==null||!owned())throw new IllegalStateException("Missing staged board placement");
        for(int half=0;half<2;half++)if(!cell(half).getBlock().getBlockData().equals(before[half]))throw new IllegalStateException("Board placement cell changed before commit");
        LIVE.put(furniture.uuid(),this);for(int half=0;half<2;half++)AT.put(key(cell(half)),this);int written=0;
        try{
            for(int half=0;half<2;half++){
                if(!CraftEngineBlocks.place(cell(half),prepared[half],UpdateFlags.UPDATE_CLIENTS,false))throw new IllegalStateException("Cannot install board half");written++;
                var part=part(half);if(part==null)throw new IllegalStateException("Board anchor controller unavailable");part.attach(furniture.uuid());
            }
            installed=true;furniture.setUnsaved();
        }catch(RuntimeException|LinkageError error){removing=true;try{for(int half=written-1;half>=0;half--)if(CraftEngineBlocks.getCustomBlockState(cell(half).getBlock())==prepared[half])cell(half).getBlock().setBlockData(before[half],false);}finally{removing=false;unload();}throw error;}
        for(int half=0;half<2;half++)NativeBlockUpdates.publish(cell(half),BlockStateUtils.blockDataToBlockState(before[half]),prepared[half].customBlockState().minecraftState());
        before=null;prepared=null;
    }
    public void load(boolean saved){
        if(!saved||removing||!owned())return;origin=((BukkitFurniture)furniture).location().getBlock().getLocation();
        WAITING.put(furniture.uuid(),this);
        for(int half=0;half<2;half++){var part=part(half);if(part==null||!furniture.uuid().equals(part.owner()))return;}
        WAITING.remove(furniture.uuid(),this);
        installed=true;LIVE.put(furniture.uuid(),this);for(int half=0;half<2;half++)AT.put(key(cell(half)),this);
    }
    public static void partLoaded(UUID owner){
        var binding=WAITING.get(owner);if(binding==null||!binding.plugin.isEnabled()||!binding.reconnecting.compareAndSet(false,true))return;
        long generation=binding.plugin.contentGeneration(),activation=binding.plugin.activation();
        Runnable retired=()->{binding.reconnecting.set(false);WAITING.remove(owner,binding);};
        try{
            var task=((Entity)binding.furniture.metaDataEntity.platformEntity()).getScheduler().run(binding.plugin,ignored->{
                binding.reconnecting.set(false);
                if(WAITING.get(owner)==binding&&binding.plugin.contentGeneration()==generation&&binding.plugin.activation()==activation)binding.load(true);
            },retired);
            if(task==null)retired.run();
        }catch(RuntimeException error){retired.run();if(binding.plugin.isEnabled())throw error;}
    }
    public boolean installed(){return installed;}
    public static int hitHalf(double hitY,int baseY){if(!Double.isFinite(hitY))throw new IllegalArgumentException("Invalid board hit");return hitY>=baseY+1d?1:0;}
    public InteractionResult forwardBucket(InteractEntityContext context){
        if(!installed||removing||!owned()||!context.isSecondaryUseActive()||origin==null)return InteractionResult.FAIL;
        Location target=cell(hitHalf(context.getClickLocation().y,origin.getBlockY()));
        var part=partAt(target);var state=CraftEngineBlocks.getCustomBlockState(target.getBlock());
        if(part==null||!furniture.uuid().equals(part.owner())||state==null)return InteractionResult.FAIL;
        long generation=plugin.contentGeneration(),activation=plugin.activation();
        return ict.minesunshineone.tavern.item.LightBlockInteraction.interact(context,target,
            ()->installed&&!removing&&owned()&&plugin.contentGeneration()==generation&&plugin.activation()==activation
                &&partAt(target)==part&&furniture.uuid().equals(part.owner())&&CraftEngineBlocks.getCustomBlockState(target.getBlock())==state);
    }
    public void unload(){
        if(installed&&!removing&&plugin.isEnabled())try{
            Object handle=net.momirealms.craftengine.proxy.bukkit.craftbukkit.entity.CraftEntityProxy.INSTANCE.getEntity((Entity)furniture.metaDataEntity.platformEntity());Object reason=Removal.REASON.invoke(handle);
            if(reason!=null&&Boolean.TRUE.equals(Removal.DESTROYS.invoke(reason)))cleanup();
        }catch(ReflectiveOperationException error){throw new IllegalStateException("Cannot classify board metadata removal",error);}
        unregister();
    }
    private void unregister(){WAITING.remove(furniture.uuid(),this);LIVE.remove(furniture.uuid(),this);if(origin!=null)for(int half=0;half<2;half++)AT.remove(key(cell(half)),this);}
    public void remove(){
        if(!owned())return;cleanup();
    }
    private void cleanup(){
        if(removing||!installed||origin==null||!plugin.isEnabled()||!Bukkit.isOwnedByCurrentRegion(origin)||!origin.getWorld().isChunkLoaded(origin.getBlockX()>>4,origin.getBlockZ()>>4))return;
        removing=true;Object[] old=new Object[2],next=new Object[2];
        try{
            for(int half=1;half>=0;half--){var part=part(half);if(part==null||!furniture.uuid().equals(part.owner()))continue;var block=cell(half).getBlock();var state=CraftEngineBlocks.getCustomBlockState(block);boolean wet=state!=null&&state.get(state.<Boolean>getProperty("waterlogged"));
                old[half]=BlockStateUtils.blockDataToBlockState(block.getBlockData());block.setBlockData((wet?Material.WATER:Material.AIR).createBlockData(),false);next[half]=BlockStateUtils.blockDataToBlockState(block.getBlockData());}
        }finally{unregister();installed=false;}
        for(int half=0;half<2;half++)if(old[half]!=null)NativeBlockUpdates.publish(cell(half),old[half],next[half]);
    }
    public static InteractionResult interact(Location at,Player player,EquipmentSlot hand){var binding=AT.get(key(at));if(binding==null||!binding.owned())return InteractionResult.FAIL;var board=TextBoards.board(binding.furniture);return board==null?InteractionResult.FAIL:board.interactBlock(player,hand);}
    public static Item item(Location at){var binding=AT.get(key(at));return binding!=null&&binding.owned()?binding.output.get():null;}
    public static Item claim(Location location){var binding=AT.get(key(location));return binding==null?null:claim(binding.furniture.uuid());}
    public static Item claim(UUID owner){var binding=LIVE.get(owner);if(binding==null||binding.removing||binding.claimed||!binding.owned())return null;binding.claimed=true;return binding.output.get();}
    public static void removed(UUID owner){
        var binding=LIVE.get(owner);if(binding==null||binding.removing||!binding.owned())return;
        ((Entity)binding.furniture.metaDataEntity.platformEntity()).getScheduler().run(binding.plugin,task->{
            if(!binding.owned()||binding.removing)return;
            for(int half=0;half<2;half++){var part=binding.part(half);if(part==null||!owner.equals(part.owner())){binding.remove();binding.furniture.destroy();return;}}
        },null);
    }
    public static void clear(KaleidoscopeTavernPlugin plugin){for(var binding:LIVE.values())if(binding.plugin==plugin)binding.unload();for(var binding:WAITING.values())if(binding.plugin==plugin)binding.unregister();}
}
