package ict.minesunshineone.tavern.effect;

import net.kaleidoscope.lib.plugin.RetainingSectionParser;

import com.destroystokyo.paper.event.block.BlockDestroyEvent;
import net.kaleidoscope.lib.plugin.AddonPlugin;
import net.momirealms.craftengine.bukkit.api.CraftEngineBlocks;
import net.momirealms.craftengine.bukkit.plugin.BukkitCraftEngine;
import net.momirealms.craftengine.bukkit.util.BlockStateUtils;
import net.momirealms.craftengine.core.pack.Pack;
import net.momirealms.craftengine.core.plugin.CraftEngine;
import net.momirealms.craftengine.core.plugin.config.*;
import net.momirealms.craftengine.core.plugin.config.lifecycle.*;
import net.momirealms.craftengine.core.util.Key;
import net.momirealms.craftengine.libraries.antigrieflib.Flag;
import net.momirealms.craftengine.proxy.minecraft.world.entity.EntityProxy;
import org.bukkit.*;
import org.bukkit.block.*;
import org.bukkit.block.data.BlockData;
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
    record Rules(Set<Key> ids,Set<Key> tags){ }
    record Offset(int x,int y,int z){ }
    private static final class AbilityBreak extends BlockBreakEvent {
        boolean explicitExperience;
        AbilityBreak(Block block,Player player){super(block,player);}
        @Override public void setExpToDrop(int amount){super.setExpToDrop(amount);explicitExperience=true;}
    }
    private final class Destruction {
        final AbilityBreak event;final BlockState before;final World world;final int ox,oy,oz;final BlockFace facing;final Rules rules;final Location probe;
        BlockDestroyEvent nativeEvent;
        Object captureToken;final List<Object> drops=new ArrayList<>();boolean capturing;
        Destruction(AbilityBreak event,BlockState before,World world,int ox,int oy,int oz,BlockFace facing,Rules rules,Location probe){this.event=event;this.before=before;this.world=world;this.ox=ox;this.oy=oy;this.oz=oz;this.facing=facing;this.rules=rules;this.probe=probe;}
        boolean valid(){return current(event.getPlayer(),world,ox,oy,oz,facing,rules,probe)&&Bukkit.isOwnedByCurrentRegion(before.getWorld(),before.getX()>>4,before.getZ()>>4)&&before.getBlockData().equals(before.getBlock().getBlockData());}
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
        if(block.getType().isAir())return false;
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
    private boolean current(Player player,World world,int ox,int oy,int oz,BlockFace facing,Rules rules,Location probe){
        if(!isActiveFor(player)||this.rules!=rules||CraftEngine.instance().isReloading()||!player.isOnline()||!player.isSprinting()||!effects.has(player.getUniqueId(),EFFECT))return false;
        player.getLocation(probe);
        return probe.getWorld()==world&&probe.getBlockX()==ox&&probe.getBlockY()==oy&&probe.getBlockZ()==oz&&player.getFacing()==facing;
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
        frame.captureToken=EffectCompatBridge.INSTANCE.beginCaptureDrops(frame.before.getWorld(),frame.drops);frame.capturing=true;
    }
    private boolean breakBlock(Player player,World world,Block block,int ox,int oy,int oz,BlockFace facing,Rules rules,Location probe){
        BlockState before=block.getState();var event=new AbilityBreak(block,player);var frame=new Destruction(event,before,world,ox,oy,oz,facing,rules,probe);
        if(!BukkitCraftEngine.instance().antiGriefProvider().test(player,Flag.BREAK,block.getLocation())||!frame.valid())return false;
        if(!event.callEvent()||!frame.valid())return false;
        var previous=destruction.get();boolean changed;destruction.set(frame);
        try{changed=EffectCompatBridge.INSTANCE.destroyBlock(world,player,block.getX(),block.getY(),block.getZ(),event.isDropItems());}
        finally{if(previous==null)destruction.remove();else destruction.set(previous);if(frame.capturing)EffectCompatBridge.INSTANCE.endCaptureDrops(world,frame.captureToken);}
        // Use CraftBukkit's capture pipeline so drop cancellation and ItemSpawnEvent retain their normal ordering.
        if(changed&&event.isDropItems())EffectCompatBridge.INSTANCE.handleBlockDropItemEvent(block,before,player,frame.drops);
        return changed;
    }
    void tick(Player player,int remaining){
        if(closed||!Bukkit.isOwnedByCurrentRegion(player))return;
        if(remaining<=1)hunger(player);
        if(!isActiveFor(player))return;
        try {
            if(player.isSprinting()&&!CraftEngine.instance().isReloading()){
                Location probe=player.getLocation();
                World world=probe.getWorld();
                int ox=probe.getBlockX(),oy=probe.getBlockY(),oz=probe.getBlockZ();
                BlockFace facing=player.getFacing();Rules rules=this.rules;
                int minY=world.getMinHeight(),maxY=world.getMaxHeight();
                boolean broke=false,recheck=false;
                for(Offset offset:FRONT.get(facing)){
                    if(recheck&&!current(player,world,ox,oy,oz,facing,rules,probe))break;
                    recheck=false;
                    int x=ox+offset.x,y=oy+offset.y,z=oz+offset.z;
                    if(y<minY||y>=maxY||!world.isChunkLoaded(x>>4,z>>4)||!Bukkit.isOwnedByCurrentRegion(world,x>>4,z>>4))continue;
                    // A ticking Folia region owns its adjacent chunk buffer; keep guards for unloaded or retiring state.
                    Block block=world.getBlockAt(x,y,z);
                    if(matches(block,rules)){
                        broke|=breakBlock(player,world,block,ox,oy,oz,facing,rules,probe);
                        recheck=true;
                    }
                }
                if(broke&&isOwnedAliveInWorld(player,world)){
                    EffectCompatBridge.INSTANCE.causeFoodExhaustion(player,1.2f);
                    if(isOwnedAliveInWorld(player,world))wear(player,world);
                }
            }
        }catch(RuntimeException error){if(reported.compareAndSet(false,true))plugin.getLogger().log(java.util.logging.Level.SEVERE,"Ardent heat update failed",error);}
        finally{if(isActiveFor(player)&&effects.has(player.getUniqueId(),EFFECT)&&hungry(player.getFoodLevel(),player.getSaturation())){effects.endArdentHeat(player);if(remaining>1)hunger(player);}}
    }
    private static void hunger(Player player){player.addPotionEffect(new PotionEffect(PotionEffectType.HUNGER,600,0));}
    private static void wear(Player player,World world){
        EffectCompatBridge.INSTANCE.wearRandomArmor(player,world,()->{
            var data=player.getPersistentDataContainer();int count=nextCollision(data.getOrDefault(COLLISIONS,PersistentDataType.INTEGER,0));data.set(COLLISIONS,PersistentDataType.INTEGER,count);
            if(count==0)player.damage(1,DamageSource.builder(DamageType.GENERIC).build());
        });
    }
    @Override public void close(){if(closed)return;closed=true;try{respawn.close();}finally{HandlerList.unregisterAll(this);CraftEngine.instance().packManager().unregisterConfigSectionParser(this);}}
}
