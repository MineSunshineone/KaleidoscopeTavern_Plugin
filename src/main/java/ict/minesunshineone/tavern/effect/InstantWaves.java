package ict.minesunshineone.tavern.effect;

import ict.minesunshineone.kaleidoscope.effect.EffectEntities;
import ict.minesunshineone.kaleidoscope.plugin.AddonPlugin;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageSources;
import net.minecraft.world.phys.Vec3;
import net.momirealms.craftengine.bukkit.plugin.BukkitCraftEngine;
import net.momirealms.craftengine.libraries.antigrieflib.*;
import net.momirealms.craftengine.proxy.bukkit.craftbukkit.entity.CraftEntityProxy;
import org.bukkit.*;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.player.*;
import org.bukkit.event.world.EntitiesUnloadEvent;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Vector;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import java.util.function.*;

/** One source snapshot per instant cast; entity actions and protection execute on the target owner. */
final class InstantWaves implements Listener,AutoCloseable {
    private static final net.kyori.adventure.text.Component GRUMM=net.kyori.adventure.text.Component.text("Grumm");
    private static final class Cast {
        final LivingEntity actor;final UUID id;final World world;final Location origin;final BoundingBox area;final AntiGriefLib protection;
        final AtomicReference<CompletableFuture<Player>> subject=new AtomicReference<>();final AtomicBoolean reported=new AtomicBoolean();
        Cast(LivingEntity actor,double radius){this.actor=actor;id=actor.getUniqueId();world=actor.getWorld();origin=actor.getLocation();area=actor.getBoundingBox().expand(radius);protection=BukkitCraftEngine.instance().antiGriefProvider();}
    }
    private final AddonPlugin plugin;
    private final Set<Cast> casts=ConcurrentHashMap.newKeySet();
    private volatile boolean closed;
    InstantWaves(AddonPlugin plugin){this.plugin=plugin;Bukkit.getPluginManager().registerEvents(this,plugin);}
    private boolean active(Cast cast){return !closed&&plugin.isEnabled()&&casts.contains(cast);}
    private boolean target(Cast cast,LivingEntity target){return active(cast)&&Bukkit.isOwnedByCurrentRegion(target)&&target.isValid()&&!target.isDead()&&target.getWorld()==cast.world&&cast.area.overlaps(target.getBoundingBox());}
    private Cast begin(LivingEntity actor,double radius){if(closed||!plugin.isEnabled()||!Bukkit.isOwnedByCurrentRegion(actor)||!actor.isValid()||actor.isDead())return null;var cast=new Cast(actor,radius);casts.add(cast);if(closed){casts.remove(cast);return null;}return cast;}
    void upsideDown(LivingEntity actor){
        Cast cast=begin(actor,16);if(cast==null)return;
        try{EffectEntities.visitAsync(plugin,actor,cast.area,net.minecraft.world.entity.Mob.class,Mob.class,()->active(cast),mob->permit(cast,mob,Flag.INTERACT_ENTITY,target->{target.customName(GRUMM);target.setCustomNameVisible(false);})).whenComplete((ignored,error)->{if(error!=null)report(cast,error);casts.remove(cast);});}
        catch(RuntimeException|LinkageError error){casts.remove(cast);report(cast,error);}
    }
    void shriek(LivingEntity actor){
        Cast cast=begin(actor,32);if(cast==null)return;
        try{
            net.minecraft.world.entity.LivingEntity nativeActor=(net.minecraft.world.entity.LivingEntity)CraftEntityProxy.INSTANCE.getEntity(actor);
            Vec3 eye=nativeActor.getEyePosition(),look=nativeActor.getLookAngle();
            DamageSources sources=nativeActor.level().damageSources();
            var ray=new ShriekRay(eye.x,eye.y,eye.z,look.x,look.y,look.z,ShriekRay.damage(nativeActor.getHealth()));
            cast.world.playSound(cast.origin,"minecraft:entity.warden.sonic_boom",SoundCategory.PLAYERS,1,1);
            EffectEntities.visitAsync(plugin,actor,cast.area,net.minecraft.world.entity.LivingEntity.class,LivingEntity.class,()->active(cast),target->{
                if(target.getUniqueId().equals(cast.id))return CompletableFuture.completedFuture(null);
                return permit(cast,target,Flag.DAMAGE_ENTITY,victim->{
                    if(actor instanceof Player&&victim instanceof Player&&!cast.world.getPVP())return;
                    var point=victim.getLocation();
                    net.minecraft.world.entity.LivingEntity nativeTarget=(net.minecraft.world.entity.LivingEntity)CraftEntityProxy.INSTANCE.getEntity(victim);
                    if(!ray.hits(point.getX(),point.getY(),point.getZ(),nativeTarget.getBbHeight(),nativeTarget.getBbWidth()))return;
                    DamageSource source=sources.sonicBoom(nativeActor);
                    nativeTarget.lastDamageCancelled=false;
                    boolean accepted=nativeTarget.hurtServer((ServerLevel)nativeTarget.level(),source,ray.damage());
                    // A rejected hit still pushes in the source; distinguish event cancellation from immunity/iframes.
                    if(active(cast)&&Bukkit.isOwnedByCurrentRegion(victim)&&victim.isValid()&&victim.getWorld()==cast.world&&(accepted||!nativeTarget.lastDamageCancelled))victim.setVelocity(victim.getVelocity().add(ray.impulse()));
                });
            }).handle((ignored,error)->{if(error!=null)report(cast,error);return (Void)null;}).thenCompose(ignored->onActor(cast,()->{
                var position=new Vector(ray.x(),ray.y(),ray.z());var step=new Vector(ray.dx()*2,ray.dy()*2,ray.dz()*2);
                for(int index=0;index<16;index++){position.add(step);cast.world.spawnParticle(Particle.SONIC_BOOM,position.getX(),position.getY(),position.getZ(),1,0,0,0,0);}
            })).whenComplete((ignored,error)->{if(error!=null)report(cast,error);casts.remove(cast);});
        }catch(RuntimeException|LinkageError error){casts.remove(cast);report(cast,error);}
    }
    private CompletableFuture<Void> permit(Cast cast,LivingEntity entity,Flag<Entity> flag,Consumer<LivingEntity> action){
        if(!target(cast,entity))return CompletableFuture.completedFuture(null);
        if(!(cast.actor instanceof Player player)||cast.protection.providers().length==0){action.accept(entity);return CompletableFuture.completedFuture(null);}
        if(Bukkit.isOwnedByCurrentRegion(player)){
            if(player.isValid()&&!player.isDead()&&player.getWorld()==cast.world&&cast.protection.test(player,flag,entity)&&target(cast,entity))action.accept(entity);
            return CompletableFuture.completedFuture(null);
        }
        return subject(cast,player).thenCompose(subject->subject==null?CompletableFuture.completedFuture(null):onTarget(cast,entity,()->{if(cast.protection.test(subject,flag,entity)&&target(cast,entity))action.accept(entity);}));
    }
    private CompletableFuture<Player> subject(Cast cast,Player actor){
        var existing=cast.subject.get();if(existing!=null)return existing;var result=new CompletableFuture<Player>();if(!cast.subject.compareAndSet(null,result))return cast.subject.get();
        Runnable capture=()->{try{result.complete(active(cast)&&Bukkit.isOwnedByCurrentRegion(actor)&&actor.isValid()&&!actor.isDead()&&actor.getWorld()==cast.world?PermissionSubject.capture(actor,cast.origin,error->report(cast,error)):null);}catch(RuntimeException|LinkageError error){result.completeExceptionally(error);}};
        try{if(Bukkit.isOwnedByCurrentRegion(actor))capture.run();else if(actor.getScheduler().run(plugin,task->capture.run(),()->result.complete(null))==null)result.complete(null);}catch(RuntimeException error){result.completeExceptionally(error);}return result;
    }
    private CompletableFuture<Void> onTarget(Cast cast,LivingEntity entity,Runnable action){
        return schedule(entity,()->{if(target(cast,entity))action.run();});
    }
    private CompletableFuture<Void> onActor(Cast cast,Runnable action){
        return schedule(cast.actor,()->{if(active(cast)&&cast.actor.isValid()&&!cast.actor.isDead()&&cast.actor.getWorld()==cast.world)action.run();});
    }
    private CompletableFuture<Void> schedule(LivingEntity entity,Runnable action){
        var result=new CompletableFuture<Void>();Runnable run=()->{try{action.run();result.complete(null);}catch(RuntimeException|LinkageError error){result.completeExceptionally(error);}};
        try{if(Bukkit.isOwnedByCurrentRegion(entity))run.run();else if(entity.getScheduler().run(plugin,task->run.run(),()->result.complete(null))==null)result.complete(null);}catch(RuntimeException error){result.completeExceptionally(error);}return result;
    }
    private void forget(LivingEntity actor){casts.removeIf(cast->cast.actor==actor);}
    void departed(LivingEntity actor){forget(actor);}
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true) public void death(EntityDeathEvent event){forget(event.getEntity());}
    @EventHandler(priority=EventPriority.MONITOR) public void quit(PlayerQuitEvent event){forget(event.getPlayer());}
    @EventHandler(priority=EventPriority.MONITOR) public void world(PlayerChangedWorldEvent event){forget(event.getPlayer());}
    @EventHandler(priority=EventPriority.MONITOR) public void unload(EntitiesUnloadEvent event){if(!casts.isEmpty())for(var entity:event.getEntities())if(entity instanceof LivingEntity actor)forget(actor);}
    private void report(Cast cast,Throwable error){if(!closed&&cast.reported.compareAndSet(false,true))plugin.getLogger().log(java.util.logging.Level.SEVERE,"Instant tavern wave failed",error);}
    @Override public void close(){closed=true;casts.clear();HandlerList.unregisterAll(this);}
}
