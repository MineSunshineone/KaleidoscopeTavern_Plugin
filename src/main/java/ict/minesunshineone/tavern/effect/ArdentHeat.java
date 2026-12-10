package ict.minesunshineone.tavern.effect;

import ict.minesunshineone.kaleidoscope.plugin.RetainingSectionParser;

import com.destroystokyo.paper.event.block.BlockDestroyEvent;
import ict.minesunshineone.kaleidoscope.plugin.AddonPlugin;
import io.papermc.paper.threadedregions.RegionizedWorldData;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.momirealms.craftengine.bukkit.api.CraftEngineBlocks;
import net.momirealms.craftengine.bukkit.plugin.BukkitCraftEngine;
import net.momirealms.craftengine.bukkit.util.BlockStateUtils;
import net.momirealms.craftengine.core.pack.Pack;
import net.momirealms.craftengine.core.plugin.CraftEngine;
import net.momirealms.craftengine.core.plugin.config.*;
import net.momirealms.craftengine.core.plugin.config.lifecycle.*;
import net.momirealms.craftengine.core.util.Key;
import net.momirealms.craftengine.libraries.antigrieflib.Flag;
import net.momirealms.craftengine.proxy.bukkit.craftbukkit.entity.CraftEntityProxy;
import net.momirealms.craftengine.proxy.bukkit.craftbukkit.CraftWorldProxy;
import net.momirealms.craftengine.proxy.minecraft.world.entity.EntityProxy;
import org.bukkit.*;
import org.bukkit.block.*;
import org.bukkit.block.data.BlockData;
import org.bukkit.craftbukkit.event.CraftEventFactory;
import org.bukkit.damage.*;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.*;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;

/** Ability destruction uses an empty tool, never the player's held tool or its enchantments. */
public final class ArdentHeat extends RetainingSectionParser implements Listener,AutoCloseable {
    public static final String EFFECT="kaleidoscope_tavern:ardent_heat";
    private static final NamespacedKey COLLISIONS=Objects.requireNonNull(NamespacedKey.fromString("kaleidoscope_tavern:ardent_heat_collision_count"));
    private static final EquipmentSlot[] ARMOR_SLOTS={EquipmentSlot.HEAD,EquipmentSlot.CHEST,EquipmentSlot.LEGS,EquipmentSlot.FEET};
    record Rules(Set<Key> ids,Set<Key> tags){ }
    record Offset(int x,int y,int z){ }
    private static final class AbilityBreak extends BlockBreakEvent {
        boolean explicitExperience;
        AbilityBreak(Block block,Player player){super(block,player);}
        @Override public void setExpToDrop(int amount){super.setExpToDrop(amount);explicitExperience=true;}
    }
    private final class Destruction {
        final AbilityBreak event;final BlockState before;final Location origin;final BlockFace facing;final Rules rules;
        BlockDestroyEvent nativeEvent;
        RegionizedWorldData worldData;List<ItemEntity> parent;final List<ItemEntity> drops=new ArrayList<>();boolean capturing;
        Destruction(AbilityBreak event,BlockState before,Location origin,BlockFace facing,Rules rules){this.event=event;this.before=before;this.origin=origin;this.facing=facing;this.rules=rules;}
        boolean valid(){return current(event.getPlayer(),origin,facing,rules)&&Bukkit.isOwnedByCurrentRegion(before.getLocation())&&before.getBlockData().equals(before.getBlock().getBlockData());}
    }
    private final AddonPlugin plugin;
    private final TavernEffects effects;
    private final NativePlayerRespawn respawn;
    private final LoadingStage stage=new LoadingStage("tavern ardent heat");
    private final ThreadLocal<Destruction> destruction=new ThreadLocal<>();
    private volatile Rules rules;
    private Rules pending;
    private boolean failed;
    private final AtomicBoolean reported=new AtomicBoolean();
    private volatile boolean closed;

