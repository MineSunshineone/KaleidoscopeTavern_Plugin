package ict.minesunshineone.tavern.effect;

import ict.minesunshineone.kaleidoscope.plugin.AddonPlugin;
import ict.minesunshineone.kaleidoscope.effect.EffectEntities;
import net.momirealms.craftengine.proxy.bukkit.craftbukkit.entity.CraftEntityProxy;
import org.bukkit.*;
import org.bukkit.entity.*;
import org.bukkit.util.Vector;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;

/** Local pulses use the native typed spatial query; remote chunks run on their own Folia owner. */
final class ExperienceDrain implements AutoCloseable {
    static final String EFFECT="kaleidoscope_tavern:xp_drain";
    private static final class Scope {
        final Player actor;final World world;final UUID id;final AtomicBoolean reported=new AtomicBoolean();volatile long pulse;
        Scope(Player actor){this.actor=actor;world=actor.getWorld();id=actor.getUniqueId();}
    }
    private final AddonPlugin plugin;
    private final TavernEffects effects;
    private final ConcurrentMap<UUID,Scope> scopes=new ConcurrentHashMap<>();
    private volatile boolean closed;
    ExperienceDrain(AddonPlugin plugin,TavernEffects effects){this.plugin=plugin;this.effects=effects;}
    void changed(LivingEntity actor){
        if(closed||!(actor instanceof Player player)||!Bukkit.isOwnedByCurrentRegion(actor))return;
        if(!effects.has(player.getUniqueId(),EFFECT)){departed(actor);return;}
        UUID id=player.getUniqueId();var old=scopes.get(id);if(old!=null&&old.actor==player&&old.world==player.getWorld())return;
        var next=new Scope(player);scopes.put(id,next);if(closed)scopes.remove(id,next);
    }
    void departed(LivingEntity actor){scopes.computeIfPresent(actor.getUniqueId(),(id,scope)->scope.actor==actor?null:scope);}
    private boolean live(Scope scope,long pulse){return !closed&&plugin.isEnabled()&&scopes.get(scope.id)==scope&&scope.pulse==pulse&&effects.has(scope.id,EFFECT);}
    void tick(LivingEntity actor){
        if(closed||!(actor instanceof Player player)||!Bukkit.isOwnedByCurrentRegion(actor)||!effects.has(actor.getUniqueId(),EFFECT))return;
        changed(player);var scope=scopes.get(player.getUniqueId());if(scope==null)return;
        try{
            net.minecraft.world.entity.player.Player nativePlayer=(net.minecraft.world.entity.player.Player)CraftEntityProxy.INSTANCE.getEntity(player);
            // Source writes the native delay before testing the pulse. Bukkit's setter adds a
            // PLUGIN cooldown event, which is not part of either this reset or the natural pickup.
            nativePlayer.takeXpDelay=0;
            // CraftEntity's totalEntityAge is persisted, unlike the source's per-player tickCount.
            if(nativePlayer.tickCount%ExperienceDrainRules.INTERVAL!=0)return;
            long pulse=++scope.pulse;var point=player.getLocation();var area=player.getBoundingBox().expand(ExperienceDrainRules.RADIUS);
            EffectEntities.visit(plugin,player,area,net.minecraft.world.entity.ExperienceOrb.class,ExperienceOrb.class,()->live(scope,pulse),orb->process(scope,pulse,point,orb)).whenComplete((ignored,error)->{if(error!=null)report(scope,error);});
        }catch(RuntimeException error){report(scope,error);}
    }
    private void process(Scope scope,long pulse,Location snapshot,ExperienceOrb orb){
        if(!live(scope,pulse)||!Bukkit.isOwnedByCurrentRegion(orb)||!orb.isValid()||orb.isDead()||orb.getWorld()!=scope.world)return;
        try{
            boolean shared=Bukkit.isOwnedByCurrentRegion(scope.actor);Location feet=snapshot;if(shared){if(scope.actor.getWorld()!=scope.world)return;feet=scope.actor.getLocation();}
            var position=orb.getLocation();var pull=ExperienceDrainRules.pull(feet.getX(),feet.getY(),feet.getZ(),position.getX(),position.getY(),position.getZ());if(!live(scope,pulse))return;
            if(pull.touch()&&shared){
                net.minecraft.world.entity.player.Player nativePlayer=(net.minecraft.world.entity.player.Player)CraftEntityProxy.INSTANCE.getEntity(scope.actor);
                ((net.minecraft.world.entity.ExperienceOrb)CraftEntityProxy.INSTANCE.getEntity(orb)).playerTouch(nativePlayer);
                if(Bukkit.isOwnedByCurrentRegion(scope.actor))nativePlayer.takeXpDelay=0;
            }
            else orb.setVelocity(new Vector(pull.x(),pull.y(),pull.z()));
        }catch(RuntimeException error){report(scope,error);}
    }
    private void report(Scope scope,Throwable error){if(scope.reported.compareAndSet(false,true))plugin.getLogger().log(java.util.logging.Level.SEVERE,"XP attraction pulse failed; preserving native orbs",error);}
    @Override public void close(){closed=true;scopes.clear();}
}
