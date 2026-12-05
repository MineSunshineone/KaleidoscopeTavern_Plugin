package ict.minesunshineone.tavern.item;

import ict.minesunshineone.kaleidoscope.util.Items;
import ict.minesunshineone.tavern.block.entity.ShakerController;
import ict.minesunshineone.tavern.plugin.KaleidoscopeTavernPlugin;
import ict.minesunshineone.tavern.recipe.CocktailIngredients;
import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.*;
import net.momirealms.craftengine.bukkit.api.BukkitAdaptor;
import net.momirealms.craftengine.core.plugin.CraftEngine;
import net.momirealms.craftengine.core.world.BlockPos;
import net.momirealms.craftengine.proxy.bukkit.craftbukkit.entity.CraftEntityProxy;
import org.bukkit.*;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.player.*;
import org.bukkit.inventory.ItemStack;
import java.lang.reflect.Method;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;

/** Source material colors and rhombus art, shown without changing device or item data. */
public final class ShakerOverlay implements Listener,AutoCloseable {
    // shortcut: vanilla action-bar anchor and five-tick sampling; exact source screen coordinates need client GUI support.
    private static final net.kyori.adventure.key.Key FONT=net.kyori.adventure.key.Key.key("kaleidoscope_tavern:shaker_ingredients");
    private static final class View {
        final Player player;ScheduledTask task;Component last=Component.empty();boolean shown;int ticks;
        View(Player player){this.player=player;}
    }
    private final KaleidoscopeTavernPlugin plugin;
    private final Map<UUID,View> views=new ConcurrentHashMap<>();
    private final AtomicBoolean reported=new AtomicBoolean();
    private final Method pickable,spectator,rootVehicle;
    private volatile boolean closed;
    public ShakerOverlay(KaleidoscopeTavernPlugin plugin){
        this.plugin=plugin;
        try{Class<?> entity=Class.forName("net.minecraft.world.entity.Entity");pickable=entity.getMethod("isPickable");spectator=entity.getMethod("isSpectator");rootVehicle=entity.getMethod("getRootVehicle");}
        catch(ReflectiveOperationException error){throw new IllegalStateException("Cannot bind shaker overlay targeting",error);}
    }
    public void start(){Bukkit.getPluginManager().registerEvents(this,plugin);for(Player player:Bukkit.getOnlinePlayers())watch(player);}
    @EventHandler public void join(PlayerJoinEvent event){watch(event.getPlayer());}
    @EventHandler public void quit(PlayerQuitEvent event){View view=views.get(event.getPlayer().getUniqueId());if(view!=null&&view.player==event.getPlayer())retire(view);}
    private void watch(Player player){
        View view=new View(player),old;
        synchronized(views){if(closed)return;old=views.put(player.getUniqueId(),view);}
        if(old!=null)retire(old);
        view.task=player.getScheduler().runAtFixedRate(plugin,task->tick(view),()->retire(view),1,5);
        if(view.task==null||closed||views.get(player.getUniqueId())!=view)retire(view);
    }
    private void tick(View view){
        Player player=view.player;
        if(closed||!plugin.isEnabled()||views.get(player.getUniqueId())!=view||Bukkit.getPlayer(player.getUniqueId())!=player){retire(view);return;}
        if(!Bukkit.isOwnedByCurrentRegion(player))return;
        try{
            // The active shaker already owns this action-bar channel for its timing marker.
            if(player.hasActiveItem()&&ShakerData.shaker(player.getActiveItem())){view.shown=false;view.last=Component.empty();return;}
            Component next=player.isDead()||player.getGameMode()==GameMode.SPECTATOR||CraftEngine.instance().isReloading()?Component.empty():target(player);
            if(next==null)next=Component.empty();view.ticks+=5;
            if(!next.equals(view.last)||!next.equals(Component.empty())&&view.ticks>=20){player.sendActionBar(next);view.ticks=0;}
            view.last=next;view.shown=!next.equals(Component.empty());
        }catch(ReflectiveOperationException|RuntimeException|LinkageError error){retire(view);if(reported.compareAndSet(false,true))plugin.getLogger().log(java.util.logging.Level.WARNING,"Shaker material overlay stopped for this viewer",error);}
    }
    private Component target(Player player)throws ReflectiveOperationException{
        double blocks=player.getAttribute(Attribute.BLOCK_INTERACTION_RANGE).getValue(),entities=player.getAttribute(Attribute.ENTITY_INTERACTION_RANGE).getValue(),range=Math.max(blocks,entities);
        if(!Double.isFinite(range)||range<=0||range>64||blocks<=0)return null;
        var eye=player.getEyeLocation();var direction=eye.getDirection();var end=eye.clone().add(direction.clone().multiply(range));var world=player.getWorld();
        int minX=(int)Math.floor(Math.min(eye.getX(),end.getX())-1)>>4,maxX=(int)Math.floor(Math.max(eye.getX(),end.getX())+1)>>4,minZ=(int)Math.floor(Math.min(eye.getZ(),end.getZ())-1)>>4,maxZ=(int)Math.floor(Math.max(eye.getZ(),end.getZ())+1)>>4;
        if(!Bukkit.isOwnedByCurrentRegion(world,minX,minZ,maxX,maxZ))return null;
        for(int x=minX;x<=maxX;x++)for(int z=minZ;z<=maxZ;z++)if(!world.isChunkLoaded(x,z))return null;
        var hit=world.rayTraceBlocks(eye,direction,blocks,FluidCollisionMode.NEVER,false);if(hit==null||hit.getHitBlock()==null)return null;
        var block=hit.getHitBlock();var storage=BukkitAdaptor.adapt(world).storageWorld();var entity=storage==null?null:storage.getBlockEntityAtIfLoaded(new BlockPos(block.getX(),block.getY(),block.getZ()));
        var shaker=entity==null||!entity.isValid()?null:entity.controller.get(ShakerController.class,0);if(shaker==null)return null;
        Object vehicle=rootVehicle.invoke(CraftEntityProxy.INSTANCE.getEntity(player));
        var obstruction=entities<=0?null:world.rayTraceEntities(eye,direction,entities,0,actor->actor!=player&&selectable(actor,vehicle));
        if(obstruction!=null&&obstruction.getHitPosition().distanceSquared(eye.toVector())<hit.getHitPosition().distanceSquared(eye.toVector()))return null;
        return shaker.ingredientHint();
    }
    private boolean selectable(Entity actor,Object vehicle){
        if(!Bukkit.isOwnedByCurrentRegion(actor))return false;
        try{Object raw=CraftEntityProxy.INSTANCE.getEntity(actor);return rootVehicle.invoke(raw)!=vehicle&&(boolean)pickable.invoke(raw)&&!(boolean)spectator.invoke(raw);}
        catch(ReflectiveOperationException error){throw new IllegalStateException(error);}
    }
    public static Component ingredients(List<ItemStack> items,CocktailIngredients definitions){
        Component result=Component.empty();
        for(var item:items){if(!result.equals(Component.empty()))result=result.append(Component.text("\ue001").font(FONT));
            var definition=definitions.get(Items.id(item));result=result.append(material(item.effectiveName(),definition==null?-1:definition.color()));}
        return result;
    }
    // Source defaults all have color tags; uncolored operator additions fall back to their names.
    static Component material(Component name,int color){return color<0?name.color(NamedTextColor.GRAY):Component.text("\ue000").font(FONT).color(TextColor.color(color)).shadowColor(ShadowColor.none());}
    private void retire(View view){
        views.remove(view.player.getUniqueId(),view);var task=view.task;if(task!=null)task.cancel();
        if(!view.shown)return;view.shown=false;
        Runnable clear=()->{if(!views.containsKey(view.player.getUniqueId())&&Bukkit.getPlayer(view.player.getUniqueId())==view.player)view.player.sendActionBar(Component.empty());};
        if(Bukkit.isOwnedByCurrentRegion(view.player))clear.run();else{var ce=Bukkit.getPluginManager().getPlugin("CraftEngine");if(ce!=null&&ce.isEnabled())try{view.player.getScheduler().run(ce,ignored->clear.run(),null);}catch(org.bukkit.plugin.IllegalPluginAccessException stopped){ }}
    }
    @Override public void close(){List<View> old;synchronized(views){closed=true;old=List.copyOf(views.values());views.clear();}HandlerList.unregisterAll(this);for(var view:old)retire(view);}
}
