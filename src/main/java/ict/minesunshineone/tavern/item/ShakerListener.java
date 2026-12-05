package ict.minesunshineone.tavern.item;

import ict.minesunshineone.kaleidoscope.util.Items;
import ict.minesunshineone.kaleidoscope.util.PreparedPlayerOutput;
import ict.minesunshineone.tavern.plugin.KaleidoscopeTavernPlugin;
import ict.minesunshineone.tavern.recipe.MixologyRules;
import ict.minesunshineone.tavern.block.entity.ShakerController;
import net.momirealms.craftengine.bukkit.api.BukkitAdaptor;
import net.momirealms.craftengine.bukkit.api.CraftEngineBlocks;
import net.momirealms.craftengine.bukkit.util.ItemStackUtils;
import net.momirealms.craftengine.core.world.BlockPos;
import io.papermc.paper.event.player.PlayerStopUsingItemEvent;
import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import net.kyori.adventure.text.Component;
import org.bukkit.*;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.block.*;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.*;
import org.bukkit.inventory.*;
import org.bukkit.persistence.PersistentDataType;
import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.consumable.ItemUseAnimation;
import java.util.*;
import java.util.concurrent.*;

/** One lease per held shaker; contents are decoded again only when native CustomData changes. */
public final class ShakerListener implements Listener,AutoCloseable {
    private static final NamespacedKey TOKEN=new NamespacedKey("kaleidoscope_tavern","shaker_use_token");
    private static final class Use {
        final Player actor;final UUID id,world;final EquipmentSlot hand;final int slot;final Object stack;final String token;
        final ShakerData.Stamp stamp;final List<ItemStack> ingredients;final boolean legacy;
        volatile ScheduledTask task;Object data;boolean settling,shown,reported;
        Use(Player actor,EquipmentSlot hand,Object stack,ItemStack item,String token){this.actor=actor;id=actor.getUniqueId();world=actor.getWorld().getUID();this.hand=hand;slot=hand==EquipmentSlot.HAND?actor.getInventory().getHeldItemSlot():40;this.stack=stack;this.token=token;stamp=ShakerData.stamp(item);ingredients=ShakerData.ingredients(item);legacy=ShakerData.legacy(item);}
    }
    private final KaleidoscopeTavernPlugin plugin;
    private final long activation;
    private final Object customData;
    private final java.lang.reflect.Method releaseUsingItem;
    private final java.util.function.BiConsumer<Player,Object> nativeUseTick=this::nativeTick;
    private final ConcurrentMap<UUID,Use> uses=new ConcurrentHashMap<>();
    private final java.util.concurrent.atomic.AtomicBoolean repairReported=new java.util.concurrent.atomic.AtomicBoolean();
    private volatile boolean closed;
    public ShakerListener(KaleidoscopeTavernPlugin plugin){this.plugin=plugin;activation=plugin.activation();try{customData=Class.forName("net.minecraft.core.component.DataComponents").getField("CUSTOM_DATA").get(null);releaseUsingItem=Class.forName("net.minecraft.world.entity.LivingEntity").getMethod("releaseUsingItem");}catch(ReflectiveOperationException error){throw new IllegalStateException("Native shaker data/use API is unavailable",error);}repairOnline();}
    public java.util.function.BiConsumer<Player,Object> nativeUseTick(){return enabled()&&!uses.isEmpty()?nativeUseTick:null;}
    private boolean enabled(){return !closed&&plugin.isEnabled()&&plugin.activation()==activation;}
    private void repairSlot(Player player,int slot){
        if(!enabled()||!Bukkit.isOwnedByCurrentRegion(player)||slot<0||slot>=player.getInventory().getSize())return;
        var original=player.getInventory().getItem(slot);if(original==null||!ShakerData.shaker(original))return;var snapshot=original.clone();
        try{
            var fixed=ShakerData.repairUse(snapshot);if(fixed==null)fixed=snapshot;
            var labels=ShakerData.repairLore(fixed,plugin.cocktailIngredients());if(labels!=null)fixed=labels;
            if(!fixed.equals(snapshot)&&enabled()&&Objects.equals(player.getInventory().getItem(slot),snapshot))player.getInventory().setItem(slot,fixed);
        }catch(RuntimeException|LinkageError error){if(repairReported.compareAndSet(false,true))plugin.getLogger().log(java.util.logging.Level.WARNING,"Cannot repair shaker hints; original item retained",error);}
    }
    private void repairInventory(Player player){if(enabled()&&Bukkit.isOwnedByCurrentRegion(player))for(int i=0;i<player.getInventory().getSize();i++)repairSlot(player,i);}
    private void repairOnline(){for(var player:Bukkit.getOnlinePlayers())player.getScheduler().run(plugin,task->repairInventory(player),null);}
    @EventHandler public void join(PlayerJoinEvent event){event.getPlayer().getScheduler().run(plugin,task->repairInventory(event.getPlayer()),null);}
    @EventHandler public void reload(net.momirealms.craftengine.bukkit.api.event.CraftEngineReloadEvent event){repairOnline();}
    @EventHandler(priority=EventPriority.MONITOR) public void slotChanged(io.papermc.paper.event.player.PlayerInventorySlotChangeEvent event){
        var stack=event.getNewItemStack();if(enabled()&&ShakerData.shaker(stack)&&(ShakerData.legacyLore(stack)||stack.getData(DataComponentTypes.CONSUMABLE)!=null&&stack.getData(DataComponentTypes.CONSUMABLE).animation()==ItemUseAnimation.DRINK))event.getPlayer().getScheduler().run(plugin,task->repairSlot(event.getPlayer(),event.getSlot()),null);
    }
    private static String token(ItemStack item){return item==null||item.isEmpty()||!item.getPersistentDataContainer().has(TOKEN,PersistentDataType.STRING)?null:item.getPersistentDataContainer().get(TOKEN,PersistentDataType.STRING);}
    private Object data(ItemStack item){return ItemStackUtils.wrap(item).getExactComponent(customData);}
    private boolean current(Use use){
        if(!enabled()||uses.get(use.id)!=use||!Bukkit.isOwnedByCurrentRegion(use.actor)||!use.actor.isValid()||!use.actor.getWorld().getUID().equals(use.world))return false;
        Player online=Bukkit.getPlayer(use.id);if(online!=null&&online!=use.actor)return false;
        if(use.hand==EquipmentSlot.HAND&&use.actor.getInventory().getHeldItemSlot()!=use.slot)return false;
        var held=use.actor.getInventory().getItem(use.hand);if(held.getAmount()!=1||ItemStackUtils.unwrap(held)!=use.stack)return false;
        if(!use.actor.hasActiveItem()||use.actor.getActiveItemHand()!=use.hand||ItemStackUtils.unwrap(use.actor.getActiveItem())!=use.stack)return false;
        Object next=data(held);if(next!=use.data){if(!ShakerData.shaker(held)||!use.token.equals(token(held))||!use.stamp.same(ShakerData.stamp(held)))return false;use.data=next;}return true;
    }
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true)
    public void drops(BlockBreakEvent event){
        var block=event.getBlock();var state=CraftEngineBlocks.getCustomBlockState(block);if(state==null||!state.owner().value().id().asString().equals("kaleidoscope_tavern:shaker"))return;
        var entity=BukkitAdaptor.adapt(block.getWorld()).storageWorld().getBlockEntityAtIfLoaded(new BlockPos(block.getX(),block.getY(),block.getZ()));var controller=entity==null?null:entity.controller.get(ShakerController.class,0);
        if(controller!=null)controller.suppressDrops(!event.isDropItems()||event.getPlayer().getGameMode()==GameMode.CREATIVE);
    }
    @EventHandler(priority=EventPriority.HIGHEST)
    public void begin(PlayerInteractEvent event){
        if(!enabled()||event.getAction()!=Action.RIGHT_CLICK_AIR||event.getHand()==null||event.getItem()==null||!ShakerData.shaker(event.getItem())||event.useItemInHand()==Event.Result.DENY)return;
        Player player=event.getPlayer();if(!Bukkit.isOwnedByCurrentRegion(player)||player.getGameMode()==GameMode.SPECTATOR)return;
        var previous=uses.get(player.getUniqueId());if(previous!=null&&previous.actor==player&&player.hasActiveItem()&&current(previous))return;
        if(previous!=null&&previous.actor==player)stop(previous);if(player.hasActiveItem())return;
        ItemStack held=player.getInventory().getItem(event.getHand());
        try{
            if(held.getAmount()!=1){event.setUseItemInHand(Event.Result.DENY);return;}
            if(ShakerData.result(held)!=null){event.setUseItemInHand(Event.Result.DENY);return;}
            var ingredients=ShakerData.ingredients(held);
            if(ingredients.size()!=3){event.setUseItemInHand(Event.Result.DENY);if(!ingredients.isEmpty())player.sendActionBar(Component.translatable("message.kaleidoscope_tavern.shaker.amount_too_low"));return;}
            var repaired=ShakerData.repairUse(held);if(repaired!=null)held.setData(DataComponentTypes.CONSUMABLE,repaired.getData(DataComponentTypes.CONSUMABLE));
            if(held.getData(DataComponentTypes.CONSUMABLE)==null){var template=Items.create("kaleidoscope_tavern:shaker",1);var component=template==null?null:template.getData(DataComponentTypes.CONSUMABLE);if(component==null){event.setUseItemInHand(Event.Result.DENY);return;}held.setData(DataComponentTypes.CONSUMABLE,component);}
            String lease=UUID.randomUUID().toString();held.editPersistentDataContainer(tags->tags.set(TOKEN,PersistentDataType.STRING,lease));var use=new Use(player,event.getHand(),ItemStackUtils.unwrap(held),held,lease);use.data=data(held);
            Use replaced=null;boolean accepted;synchronized(uses){accepted=enabled();if(accepted)replaced=uses.put(use.id,use);}if(!accepted){repair(player,use);return;}if(replaced!=null)retire(replaced);
            use.task=player.getScheduler().runAtFixedRate(plugin,task->tick(use),()->retire(use),1,1);if(use.task==null)retire(use);else if(!enabled()||uses.get(use.id)!=use)use.task.cancel();
        }catch(RuntimeException error){event.setUseItemInHand(Event.Result.DENY);var use=uses.get(player.getUniqueId());if(use!=null&&use.actor==player)stop(use);plugin.getLogger().log(java.util.logging.Level.WARNING,"Cannot start shaker; original contents retained",error);player.sendActionBar(Component.text("雪克杯数据异常，已保留原物品"));}
    }
    private void tick(Use use){
        if(uses.get(use.id)!=use){retire(use);return;}
        try{
            if(!current(use)){stop(use);return;}int ticks=use.actor.getActiveItemUsedTime();
            use.actor.sendActionBar(Component.text(Character.toString(0xe000+Math.clamp(ticks,0,111))).font(net.kyori.adventure.key.Key.key("kaleidoscope_tavern:shaker_hud")));use.shown=true;
        }catch(RuntimeException error){if(!use.reported){use.reported=true;plugin.getLogger().log(java.util.logging.Level.SEVERE,"Shaker use aborted; original contents retained",error);}stop(use);}
    }
    private void nativeTick(Player actor,Object stack){
        if(!enabled()||!Bukkit.isOwnedByCurrentRegion(actor))return;var use=uses.get(actor.getUniqueId());if(use==null||use.actor!=actor||use.stack!=stack)return;
        try{
            if(!current(use)){stop(use);return;}
            if(actor.getActiveItemRemainingTime()%10==0&&!actor.isSilent())actor.getWorld().playSound(actor.getLocation(),"kaleidoscope_tavern:item.shaker.shaking",SoundCategory.PLAYERS,.75f+ThreadLocalRandom.current().nextFloat()*.2f,.8f+ThreadLocalRandom.current().nextFloat()*.2f);
            if(actor.getActiveItemUsedTime()>110)releaseUsingItem.invoke(net.momirealms.craftengine.proxy.bukkit.craftbukkit.entity.CraftEntityProxy.INSTANCE.getEntity(actor));
        }catch(ReflectiveOperationException|RuntimeException error){if(!use.reported){use.reported=true;plugin.getLogger().log(java.util.logging.Level.SEVERE,"Native shaker use aborted; original contents retained",error);}stop(use);}
    }
    public static final class TickAdvice {
        @net.momirealms.craftengine.libraries.bytebuddy.asm.Advice.OnMethodEnter
        @SuppressWarnings({"rawtypes","unchecked"}) public static void enter(@net.momirealms.craftengine.libraries.bytebuddy.asm.Advice.This Object stack,@net.momirealms.craftengine.libraries.bytebuddy.asm.Advice.Argument(1) Object nativeActor)throws ReflectiveOperationException{
            if(nativeActor==null)return;org.bukkit.plugin.Plugin owner=Bukkit.getPluginManager().getPlugin("KaleidoscopeTavernPlugin");if(owner==null||!owner.isEnabled())return;
            Object callback=owner.getClass().getMethod("ictShakerUseTick").invoke(owner);if(!(callback instanceof java.util.function.BiConsumer tick))return;
            Object actor=Class.forName("net.minecraft.world.entity.Entity").getMethod("getBukkitEntity").invoke(nativeActor);if(actor instanceof Player player)tick.accept(player,stack);
        }
    }
    @EventHandler(priority=EventPriority.HIGHEST)
    public void release(PlayerStopUsingItemEvent event){var use=uses.get(event.getPlayer().getUniqueId());if(use==null||use.actor!=event.getPlayer()||use.settling)return;try{if(current(use)&&ItemStackUtils.unwrap(event.getItem())==use.stack)finish(use,event.getTicksHeldFor());}finally{stop(use);}}
    @EventHandler(priority=EventPriority.LOWEST)
    public void quit(PlayerQuitEvent event){var use=uses.get(event.getPlayer().getUniqueId());if(use==null||use.actor!=event.getPlayer())return;try{if(current(use))finish(use,use.actor.getActiveItemUsedTime());}finally{stop(use);}}
    @EventHandler public void world(PlayerChangedWorldEvent event){var use=uses.get(event.getPlayer().getUniqueId());if(use!=null&&use.actor==event.getPlayer())stop(use);}
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true) public void death(PlayerDeathEvent event){var use=uses.get(event.getEntity().getUniqueId());if(use!=null&&use.actor==event.getEntity())stop(use);}
    @EventHandler public void removed(com.destroystokyo.paper.event.entity.EntityRemoveFromWorldEvent event){if(event.getEntity() instanceof Player player){var use=uses.get(player.getUniqueId());if(use!=null&&use.actor==player)stop(use);}}
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true) public void preventConsumption(PlayerItemConsumeEvent event){if(ShakerData.shaker(event.getItem()))event.setCancelled(true);}
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true)
    public void clear(PlayerSwapHandItemsEvent event){
        var player=event.getPlayer();if(!enabled()||!Bukkit.isOwnedByCurrentRegion(player)||!player.isSneaking()||!ShakerData.shaker(player.getInventory().getItemInMainHand()))return;
        event.setCancelled(true);clearHeld(player);
    }
    @EventHandler(priority=EventPriority.HIGHEST)
    public void clearAir(PlayerInteractEvent event){
        if(event.getAction()!=Action.LEFT_CLICK_AIR||event.getHand()!=EquipmentSlot.HAND||event.useItemInHand()==Event.Result.DENY)return;
        var player=event.getPlayer();
        if(!enabled()||!Bukkit.isOwnedByCurrentRegion(player)||!player.isSneaking())return;
        var held=player.getInventory().getItemInMainHand();
        if(ShakerData.shaker(held)&&!ShakerData.ingredients(held).isEmpty())clearHeld(player);
    }
    private void clearHeld(Player player){
        var held=player.getInventory().getItemInMainHand();var use=uses.get(player.getUniqueId());if(use!=null&&use.actor==player&&use.hand==EquipmentSlot.HAND)stop(use);
        if(player.hasActiveItem()&&ItemStackUtils.unwrap(player.getActiveItem())==ItemStackUtils.unwrap(held))player.clearActiveItem();ShakerData.write(held,List.of(),null,plugin.cocktailIngredients());held.editPersistentDataContainer(tags->tags.remove(TOKEN));player.getWorld().playSound(player.getLocation(),"minecraft:item.bottle.fill",SoundCategory.PLAYERS,1,1);
    }
    private void finish(Use use,int ticks){
        if(use.settling||!current(use))return;var outcome=MixologyRules.result(ticks);if(outcome==MixologyRules.Result.NONE)return;use.settling=true;
        try{
            String id=outcome==MixologyRules.Result.MYSTERY?"kaleidoscope_tavern:mystery_cocktail":"kaleidoscope_tavern:signature_cocktail";int amount=1;
            if(outcome==MixologyRules.Result.RECIPE){var recipe=plugin.recipes().match("shaker",use.ingredients.stream().map(Items::id).toList());if(recipe!=null){id=recipe.result();amount=recipe.count();}}
            if(amount!=1)throw new IllegalArgumentException("A shaker recipe must produce one cocktail");var result=Items.create(id,1);if(result==null){use.actor.sendMessage("鸡尾酒尚未在 CE 注册；雪克杯材料已保留");return;}
            var containers=new ArrayList<ItemStack>();if(use.legacy)for(var ingredient:use.ingredients){var definition=plugin.cocktailIngredients().get(Items.id(ingredient));if(definition!=null&&!definition.container().isEmpty()){var container=Items.create(definition.container(),1);if(container==null)throw new IllegalArgumentException("Missing legacy shaker container");containers.add(container);}}
            if(!current(use))return;var held=use.actor.getInventory().getItem(use.hand).clone();var prepared=held.clone();ShakerData.write(prepared,use.ingredients,result,plugin.cocktailIngredients());if(!current(use))return;
            if(!PreparedPlayerOutput.replaceHand(use.actor,use.hand,held,prepared,containers,plugin,()->current(use),()->enabled()&&uses.get(use.id)==use))return;
            stop(use);if(!use.actor.isSilent())use.actor.getWorld().playSound(use.actor.getLocation(),"kaleidoscope_tavern:item.shaker.end",SoundCategory.PLAYERS,1,1);
        }finally{use.settling=false;}
    }
    private void retire(Use use){synchronized(uses){uses.remove(use.id,use);}if(use.task!=null)use.task.cancel();}
    private void repair(Player player,Use use){
        if(!Bukkit.isOwnedByCurrentRegion(player))return;for(int slot=0;slot<player.getInventory().getSize();slot++){var item=player.getInventory().getItem(slot);if(use.token.equals(token(item)))item.editPersistentDataContainer(tags->tags.remove(TOKEN));}
        if(use.shown&&plugin.activation()==activation&&Bukkit.getPluginManager().getPlugin(plugin.getName())==plugin&&!uses.containsKey(use.id))player.sendActionBar(Component.empty());
    }
    private void stop(Use use){retire(use);if(Bukkit.isOwnedByCurrentRegion(use.actor))repair(use.actor,use);else{var owner=Bukkit.getPluginManager().getPlugin("CraftEngine");if(owner!=null&&owner.isEnabled())try{use.actor.getScheduler().run(owner,task->repair(use.actor,use),null);}catch(org.bukkit.plugin.IllegalPluginAccessException ignored){/* Stale use tokens are removed before the next use. */}}}
    @Override public void close(){List<Use> retiring;synchronized(uses){if(closed)return;closed=true;retiring=List.copyOf(uses.values());}for(var use:retiring)stop(use);}
}