    ArdentHeat(AddonPlugin plugin,TavernEffects effects){
        this.plugin=plugin;this.effects=effects;
        rules=legacy();CraftEngine.instance().packManager().registerConfigSectionParser(this);
        try{Bukkit.getPluginManager().registerEvents(this,plugin);respawn=new NativePlayerRespawn(getClass().getClassLoader(),this::respawned);}
        catch(RuntimeException|Error failure){HandlerList.unregisterAll(this);CraftEngine.instance().packManager().unregisterConfigSectionParser(this);throw failure;}
    }
    @SuppressWarnings("removal") private void respawned(Object actor){
        if(closed||!plugin.isEnabled())return;
        try{var entity=EntityProxy.INSTANCE.getBukkitEntity(actor);if(entity instanceof Player player&&Bukkit.isOwnedByCurrentRegion(player))player.getPersistentDataContainer().remove(COLLISIONS);}
        catch(RuntimeException|LinkageError error){if(reported.compareAndSet(false,true))plugin.getLogger().log(java.util.logging.Level.SEVERE,"Ardent heat respawn cleanup failed",error);}
    }
    @Override public Key type(){return Key.of(EFFECT);}
    @Override public String[] sectionId(){return new String[]{EFFECT};}
    @Override public LoadingStage loadingStage(){return stage;}
    @Override public List<LoadingStage> dependencies(){return List.of(LoadingStages.BLOCK);}
    @Override public int count(){return pending==null?0:1;}
    @Override public void preProcess(){pending=null;failed=false;clearIdToPath();}
    @Override public void setErrorHandler(Consumer<ResourceException> handler){super.setErrorHandler(error->{failed=true;handler.accept(error);});}
    @Override protected void parseSection(Pack pack,Path path,Key id,ConfigSection data){if(pending!=null||!id.equals(type()))throw new IllegalArgumentException("Expected one ardent heat profile");pending=selectors(data.keySet().contains("breakable")?data.getStringList("breakable"):plugin.getConfig().getStringList("ardent-heat-breakable"));}
    @Override public void postProcess(){if(failed)return;try{rules=pending==null?legacy():pending;}catch(IllegalArgumentException error){plugin.getLogger().warning("Invalid ardent heat fallback; retaining previous rules: "+error.getMessage());}}
    private Rules legacy(){return selectors(plugin.getConfig().getStringList("ardent-heat-breakable"));}
    static Rules selectors(List<String> values){var ids=new HashSet<Key>();var tags=new HashSet<Key>();for(String value:values){if(value==null||value.isBlank()||value.equals("#"))throw new IllegalArgumentException("Empty ardent heat selector");boolean tag=value.startsWith("#");(tag?tags:ids).add(Key.of(tag?value.substring(1):value));}return new Rules(Set.copyOf(ids),Set.copyOf(tags));}
    private boolean matches(Block block,Rules rules){
        BlockData data=block.getBlockData();var custom=CraftEngineBlocks.getCustomBlockState(block);if(custom!=null&&custom.isEmpty())return false;
        Key id=custom==null?BlockStateUtils.getBlockOwnerIdFromData(data):custom.owner().value().id();if(rules.ids.contains(id))return true;
        for(Key tag:rules.tags)if(custom==null?BlockStateUtils.isTag(data,tag):custom.settings().tags().contains(tag))return true;return false;
    }
    static List<Offset> front(BlockFace facing){int dx=facing.getModX(),dz=facing.getModZ();if(Math.abs(dx)+Math.abs(dz)!=1)throw new IllegalArgumentException("Expected cardinal facing");var result=new ArrayList<Offset>(9);for(int y=0;y<3;y++)for(int side=-1;side<=1;side++)result.add(new Offset(dx+(dz!=0?side:0),y,dz+(dx!=0?side:0)));return List.copyOf(result);}
    private static final Map<BlockFace,List<Offset>> FRONT=Map.of(BlockFace.NORTH,front(BlockFace.NORTH),BlockFace.SOUTH,front(BlockFace.SOUTH),BlockFace.WEST,front(BlockFace.WEST),BlockFace.EAST,front(BlockFace.EAST));
    static boolean hungry(int food,float saturation){return food<=0&&saturation<=.01f;}
    static int nextCollision(int previous){return (Math.floorMod(previous,5)+1)%5;}
    private boolean isOwnedAlive(Player player){
        return Bukkit.isOwnedByCurrentRegion(player)&&player.isValid()&&!player.isDead();
    }
    private boolean isOwnedAliveInWorld(Player player,World world){
        return isOwnedAlive(player)&&player.getWorld()==world;
    }
    private boolean isActiveFor(Player player){
        return !closed&&plugin.isEnabled()&&isOwnedAlive(player);
    }
    private boolean current(Player player,Location origin,BlockFace facing,Rules rules){
        if(!isActiveFor(player)||this.rules!=rules||CraftEngine.instance().isReloading()||!player.isOnline()||!player.isSprinting()||!effects.has(player.getUniqueId(),EFFECT))return false;
        var point=player.getLocation();return point.getWorld()==origin.getWorld()&&point.getBlockX()==origin.getBlockX()&&point.getBlockY()==origin.getBlockY()&&point.getBlockZ()==origin.getBlockZ()&&player.getFacing()==facing;
    }
    @EventHandler(priority=EventPriority.LOWEST) public void destroying(BlockDestroyEvent event){
        var frame=destruction.get();if(frame==null||frame.nativeEvent!=null||!event.getBlock().equals(frame.before.getBlock()))return;frame.nativeEvent=event;
        if(frame.event.explicitExperience)event.setExpToDrop(frame.event.getExpToDrop());
    }
    @EventHandler(priority=EventPriority.HIGHEST) public void verifyDestruction(BlockDestroyEvent event){
        var frame=destruction.get();if(frame==null||frame.nativeEvent!=event)return;
        if(!frame.event.isDropItems())event.setWillDrop(false);
        if(!frame.valid())event.setCancelled(true);
    }
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true) public void captureDestruction(BlockDestroyEvent event){
        var frame=destruction.get();if(frame==null||frame.nativeEvent!=event)return;
        if(!frame.valid()){event.setCancelled(true);return;}
        frame.parent=frame.worldData.captureDrops;frame.worldData.captureDrops=frame.drops;frame.capturing=true;
    }
    private boolean breakBlock(Player player,ServerPlayer actor,Level level,Block block,Location origin,BlockFace facing,Rules rules){
        BlockState before=block.getState();var event=new AbilityBreak(block,player);var frame=new Destruction(event,before,origin,facing,rules);
        if(!BukkitCraftEngine.instance().antiGriefProvider().test(player,Flag.BREAK,block.getLocation())||!frame.valid())return false;
        if(!event.callEvent()||!frame.valid())return false;
        frame.worldData=level.getCurrentWorldData();var previous=destruction.get();boolean changed;destruction.set(frame);
        try{changed=level.destroyBlock(new BlockPos(block.getX(),block.getY(),block.getZ()),event.isDropItems(),actor,512);}
        finally{if(previous==null)destruction.remove();else destruction.set(previous);if(frame.capturing)frame.worldData.captureDrops=frame.parent;}
        // Use CraftBukkit's capture pipeline so drop cancellation and ItemSpawnEvent retain their normal ordering.
        if(changed&&event.isDropItems())CraftEventFactory.handleBlockDropItemEvent(block,before,actor,frame.drops);
        return changed;
    }
    void tick(Player player,int remaining){
        if(closed||!Bukkit.isOwnedByCurrentRegion(player))return;
        if(remaining<=1)hunger(player);
        if(!isActiveFor(player))return;
        try {
            if(player.isSprinting()&&!CraftEngine.instance().isReloading()){
                Location origin=player.getLocation();BlockFace facing=player.getFacing();Rules rules=this.rules;
                ServerPlayer actor=(ServerPlayer)CraftEntityProxy.INSTANCE.getEntity(player);
                Level level=(Level)CraftWorldProxy.INSTANCE.getWorld(origin.getWorld());
                boolean broke=false;
                for(Offset offset:FRONT.get(facing)){
                    if(!current(player,origin,facing,rules))break;
                    int x=origin.getBlockX()+offset.x,y=origin.getBlockY()+offset.y,z=origin.getBlockZ()+offset.z;World world=origin.getWorld();
                    if(y<world.getMinHeight()||y>=world.getMaxHeight()||!world.isChunkLoaded(x>>4,z>>4)||!Bukkit.isOwnedByCurrentRegion(world,x>>4,z>>4))continue;
                    // A ticking Folia region owns its adjacent chunk buffer; keep guards for unloaded or retiring state.
                    Block block=world.getBlockAt(x,y,z);if(matches(block,rules))broke|=breakBlock(player,actor,level,block,origin,facing,rules);
                }
                if(broke&&isOwnedAliveInWorld(player,origin.getWorld())){
                    actor.causeFoodExhaustion(1.2f);
                    if(isOwnedAliveInWorld(player,origin.getWorld()))wear(player,actor,level);
                }
            }
        }catch(RuntimeException error){if(reported.compareAndSet(false,true))plugin.getLogger().log(java.util.logging.Level.SEVERE,"Ardent heat update failed",error);}
        finally{if(isActiveFor(player)&&effects.has(player.getUniqueId(),EFFECT)&&hungry(player.getFoodLevel(),player.getSaturation())){effects.endArdentHeat(player);if(remaining>1)hunger(player);}}
    }
    private static void hunger(Player player){player.addPotionEffect(new PotionEffect(PotionEffectType.HUNGER,600,0));}
    private static void wear(Player player,ServerPlayer actor,Level level){
        var slots=new ArrayList<EquipmentSlot>(4);for(EquipmentSlot slot:ARMOR_SLOTS)if(!actor.getItemBySlot(slot).isEmpty())slots.add(slot);
        if(!slots.isEmpty()){
            EquipmentSlot selected=slots.get(level.getRandom().nextInt(slots.size()));
            ItemStack armor=actor.getItemBySlot(selected);
            if(armor.isDamageableItem())armor.hurtAndBreak(1,actor,selected);
        }else{
            var data=player.getPersistentDataContainer();int count=nextCollision(data.getOrDefault(COLLISIONS,PersistentDataType.INTEGER,0));data.set(COLLISIONS,PersistentDataType.INTEGER,count);
            if(count==0)player.damage(1,DamageSource.builder(DamageType.GENERIC).build());
        }
    }
    @Override public void close(){if(closed)return;closed=true;try{respawn.close();}finally{HandlerList.unregisterAll(this);CraftEngine.instance().packManager().unregisterConfigSectionParser(this);}}
}
