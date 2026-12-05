package ict.minesunshineone.tavern.item;

import ict.minesunshineone.kaleidoscope.block.entity.render.ItemDisplaySlots;
import ict.minesunshineone.kaleidoscope.util.Items;
import ict.minesunshineone.tavern.plugin.KaleidoscopeTavernPlugin;
import ict.minesunshineone.tavern.recipe.StringLightRules;
import com.destroystokyo.paper.event.entity.EntityAddToWorldEvent;
import com.destroystokyo.paper.event.entity.EntityRemoveFromWorldEvent;
import io.papermc.paper.event.entity.EntityEquipmentChangedEvent;
import io.papermc.paper.event.player.PlayerTrackEntityEvent;
import io.papermc.paper.event.player.PlayerUntrackEntityEvent;
import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import net.momirealms.craftengine.bukkit.api.BukkitAdaptor;
import net.momirealms.craftengine.bukkit.util.ItemStackUtils;
import net.momirealms.craftengine.core.world.BlockPos;
import net.momirealms.craftengine.proxy.bukkit.craftbukkit.entity.CraftEntityProxy;
import org.bukkit.*;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.player.*;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.MainHand;
import org.joml.Vector3f;
import org.joml.Quaternionf;
import java.lang.reflect.*;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;

/** Only wearers tick. CE virtual displays reuse cached packets and never become server entities. */
public final class WornStringLights implements Listener,AutoCloseable {
    private final class Wear {
        final LivingEntity actor;final UUID id,world;final Object nativeActor;
        final Map<UUID,net.momirealms.craftengine.core.entity.player.Player> viewers=new ConcurrentHashMap<>();
        volatile ItemDisplaySlots slots;volatile ScheduledTask task;
        volatile net.momirealms.craftengine.core.item.Item item;
        BlockPos anchor;
        Wear(LivingEntity actor){this.actor=actor;id=actor.getUniqueId();world=actor.getWorld().getUID();nativeActor=CraftEntityProxy.INSTANCE.getEntity(actor);}
    }
    private final KaleidoscopeTavernPlugin plugin;
    private final Map<UUID,Wear> wearing=new ConcurrentHashMap<>();
    private final AtomicBoolean reported=new AtomicBoolean();
    private final Method scale,flight,bedOrientation,eyeHeight,removed,swingProgress,currentSwing,swingHand,skinPart;
    private final Field death;
    private final Object standing,offHand,cape;
    private volatile boolean closed;
    public WornStringLights(KaleidoscopeTavernPlugin plugin){
        this.plugin=plugin;
        try{Class<?> living=Class.forName("net.minecraft.world.entity.LivingEntity"),pose=Class.forName("net.minecraft.world.entity.Pose"),entity=Class.forName("net.minecraft.world.entity.Entity");scale=living.getMethod("getScale");flight=living.getMethod("getFallFlyingTicks");death=living.getField("deathTime");bedOrientation=living.getMethod("getBedOrientation");standing=pose.getField("STANDING").get(null);eyeHeight=entity.getMethod("getEyeHeight",pose);removed=entity.getMethod("isRemoved");swingProgress=living.getMethod("getSwingAnimation",float.class);currentSwing=living.getMethod("getCurrentSwing");swingHand=currentSwing.getReturnType().getMethod("hand");offHand=Class.forName("net.minecraft.world.InteractionHand").getField("OFF_HAND").get(null);Class<?> part=Class.forName("net.minecraft.world.entity.player.PlayerModelPart");cape=part.getField("CAPE").get(null);skinPart=Class.forName("net.minecraft.world.entity.player.Player").getMethod("isModelPartShown",part);}catch(ReflectiveOperationException error){throw new IllegalStateException("Cannot bind source worn-light pose",error);}
    }
    private boolean active(Wear wear){return !closed&&plugin.isEnabled()&&wearing.get(wear.id)==wear;}
    private static boolean humanoid(LivingEntity actor){return actor instanceof Player||actor instanceof ArmorStand;}
    public void start(){
        Bukkit.getPluginManager().registerEvents(this,plugin);
        for(World world:Bukkit.getWorlds())for(Chunk chunk:world.getLoadedChunks()){int x=chunk.getX(),z=chunk.getZ();Bukkit.getRegionScheduler().execute(plugin,world,x,z,()->{if(closed||!world.isChunkLoaded(x,z))return;for(Entity entity:world.getChunkAt(x,z).getEntities())if(entity instanceof LivingEntity living&&Bukkit.isOwnedByCurrentRegion(living))watch(living);});}
    }
    private void watch(LivingEntity actor){
        if(closed||!plugin.isEnabled()||!humanoid(actor)||!Bukkit.isOwnedByCurrentRegion(actor)||!actor.isValid())return;
        var equipment=actor.getEquipment();var stack=equipment==null?null:equipment.getChestplate();Wear old=wearing.get(actor.getUniqueId());
        if(stack==null||stack.isEmpty()||!StringLightRules.light(Items.id(stack))){if(old!=null&&old.actor==actor)retire(old);return;}
        if(old!=null&&old.actor==actor&&old.world.equals(actor.getWorld().getUID())&&old.nativeActor==CraftEntityProxy.INSTANCE.getEntity(actor)){old.item=ItemStackUtils.wrap(stack).copy();if(old.viewers.isEmpty())seed(old);if(!old.viewers.isEmpty())ensureTick(old);return;}
        var wear=new Wear(actor);wear.item=ItemStackUtils.wrap(stack).copy();
        synchronized(wearing){if(closed)return;old=wearing.put(wear.id,wear);}if(old!=null)retire(old);
        seed(wear);if(!wear.viewers.isEmpty())ensureTick(wear);
    }
    private void ensureTick(Wear wear){if(!active(wear)||wear.task!=null)return;wear.task=wear.actor.getScheduler().runAtFixedRate(plugin,task->tick(wear),()->retire(wear),1,1);if(wear.task==null)retire(wear);else if(!active(wear))wear.task.cancel();}
    private void seed(Wear wear){
        for(Player viewer:wear.actor.getTrackedBy()){var user=BukkitAdaptor.adapt(viewer);if(user!=null)wear.viewers.put(viewer.getUniqueId(),user);}
        // shortcut: vanilla does not synchronize F5 camera mode; self displays also reach first-person rendering.
        if(wear.actor instanceof Player player){var user=BukkitAdaptor.adapt(player);if(user!=null)wear.viewers.put(player.getUniqueId(),user);}
    }
    private void tick(Wear wear){
        if(!active(wear)||!wear.actor.isValid()||!wear.actor.getWorld().getUID().equals(wear.world)||CraftEntityProxy.INSTANCE.getEntity(wear.actor)!=wear.nativeActor){retire(wear);return;}
        if(wear.viewers.isEmpty()){if(wear.slots!=null)wear.slots.deactivate();wear.slots=null;wear.anchor=null;wear.task.cancel();wear.task=null;return;}
        try{
            var at=wear.actor.getLocation();BlockPos next=new BlockPos(at.getBlockX(),at.getBlockY(),at.getBlockZ());
            boolean created=false;
            if(wear.anchor==null||Math.abs(next.x()-wear.anchor.x())>8||Math.abs(next.y()-wear.anchor.y())>8||Math.abs(next.z()-wear.anchor.z())>8){
                if(wear.slots!=null)wear.slots.deactivate();wear.anchor=next;wear.slots=new ItemDisplaySlots(plugin,next,1,1,4f);created=true;if(!active(wear)){wear.slots.deactivate();return;}
            }
            Object nativeActor=CraftEntityProxy.INSTANCE.getEntity(wear.actor);Pose pose=wear.actor.getPose();
            // Shift also descends in creative flight; it must not lower a standing torso.
            boolean crouch=pose==Pose.SNEAKING;float rootPitch=0,extraYaw=0;
            boolean swim=pose==Pose.SWIMMING;
            if(swim)rootPitch=(float)Math.toRadians(-90-(wear.actor.isInWater()?at.getPitch():0));
            if(pose==Pose.FALL_FLYING){float ticks=((Number)flight.invoke(nativeActor)).floatValue();rootPitch=(float)Math.toRadians(-90-at.getPitch())*Math.min(1,ticks*ticks/100f);var velocity=wear.actor.getVelocity();var look=at.getDirection();double a=velocity.getX()*velocity.getX()+velocity.getZ()*velocity.getZ(),b=look.getX()*look.getX()+look.getZ()*look.getZ();if(a>0&&b>0)extraYaw=(float)(Math.signum(velocity.getX()*look.getZ()-velocity.getZ()*look.getX())*Math.acos(Math.clamp((velocity.getX()*look.getX()+velocity.getZ()*look.getZ())/Math.sqrt(a*b),-1,1)));}
            int deathTicks=death.getInt(nativeActor);float roll=deathTicks<=0?0:(float)Math.PI/2*Math.min(1,(float)Math.sqrt(Math.max(0,(deathTicks-1)/20f*1.6f)));
            int bed=-1;if(pose==Pose.SLEEPING){Object direction=bedOrientation.invoke(nativeActor);if(direction instanceof Enum<?> value)bed=switch(value.name()){case "SOUTH"->0;case "WEST"->1;case "NORTH"->2;case "EAST"->3;default->-1;};}
            float bodyX=crouch?.5f:0,bodyY=0,bodyZ=0,yaw=wear.actor.getBodyYaw();
            if(wear.actor instanceof Player player){
                float progress=((Number)swingProgress.invoke(nativeActor,1f)).floatValue();
                if(progress>0){var swing=currentSwing.invoke(nativeActor);if(swing!=null)bodyY=WornLightPose.attackBodyY(progress,player.getMainHand()==MainHand.LEFT,swingHand.invoke(swing)==offHand);}
            }
            if(wear.actor instanceof ArmorStand stand){var body=stand.getBodyPose();bodyX=(float)body.getX();bodyY=(float)body.getY();bodyZ=(float)body.getZ();yaw=at.getYaw();}
            boolean flipped=WornLightPose.upsideDownName(wear.actor.getName())&&(!(wear.actor instanceof Player)||Boolean.TRUE.equals(skinPart.invoke(nativeActor,cape)));
            float upside=flipped?(float)wear.actor.getHeight():0;
            float size=((Number)scale.invoke(nativeActor)).floatValue();
            if(!Float.isFinite(size)||size<=0)throw new IllegalArgumentException("Invalid worn-light entity scale");
            var input=new WornLightPose.Input(yaw,size,bodyX,bodyY,bodyZ,crouch,rootPitch,extraYaw,roll,bed,bed>=0?((Number)eyeHeight.invoke(nativeActor,standing)).floatValue():0,swim,upside);
            var matrix=WornLightPose.matrix(input);if(!matrix.isFinite())throw new IllegalArgumentException("Non-finite worn-light pose");var offset=matrix.getTranslation(new Vector3f()).add((float)(at.getX()-wear.anchor.x()-.5),(float)(at.getY()-wear.anchor.y()-.5),(float)(at.getZ()-wear.anchor.z()-.5));
            var light=wear.actor.getEyeLocation().getBlock();boolean burning=wear.actor.getFireTicks()>0||wear.actor.isVisualFire();
            int brightness=(burning?15:light.getLightFromBlocks())<<4|light.getLightFromSky()<<20;
            var appearance=new ItemDisplaySlots.Appearance(wear.item,matrix.getScale(new Vector3f()),matrix.getUnnormalizedRotation(new Quaternionf()).normalize(),(byte)5,brightness);
            boolean hidden=wear.actor instanceof Player player&&(player.getGameMode()==GameMode.SPECTATOR||plugin.effects()!=null&&plugin.effects().grassHidesModel(player));
            wear.slots.publish(hidden?List.of():List.of(new ItemDisplaySlots.Draw(appearance,offset)));
            if(created)for(var user:wear.viewers.values())if(wear.slots!=null&&active(wear))wear.slots.showIfAbsent(user);
        }catch(ReflectiveOperationException|RuntimeException|LinkageError error){retire(wear);if(reported.compareAndSet(false,true))plugin.getLogger().log(java.util.logging.Level.WARNING,"Worn light rendering stopped; equipped item retained",error);}
    }
    private void retire(Wear wear){wearing.remove(wear.id,wear);if(wear.task!=null)wear.task.cancel();if(wear.slots!=null)wear.slots.deactivate();wear.viewers.clear();}
    @EventHandler(priority=EventPriority.MONITOR) public void equipment(EntityEquipmentChangedEvent event){if(event.getEquipmentChanges().containsKey(EquipmentSlot.CHEST))watch(event.getEntity());}
    @EventHandler public void added(EntityAddToWorldEvent event){if(event.getEntity() instanceof LivingEntity actor)actor.getScheduler().run(plugin,task->watch(actor),null);}
    @EventHandler public void removed(EntityRemoveFromWorldEvent event){Wear wear=wearing.get(event.getEntity().getUniqueId());if(wear==null||wear.actor!=event.getEntity())return;try{if(Boolean.TRUE.equals(removed.invoke(wear.nativeActor)))retire(wear);}catch(ReflectiveOperationException error){if(reported.compareAndSet(false,true))plugin.getLogger().log(java.util.logging.Level.WARNING,"Cannot classify worn-light actor removal",error);}}
    @EventHandler public void changedWorld(PlayerChangedWorldEvent event){Wear wear=wearing.get(event.getPlayer().getUniqueId());if(wear!=null&&wear.actor==event.getPlayer())retire(wear);watch(event.getPlayer());}
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true) public void tracked(PlayerTrackEntityEvent event){Wear wear=wearing.get(event.getEntity().getUniqueId());if(wear==null||wear.actor!=event.getEntity())return;var viewer=event.getPlayer();wear.actor.getScheduler().run(plugin,task->{if(!active(wear)||Bukkit.getPlayer(viewer.getUniqueId())!=viewer||!wear.actor.getTrackedBy().contains(viewer))return;var user=BukkitAdaptor.adapt(viewer);if(user!=null){wear.viewers.put(viewer.getUniqueId(),user);ensureTick(wear);var slots=wear.slots;if(slots!=null)slots.showIfAbsent(user);}},null);}
    @EventHandler public void untracked(PlayerUntrackEntityEvent event){Wear wear=wearing.get(event.getEntity().getUniqueId());if(wear==null||wear.actor!=event.getEntity())return;UUID id=event.getPlayer().getUniqueId();var user=wear.viewers.get(id);var slots=wear.slots;if(user!=null&&user.platformPlayer()==event.getPlayer()&&wear.viewers.remove(id,user)&&slots!=null)slots.hide(user);}
    @EventHandler public void quit(PlayerQuitEvent event){UUID id=event.getPlayer().getUniqueId();Wear own=wearing.get(id);if(own!=null&&own.actor==event.getPlayer())retire(own);for(Wear wear:wearing.values()){var user=wear.viewers.get(id);if(user!=null&&user.platformPlayer()==event.getPlayer()&&wear.viewers.remove(id,user)&&wear.slots!=null)wear.slots.hide(user);}}
    @EventHandler public void reload(net.momirealms.craftengine.bukkit.api.event.CraftEngineReloadEvent event){for(Wear wear:wearing.values())wear.actor.getScheduler().run(plugin,task->watch(wear.actor),null);}
    @Override public void close(){List<Wear> old;synchronized(wearing){closed=true;old=List.copyOf(wearing.values());wearing.clear();}for(Wear wear:old)retire(wear);}
}
