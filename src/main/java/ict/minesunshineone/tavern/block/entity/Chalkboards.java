package ict.minesunshineone.tavern.block.entity;

import ict.minesunshineone.tavern.plugin.KaleidoscopeTavernPlugin;
import net.momirealms.craftengine.bukkit.api.event.FurnitureBreakEvent;
import net.momirealms.craftengine.bukkit.entity.furniture.BukkitFurniture;
import net.momirealms.craftengine.bukkit.plugin.BukkitCraftEngine;
import net.momirealms.craftengine.core.entity.furniture.*;
import net.momirealms.craftengine.core.entity.furniture.behavior.*;
import net.momirealms.craftengine.core.entity.furniture.hitbox.FurnitureHitBox;
import net.momirealms.craftengine.core.item.Item;
import net.momirealms.craftengine.core.loot.LootContext;
import net.momirealms.craftengine.core.loot.entry.SingleItemLootEntryContainer;
import net.momirealms.craftengine.core.loot.function.LootFunctions;
import net.momirealms.craftengine.core.plugin.config.*;
import net.momirealms.craftengine.core.plugin.context.CommonConditions;
import net.momirealms.craftengine.core.plugin.context.parameter.DirectContextParameters;
import net.momirealms.craftengine.core.util.Key;
import net.momirealms.craftengine.libraries.antigrieflib.Flag;
import net.momirealms.craftengine.libraries.nbt.CompoundTag;
import org.bukkit.*;
import org.bukkit.entity.Entity;
import org.bukkit.event.*;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

