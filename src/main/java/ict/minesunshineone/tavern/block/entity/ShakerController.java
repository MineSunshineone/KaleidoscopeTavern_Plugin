package ict.minesunshineone.tavern.block.entity;

import net.kaleidoscope.lib.block.WorkstationController;
import net.kaleidoscope.lib.plugin.AddonPlugin;
import net.kaleidoscope.lib.item.Items;
import ict.minesunshineone.tavern.item.DrinkData;
import ict.minesunshineone.tavern.item.ShakerData;
import ict.minesunshineone.tavern.plugin.KaleidoscopeTavernPlugin;
import ict.minesunshineone.tavern.block.entity.render.ShakerElement;
import ict.minesunshineone.tavern.block.entity.render.ShakerPose;
import net.momirealms.craftengine.bukkit.util.LocationUtils;
import net.momirealms.craftengine.proxy.minecraft.world.level.LevelProxy;
import net.momirealms.craftengine.core.block.entity.BlockEntity;
import net.momirealms.craftengine.core.block.entity.render.element.BlockEntityElement;
import net.momirealms.craftengine.core.item.Item;
import net.momirealms.craftengine.libraries.nbt.CompoundTag;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.Bukkit;
import java.util.*;

/** A placed shaker is a three-slot filling vessel; shaking is performed while held. */
public final class ShakerController extends WorkstationController {
    private static final java.util.concurrent.atomic.AtomicInteger ACTIVE = new java.util.concurrent.atomic.AtomicInteger();
    public static boolean hasActive() { return ACTIVE.get() > 0; }
    private boolean tracked;
    private boolean suppressDrops;
    private final ShakerElement model;
    private long animationStart=Long.MIN_VALUE;
    private net.kyori.adventure.text.Component ingredientHint;
    private long hintGeneration=Long.MIN_VALUE;
    public ShakerController(BlockEntity entity, AddonPlugin plugin) { super(entity, plugin, "shaker"); model=new ShakerElement(plugin,entity.pos); }
    @Override public boolean hasElement(){return true;}
    @Override public void gatherElements(java.util.function.Consumer<BlockEntityElement> consumer){consumer.accept(model.display);}
    @Override protected void processChanged(){ingredientHint=null;}
    public net.kyori.adventure.text.Component ingredientHint(){
        if(!sourceOwned())return net.kyori.adventure.text.Component.empty();
        long generation=plugin.contentGeneration();
        if(ingredientHint==null||hintGeneration!=generation){ingredientHint=ict.minesunshineone.tavern.item.ShakerOverlay.ingredients(inputs,tavern().cocktailIngredients());hintGeneration=generation;}
        return ingredientHint;
    }
    @Override public void onLoad(){if(!tracked){tracked=true;ACTIVE.incrementAndGet();}ingredientHint=null;animationStart=Long.MIN_VALUE;model.display.activate();model.reset();tick();}
    @Override public void onUnload(){if(tracked){tracked=false;ACTIVE.decrementAndGet();}ingredientHint=null;model.display.deactivate();animationStart=Long.MIN_VALUE;}
    private Location location() { return new Location((org.bukkit.World) blockEntity.world.world().platformWorld(), blockEntity.pos.x(), blockEntity.pos.y(), blockEntity.pos.z()); }
    private KaleidoscopeTavernPlugin tavern() { return (KaleidoscopeTavernPlugin) plugin; }
    @Override public void loadCustomDataFromItem(Item item) {
        ItemStack stack = (ItemStack) item.platformItem();
        inputs.clear(); inputs.addAll(ShakerData.ingredients(stack)); pending = ShakerData.result(stack); remaining = 0; changed();
        if (ShakerData.legacy(stack)) legacyContainers();
    }
    private ItemStack prepareIngredient(ItemStack item) {
        if(delivering()||!sourceOwned())return null;
        var ingredient = tavern().cocktailIngredients().get(Items.id(item));
        if (pending != null || inputs.size() >= 3 || ingredient == null || DrinkData.quality(item) < ingredient.minimumQuality()) return null;
        var added=item.asOne();var next = new ArrayList<>(inputs); next.add(added);
        var packed = Items.create("kaleidoscope_tavern:shaker", 1);
        if (packed == null) return null;
        ShakerData.write(packed, next, null, tavern().cocktailIngredients());
        return added;
    }
    @Override public boolean insert(ItemStack item) {
        var before=copyItems(inputs);var added=prepareIngredient(item);
        if(added==null||!sourceOwned()||pending!=null||!before.equals(inputs))return false;
        inputs.add(added);animationStart=location().getWorld().getGameTime();changed();return true;
    }
    @Override public net.momirealms.craftengine.core.entity.player.InteractionResult use(Player player) {
        ItemStack held=player.getInventory().getItemInMainHand();
        if(!held.isEmpty()&&tavern().cocktailIngredients().get(Items.id(held))==null)return net.momirealms.craftengine.core.entity.player.InteractionResult.PASS;
        return super.use(player);
    }
    @Override public void interact(Player player) {
        if(delivering()||!sourceOwned()||!Bukkit.isOwnedByCurrentRegion(player))return;
        ItemStack held = player.getInventory().getItemInMainHand();
        if (held.isEmpty()) {
            var originalInputs=copyItems(inputs);var originalOutputs=copyItems(outputs);var originalPending=pending==null?null:pending.clone();
            ItemStack shaker = packed();
            if (shaker == null) { message(player, "雪克杯尚未在 CE 注册，材料已保留"); return; }
            var location = location();
            var rewards=new ArrayList<ItemStack>();rewards.add(shaker);rewards.addAll(originalOutputs);
            if(!take(player,rewards,()->originalInputs.equals(inputs)&&originalOutputs.equals(outputs)&&Objects.equals(originalPending,pending),this::removeForPickup))return;
            player.getWorld().playSound(location, "minecraft:block.lantern.break", org.bukkit.SoundCategory.BLOCKS, 1, 1); return;
        }
        var ingredient = tavern().cocktailIngredients().get(Items.id(held));
        if (ingredient == null) return;
        if (DrinkData.quality(held) < ingredient.minimumQuality()) { message(player, "此酒需要优质或更高品质（4/6）"); return; }
        ItemStack container = ingredient.container().isEmpty() ? null : Items.create(ingredient.container(), 1);
        if (!ingredient.container().isEmpty() && container == null) { message(player, "材料容器尚未在 CE 注册，未装填"); return; }
        var before=copyItems(inputs);var added=prepareIngredient(held);
        if (added==null) { message(player, "雪克杯已经装满；空手拿起后右键摇制"); return; }
        // The original consumes one portion and returns its container immediately, including creative.
        long start=location().getWorld().getGameTime();
        if(!consume(player,EquipmentSlot.HAND,container==null?List.of():List.of(container),()->pending==null&&before.equals(inputs),()->{inputs.add(added);animationStart=start;}))return;
        var location = location().add(0.5, 0.75, 0.5);
        player.getWorld().playSound(location, container == null ? "minecraft:entity.item_frame.add_item" : "minecraft:item.bottle.empty", org.bukkit.SoundCategory.BLOCKS, 0.75f, 1);
        player.getWorld().spawnParticle(Particle.BUBBLE_POP, location, 8, 0.2, 0.3, 0.2, 0);
        message(player, "雪克杯 " + inputs.size() + "/3；空手拿起后摇制");
    }
    private boolean removeForPickup(){
        var world=blockEntity.world;var original=blockEntity.blockState;boolean removed=false;suppressDrops=true;
        try{
            removed=LevelProxy.INSTANCE.removeBlock(world.world().minecraftWorld(),LocationUtils.toBlockPos(blockEntity.pos),false);return removed;
        }catch(RuntimeException failure){
            // A neighbour callback can throw after removal; never undo a delivered copy if its source is gone.
            if(!blockEntity.isValid()&&Bukkit.isOwnedByCurrentRegion(location())&&location().getWorld().isChunkLoaded(blockEntity.pos.x()>>4,blockEntity.pos.z()>>4)&&world.getBlockStateAtIfLoaded(blockEntity.pos)!=original){
                removed=true;plugin.getLogger().log(java.util.logging.Level.WARNING,"Shaker removed but its neighbour callback failed; prepared contents retained",failure);return true;
            }
            throw failure;
        }finally{if(removed){inputs.clear();outputs.clear();pending=null;}else suppressDrops=false;}
    }
    private ItemStack packed() {
        ItemStack shaker = Items.create("kaleidoscope_tavern:shaker", 1);
        if (shaker != null) ShakerData.write(shaker, inputs, pending, tavern().cocktailIngredients());
        return shaker;
    }
    public void suppressDrops(boolean suppress) { suppressDrops = suppress; }
    @Override public boolean begin() { return false; }
    @Override public void tick() {
        if(animationStart==Long.MIN_VALUE&&model.isIdleUpToDate())return;
        if(delivering()||!sourceOwned())return;
        long age=animationStart==Long.MIN_VALUE?-1:((org.bukkit.World)blockEntity.world.world().platformWorld()).getGameTime()-animationStart;model.render(age);
        if(age>=ShakerPose.DURATION)animationStart=Long.MIN_VALUE;
    }
    @Override public void onRemove() {
        try {
            if (suppressDrops || blockEntity.world == null) return;
            ItemStack shaker = packed();
            if (shaker == null) throw new IllegalStateException("Cannot return a shaker while its CE item is unavailable");
            var location = location().add(0.5, 0.5, 0.5);
            location.getWorld().dropItem(location, shaker);
            for (ItemStack extra : outputs) location.getWorld().dropItem(location, extra);
            inputs.clear(); outputs.clear(); pending = null;
        } finally { if(tracked){tracked=false;ACTIVE.decrementAndGet();} model.display.deactivate(); }
    }
    @Override protected void saveProcess(CompoundTag data) { data.putBoolean("shaker_native", true); }
    @Override protected void loadProcess(CompoundTag data) {
        ingredientHint=null;
        remaining = 0;
        if (data.getBoolean("shaker_native", false)) return;
        // The v0.1 station included a glass in its recipe; keep that legacy inventory recoverable.
        var iterator = inputs.iterator();
        while (iterator.hasNext()) {
            var item = iterator.next();
            if (Items.id(item).equals("kaleidoscope_tavern:empty_glassware")) { outputs.add(item); iterator.remove(); }
        }
        while (inputs.size() > 3) outputs.add(inputs.removeLast());
        legacyContainers();
        if (pending == null) for (int index = 0; index < outputs.size(); index++) {
            var item = outputs.get(index);
            if (!Items.id(item).equals("kaleidoscope_tavern:empty_bottle") && !Items.id(item).equals("kaleidoscope_tavern:empty_glassware")) {
                pending = outputs.remove(index); break;
            }
        }
    }
    private void legacyContainers() {
        for (ItemStack ingredient : inputs) {
            var definition = tavern().cocktailIngredients().get(Items.id(ingredient));
            if (definition == null || definition.container().isEmpty()) continue;
            ItemStack container = Items.create(definition.container(), 1);
            if (container == null) throw new IllegalStateException("Missing legacy shaker container: " + definition.container());
            outputs.add(container);
        }
    }
}
