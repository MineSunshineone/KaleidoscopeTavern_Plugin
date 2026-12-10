package ict.minesunshineone.tavern.effect;

import ict.minesunshineone.kaleidoscope.plugin.AddonPlugin;
import net.momirealms.craftengine.proxy.bukkit.craftbukkit.entity.CraftEntityProxy;
import org.bukkit.Bukkit;
import org.bukkit.entity.LivingEntity;
import org.bukkit.event.*;
import org.bukkit.event.entity.EntityDeathEvent;
import java.util.concurrent.atomic.AtomicBoolean;

/** A kill earns its healing while the effect is present, including its last visible tick. */
final class BloodyMary implements Listener,AutoCloseable {
    static final String EFFECT="kaleidoscope_tavern:bloody_mary";
    private final AddonPlugin plugin;
    private final TavernEffects effects;
    private final AtomicBoolean reported=new AtomicBoolean();
    private volatile boolean closed;
    BloodyMary(AddonPlugin plugin,TavernEffects effects){this.plugin=plugin;this.effects=effects;Bukkit.getPluginManager().registerEvents(this,plugin);}
    static int amount(float maximum){return (int)Math.floor(maximum/3.0f);}
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true) public void death(EntityDeathEvent event){
        if(closed||!plugin.isEnabled()||!Bukkit.isOwnedByCurrentRegion(event.getEntity())||!(event.getDamageSource().getCausingEntity() instanceof LivingEntity killer)||killer==event.getEntity()||!effects.has(killer.getUniqueId(),EFFECT))return;
        try{
            int amount=amount(((net.minecraft.world.entity.LivingEntity)CraftEntityProxy.INSTANCE.getEntity(event.getEntity())).getMaxHealth());if(amount<=0)return;
            if(Bukkit.isOwnedByCurrentRegion(killer))heal(killer,amount);
            else killer.getScheduler().run(plugin,task->{if(!event.isCancelled())heal(killer,amount);},null);
        }catch(RuntimeException error){report(error);}
    }
    private void heal(LivingEntity killer,int amount){
        if(closed||!plugin.isEnabled()||!Bukkit.isOwnedByCurrentRegion(killer)||!killer.isValid()||killer.isDead())return;
        try{((net.minecraft.world.entity.LivingEntity)CraftEntityProxy.INSTANCE.getEntity(killer)).heal((float)amount);}catch(RuntimeException error){report(error);}
    }
    private void report(Throwable error){if(!closed&&reported.compareAndSet(false,true))plugin.getLogger().log(java.util.logging.Level.SEVERE,"Bloody Mary healing failed",error);}
    @Override public void close(){closed=true;HandlerList.unregisterAll(this);}
}