/** CE owns placement, tracking and drops; three blank boards share a persisted large-board group. */
public final class Chalkboards implements Listener,AutoCloseable {
    private record Cell(UUID world,int x,int y,int z,int facing) {
        Cell along(int offset){int[] dx={-1,0,1,0},dz={0,-1,0,1};return new Cell(world,x+dx[facing]*offset,y,z+dz[facing]*offset,facing);}
    }
    private record Group(UUID id,Cell center) { }
    private final Map<Cell,Board> boards=new ConcurrentHashMap<>();
    private final Map<Group,Set<Board>> groups=new ConcurrentHashMap<>();
    private final KaleidoscopeTavernPlugin plugin;
    private final long activation;
    private volatile boolean closed;
    public Chalkboards(KaleidoscopeTavernPlugin plugin){this.plugin=plugin;activation=plugin.activation();}
    public Furniture textAnchor(Furniture furniture){
        Board board=furniture.controller.get(Board.class,0);if(board==null||!board.live())return null;if(board.group==null)return furniture;
        for(Board member:board.members())if(!member.owned())return null;
        for(Board member:board.members())if(member.furniture().currentVariant().name().endsWith("middle"))return member.furniture();
        return null;
    }
    public FurnitureBehaviorTemplate template(FurnitureDefinition definition){return new FurnitureBehaviorTemplate(definition){@Override public FurnitureController createController(Furniture furniture){return new Board(furniture);}};}
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true) public void breaking(FurnitureBreakEvent event){
        Board board=event.furniture().controller.get(Board.class,0);if(board==null)return;if(!board.live()){event.setCancelled(true);return;}
        for(Board member:board.members())if(!member.owned()||!BukkitCraftEngine.instance().antiGriefProvider().test(event.player(),Flag.BREAK,member.location())){event.setCancelled(true);return;}
    }
    private final class Board extends FurnitureController {
        private Cell cell;
        private UUID group;
        private Group scope;
        private String invalidGroup="";
        private boolean joining=true,removing,pendingPlacement;
        private List<Item> extras=List.of();
        Board(Furniture furniture){super(furniture);}
        private Location location(){return ((BukkitFurniture)furniture).location();}
        private boolean wall(){return furniture.currentVariant().name().startsWith("wall");}
        private Cell currentCell(){
            Location at=location();int facing=Math.floorMod(Math.round(at.getYaw()/90f),4),x=at.getBlockX(),z=at.getBlockZ();
            if(wall()){if(facing==1||facing==3)x=(int)Math.round(at.getX())-(facing==1?1:0);else z=(int)Math.round(at.getZ())-(facing==2?1:0);}
            return new Cell(at.getWorld().getUID(),x,at.getBlockY(),z,facing);
        }
        private boolean owned(){return !closed&&Bukkit.isOwnedByCurrentRegion((Entity)furniture.metaDataEntity.platformEntity());}
        private boolean live(){
            if(!owned()||!furniture.isValid())return false;
            Cell current=currentCell();
            if(!current.equals(cell)){onUnload();register();}else if(boards.get(cell)==null)register();
            return cell!=null&&boards.get(cell)==this;
        }
        private boolean aligned(){float yaw=location().getYaw();return Math.abs(yaw-Math.round(yaw/90f)*90f)<.01f;}
        private void register(){
            if(!owned())return;cell=currentCell();
            if(group!=null){String variant=furniture.currentVariant().name();scope=new Group(group,cell.along(variant.endsWith("left")?-1:variant.endsWith("right")?1:0));}
            synchronized(boards){if(closed)return;boards.put(cell,this);if(scope!=null)groups.computeIfAbsent(scope,unused->ConcurrentHashMap.newKeySet()).add(this);}
        }
        @Override public void onLoad(){register();if(group!=null)((Entity)furniture.metaDataEntity.platformEntity()).getScheduler().runDelayed(plugin,task->repairGroup(),null,20);}
        @Override public void onUnload(){if(cell!=null)boards.remove(cell,this);if(scope!=null){Set<Board> members=groups.get(scope);if(members!=null){members.remove(this);if(members.isEmpty())groups.remove(scope,members);}}}
        @Override public void onPlace(net.momirealms.craftengine.core.entity.player.Player player){
            pendingPlacement=true;
            joining=player==null||!((org.bukkit.entity.Player)player.platformPlayer()).isSneaking();
            ((Entity)furniture.metaDataEntity.platformEntity()).getScheduler().run(plugin,task->{if(live()){pendingPlacement=false;join(player);}},null);
        }
        @Override public void loadCustomDataFromItem(Item item){pendingPlacement=false;register();}
        private boolean blank(){var current=TextBoards.board(furniture);if(current!=null&&!current.data().text().isBlank())return false;Item item=furniture.sourceItem();if(item==null)return true;Object text=item.getTagAsJava("text"),blockText=item.getTagAsJava("BlockEntityTag","text");return empty(text)&&empty(blockText);}
        private boolean empty(Object text){return text==null||text instanceof String value&&value.isBlank();}
        private List<Board> members(){Set<Board> found=scope==null?null:groups.get(scope);return found==null?List.of(this):List.copyOf(found);}
        private void join(net.momirealms.craftengine.core.entity.player.Player player){
            if(!joining||!invalidGroup.isEmpty()||!live()||!aligned()||group!=null||!blank())return;
            if(player!=null){var actor=(org.bukkit.entity.Player)player.platformPlayer();if(!Bukkit.isOwnedByCurrentRegion(actor)||!actor.isValid()||actor.getWorld()!=location().getWorld())return;}
            for(int center:new int[]{1,0,-1}){
                List<Board> found=new ArrayList<>();
                for(int offset:new int[]{center+1,center,center-1}){Board board=boards.get(cell.along(offset));if(board==null||!board.live()||!board.aligned()||board.group!=null||!board.blank()||player!=null&&!BukkitCraftEngine.instance().antiGriefProvider().test((org.bukkit.entity.Player)player.platformPlayer(),Flag.PLACE,board.location())){found.clear();break;}found.add(board);}
                if(found.size()!=3)continue;
                UUID next=UUID.randomUUID();Group nextScope=new Group(next,found.get(1).cell);List<String> original=found.stream().map(board->board.furniture.currentVariant().name()).toList();int changed=0;
                try{for(int i=0;i<3;i++){String variant=(original.get(i).startsWith("wall")?"wall_":"")+List.of("left","middle","right").get(i);if(!found.get(i).furniture.setVariant(variant,true))throw new IllegalStateException("Missing chalkboard variant");changed++;}}
                catch(RuntimeException error){for(int i=0;i<changed;i++)found.get(i).furniture.setVariant(original.get(i),true);plugin.getLogger().log(java.util.logging.Level.WARNING,"Cannot join chalkboards; original boards retained",error);return;}
                Set<Board> members=ConcurrentHashMap.newKeySet();members.addAll(found);
                boolean accepted;synchronized(boards){accepted=!closed;if(accepted){groups.put(nextScope,members);for(Board board:found){board.group=next;board.scope=nextScope;}}}
                if(!accepted){for(int i=0;i<3;i++)found.get(i).furniture.setVariant(original.get(i),true);return;}
                for(Board board:found)board.furniture.setUnsaved();return;
            }
        }
        private void repairGroup(){
            if(group==null||!live()||members().size()==3)return;
            Location at=location();for(int offset=-2;offset<=2;offset++){Cell other=cell.along(offset);if(!at.getWorld().isChunkLoaded(other.x>>4,other.z>>4)||!Bukkit.isOwnedByCurrentRegion(at.getWorld(),other.x>>4,other.z>>4))return;}
            Group previous=scope;group=null;scope=null;Set<Board> found=groups.get(previous);if(found!=null){found.remove(this);if(found.isEmpty())groups.remove(previous,found);}furniture.setVariant(wall()?"wall":"ground",true);furniture.setUnsaved();
        }
        @Override public void preRemove(net.momirealms.craftengine.core.entity.player.Player player){
            if(removing||pendingPlacement||!live())return;removing=true;List<Item> removed=new ArrayList<>();
            for(Board other:members())if(other!=this&&other.live()&&Objects.equals(scope,other.scope)){
                Item source=other.furniture.sourceItem();if(source==null)source=other.furniture.buildNewFurnitureItem();if(source==null)continue;
                Item copy=source.copyWithCount(1);other.removing=true;
                try{other.furniture.destroy(player);}catch(RuntimeException error){plugin.getLogger().log(java.util.logging.Level.SEVERE,"Chalkboard member removal failed",error);}
                if(!other.furniture.isValid())removed.add(copy);else other.removing=false;
            }
            extras=List.copyOf(removed);
        }
        @Override public void saveCustomData(CompoundTag data){if(!invalidGroup.isEmpty())data.putString("kaleidoscope_tavern:chalkboard_group",invalidGroup);else if(group!=null)data.putString("kaleidoscope_tavern:chalkboard_group",group.toString());else data.remove("kaleidoscope_tavern:chalkboard_group");}
        @Override public void loadCustomData(CompoundTag data){String value=data.getString("kaleidoscope_tavern:chalkboard_group","");if(!value.isEmpty())try{group=UUID.fromString(value);}catch(IllegalArgumentException bad){invalidGroup=value;joining=false;plugin.getLogger().warning("Invalid chalkboard group retained; automatic joining disabled");}}
        @Override public Item getItemToPickup(net.momirealms.craftengine.core.entity.player.Player player,FurnitureHitBox hitBox){Item item=furniture.sourceItem();if(item==null)item=furniture.buildNewFurnitureItem();return item==null?null:item.copyWithCount(1);}
        private List<Item> loot(){List<Item> result=new ArrayList<>();Item source=furniture.sourceItem();if(source==null)source=furniture.buildNewFurnitureItem();if(source!=null)result.add(source.copyWithCount(1));result.addAll(extras);extras=List.of();return result;}
    }
    public static final class Drops extends SingleItemLootEntryContainer {
        public Drops(ConfigSection section){super(Key.of("kaleidoscope_tavern:chalkboard"),section.getList(ConfigKeys.of("condition(s)"),CommonConditions::fromConfig),section.getList("functions",LootFunctions::fromConfig),section.getInt("weight",1),section.getInt("quality"));}
        @Override protected void createItem(Consumer<Item> consumer,LootContext context){var furniture=context.getOptionalParameter(DirectContextParameters.FURNITURE);Board board=furniture.isEmpty()?null:furniture.get().controller.get(Board.class,0);if(board==null){super.createItem(consumer,context);return;}for(Item item:board.loot())consumer.accept(item);}
    }
    @Override public void close(){
        Set<Board> retiring=new HashSet<>();synchronized(boards){closed=true;retiring.addAll(boards.values());for(Set<Board> members:groups.values())retiring.addAll(members);boards.clear();groups.clear();}
        var owner=Bukkit.getPluginManager().getPlugin("CraftEngine");
        for(Board board:retiring){Runnable reset=()->{
            var current=Bukkit.getPluginManager().getPlugin(plugin.getName());
            if(plugin.activation()!=activation||current!=null&&current!=plugin||!Bukkit.isOwnedByCurrentRegion((Entity)board.furniture().metaDataEntity.platformEntity())||!board.furniture().isValid()||board.group==null)return;
            board.group=null;board.scope=null;board.furniture().setVariant(board.wall()?"wall":"ground",true);board.furniture().setUnsaved();
        };if(Bukkit.isOwnedByCurrentRegion((Entity)board.furniture().metaDataEntity.platformEntity()))reset.run();else if(owner!=null&&owner.isEnabled())((Entity)board.furniture().metaDataEntity.platformEntity()).getScheduler().run(owner,task->reset.run(),null);}
    }
}
