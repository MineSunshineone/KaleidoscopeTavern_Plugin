package ict.minesunshineone.tavern.block.entity;

import net.kaleidoscope.lib.block.WorkstationController;
import net.kaleidoscope.lib.plugin.AddonPlugin;
import net.kaleidoscope.lib.item.Items;
import ict.minesunshineone.tavern.item.DrinkData;
import ict.minesunshineone.tavern.item.DrinkTooltipText;
import net.kyori.adventure.text.Component;
import ict.minesunshineone.tavern.plugin.KaleidoscopeTavernPlugin;
import ict.minesunshineone.tavern.recipe.BarrelRecipe;
import ict.minesunshineone.tavern.recipe.BarrelFluids;
import ict.minesunshineone.tavern.block.behavior.BarrelBehavior;
import ict.minesunshineone.tavern.block.entity.render.BarrelContentsElement;
import net.momirealms.craftengine.core.block.entity.render.element.BlockEntityElement;
import net.momirealms.craftengine.bukkit.api.CraftEngineBlocks;
import org.bukkit.Location;
import net.momirealms.craftengine.core.block.entity.BlockEntity;
import net.momirealms.craftengine.libraries.nbt.CompoundTag;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import java.util.*;

public final class BarrelController extends WorkstationController {
    public static final int CAPACITY = 4000;
    private final BarrelFermentation brew = new BarrelFermentation();
    private String fluid = "";
    private int fluidAmount;
    private String recipeId = "";
    private boolean legacy;
    private boolean recoverInputs;
    private int legacyQuality, legacyUnitTime = 2400, legacyAgeing;
    private final BarrelContentsElement contentsElement;
    private boolean renderDirty = true;
    private int renderTick;
    private long batchSerial;
    public record Serving(long batch, int quality, int remaining, ItemStack item) {
        public Serving { item = item.asOne(); }
        @Override public ItemStack item() { return item.asOne(); }
    }

    public BarrelController(BlockEntity entity, AddonPlugin plugin) { super(entity, plugin, "barrel"); contentsElement = new BarrelContentsElement(plugin, entity.pos); }
    @Override public boolean hasElement() { return true; }
    @Override public void gatherElements(java.util.function.Consumer<BlockEntityElement> consumer) { consumer.accept(contentsElement.display); }
    @Override protected void processChanged() { renderDirty = true; }
    @Override public void onLoad() { contentsElement.display.activate(); renderDirty = true; renderContents(); }
    @Override public void onUnload() { contentsElement.display.deactivate(); }
    @Override public void preBlockStateChange(net.momirealms.craftengine.core.block.ImmutableBlockState state) { renderDirty = true; }
    private void renderContents() {
        if (blockEntity.world == null) return;
        boolean refresh = renderDirty;
        if (refresh) {
            renderDirty = !contentsElement.rebuild(inputs, fluid, fluidAmount,
                    brew.open && !legacy && !recoverInputs && blockEntity.blockState.get(blockEntity.blockState.<Boolean>getProperty("formed"), false));
            contentsElement.animate(((org.bukkit.World) blockEntity.world.world().platformWorld()).getGameTime());
            return;
        }
        if (!contentsElement.animates()) return;
        if (++renderTick % 3 == 0 && contentsElement.display.hasViewers()) {
            contentsElement.animate(((org.bukkit.World) blockEntity.world.world().platformWorld()).getGameTime());
        }
    }
    private KaleidoscopeTavernPlugin tavern() { return (KaleidoscopeTavernPlugin) plugin; }
    public boolean isOpen() { return brew.open; }
    public int quality() { return legacy ? legacyQuality : brew.quality; }
    public int fluidAmount() { return fluidAmount; }
    public String fluid() { return fluid; }
    public String outputId() { return outputs.isEmpty() ? "" : Items.id(outputs.getFirst()); }
    public enum Acceleration { NOT_BREWING, MAXIMUM, APPLIED }
    public Acceleration accelerate() { return accelerate(false); }
    public Acceleration accelerate(boolean maximum) {
        if(delivering() || !plugin.isEnabled() || blockEntity.world==null || !blockEntity.isValid()
                || !BarrelBehavior.owned((org.bukkit.World)blockEntity.world.world().platformWorld(),blockEntity.pos)) return Acceleration.NOT_BREWING;
        if(legacy || recoverInputs || brew.quality<=0 || outputs.isEmpty()) return Acceleration.NOT_BREWING;
        if(brew.quality>=6) return Acceleration.MAXIMUM;
        BarrelRecipe recipe=tavern().barrelRecipes().get(recipeId);brew.unitTime=recipe==null?2400:recipe.unitTime();
        if(!brew.accelerate(maximum)) return Acceleration.NOT_BREWING;
        batchSerial++;changed();return Acceleration.APPLIED;
    }
    @Override public int remainingTicks() { return legacy ? pending == null ? legacyAgeing : remaining : brew.remaining; }

    public boolean openLid() { boolean result = brew.openLid(); if (result) { syncLid(); changed(); } return result; }
    public void closeLid() { brew.open = false; syncLid(); changed(); }
    private void syncLid() {
        var state = blockEntity.blockState;
        var property = state.<Boolean>getProperty("open");
        if (property != null) {
            var next = state.with(property, brew.open);
            CraftEngineBlocks.place(new Location((org.bukkit.World) blockEntity.world.world().platformWorld(), blockEntity.pos.x(), blockEntity.pos.y(), blockEntity.pos.z()), next, false);
            blockEntity.setBlockState(next);
        }
    }
    public void interactPart(Player player, int layer, int index) {
        if(delivering()||!sourceOwned())return;
        if (!blockEntity.blockState.get(blockEntity.blockState.<Boolean>getProperty("formed"), false) || legacy || recoverInputs) { interact(player); return; }
        if (layer != 2) { info(player); return; }
        if (!brew.open) {
            if (openLid()) sound(player, "minecraft:block.barrel.open");
            else message(player, "发酵中无法开盖；通过龙头和容器取酒");
            return;
        }
        if (index != 4) {
            if (player.getInventory().getItemInMainHand().isEmpty()) { closeLid(); sound(player, "minecraft:block.barrel.close"); }
            return;
        }
        handleContents(player);
    }
    @Override public boolean begin() {
        if (delivering() || legacy || recoverInputs) return false;
        closeLid(); return true;
    }
    private boolean acceptsFluid(BarrelFluids.Container container) {
        return !legacy && !recoverInputs && brew.open && brew.quality == 0 && inputs.isEmpty()
                && fluidAmount + container.amount() <= CAPACITY && (fluidAmount == 0 || fluid.equals(container.fluid()));
    }
    private void addFluid(BarrelFluids.Container container) { fluid = container.fluid(); fluidAmount += container.amount(); changed(); }
    private int ingredientRoom(ItemStack item) {
        if (item == null || item.isEmpty()) return 0;
        if (legacy || recoverInputs || !brew.open || brew.quality > 0 || fluidAmount != CAPACITY || tavern().barrelFluids().container(Items.id(item))) return 0;
        int capacity = Math.min(16, item.getMaxStackSize());
        for (ItemStack input : inputs) if (input.isSimilar(item) && input.getAmount() < capacity) return capacity - input.getAmount();
        return inputs.size() < 4 ? capacity : 0;
    }
    private void addIngredient(ItemStack item, int amount) {
        var prepared=prepareIngredients(item,amount);if(prepared==null)throw new IllegalArgumentException("Invalid barrel ingredient quantity");
        inputs.clear();inputs.addAll(prepared);changed();
    }
    private List<ItemStack> prepareIngredients(ItemStack item,int amount){
        if(amount<1||amount>ingredientRoom(item))return null;var prepared=new ArrayList<>(copyItems(inputs));
        for(var input:prepared)if(input.isSimilar(item)&&input.getAmount()<Math.min(16,input.getMaxStackSize())){input.add(amount);return prepared;}
        prepared.add(item.asQuantity(amount));return prepared;
    }
    @Override public boolean insert(ItemStack item) {
        if (delivering() || item == null || item.isEmpty()) return false;
        BarrelFluids.Container container = tavern().barrelFluids().filled(Items.id(item));
        if (container != null && acceptsFluid(container)) { addFluid(container); return true; }
        if (ingredientRoom(item) <= 0) return false;
        addIngredient(item, 1); return true;
    }
    @Override public void interact(Player player) {
        if(delivering()||!sourceOwned())return;
        if (legacy) { legacyInteract(player); return; }
        if (recoverInputs) {
            var before=copyItems(inputs);
            if(claim(player,before,()->recoverInputs&&before.equals(inputs),()->{inputs.clear();recoverInputs=false;}))message(player, "旧版未开工材料已完整退回；新酒桶先装满四桶液体，再投料关盖");return;
        }
        ItemStack held = player.getInventory().getItemInMainHand();
        if (held.isEmpty() && player.isSneaking()) {
            if (brew.open) { closeLid(); sound(player, "minecraft:block.barrel.close"); }
            else if (openLid()) sound(player, "minecraft:block.barrel.open");
            else { message(player, "发酵中无法开盖；通过龙头和容器取酒"); return; }
            info(player); return;
        }
        if (!brew.open || brew.quality > 0) { info(player); return; }
        handleContents(player);
    }
    private void handleContents(Player player) {
        ItemStack held = player.getInventory().getItemInMainHand();
        if (held.isEmpty()) {
            if (!inputs.isEmpty()) {var before=copyItems(inputs);if(claim(player,List.of(before.getLast()),()->brew.open&&brew.quality==0&&before.equals(inputs),()->inputs.removeLast()))sound(player, "minecraft:entity.item_frame.remove_item");}
            info(player); return;
        }
        String id = Items.id(held);
        BarrelFluids.Container filled = tavern().barrelFluids().filled(id);
        if (filled != null) {
            ItemStack empty = Items.create(filled.empty(), 1);
            if (empty != null && acceptsFluid(filled)) {
                String originalFluid=fluid;int originalAmount=fluidAmount;
                if(exchange(player,org.bukkit.inventory.EquipmentSlot.HAND,empty,()->originalFluid.equals(fluid)&&originalAmount==fluidAmount&&acceptsFluid(filled),()->{fluid=filled.fluid();fluidAmount+=filled.amount();}))sound(player, "minecraft:item.bucket.empty");
            } else message(player, "先取回材料；只能装入同种液体，容量四桶");
            return;
        }
        BarrelFluids.Container empty = tavern().barrelFluids().empty(id, fluid, fluidAmount);
        if (empty != null && inputs.isEmpty()) {
            ItemStack result = Items.create(empty.filled(), 1);
            if (result == null) { message(player, "液体容器未注册，桶内存量已保留"); return; }
            String originalFluid=fluid;int originalAmount=fluidAmount;
            if(exchange(player,org.bukkit.inventory.EquipmentSlot.HAND,result,()->brew.open&&brew.quality==0&&inputs.isEmpty()&&originalFluid.equals(fluid)&&originalAmount==fluidAmount,()->{fluidAmount-=empty.amount();if(fluidAmount==0)fluid="";}))sound(player, "minecraft:item.bucket.fill");return;
        }
        int amount = Math.min(held.getAmount(), ingredientRoom(held));
        if (amount > 0) {
            var before=copyItems(inputs);var prepared=prepareIngredients(held,amount);ItemStack original=held.clone(),remaining=player.getGameMode()==org.bukkit.GameMode.CREATIVE?original:original.asQuantity(original.getAmount()-amount);
            String originalFluid=fluid;int originalAmount=fluidAmount;
            if(prepared!=null&&replaceHand(player,org.bukkit.inventory.EquipmentSlot.HAND,original,remaining,()->before.equals(inputs)&&originalFluid.equals(fluid)&&originalAmount==fluidAmount&&ingredientRoom(original)>=amount,()->{inputs.clear();inputs.addAll(prepared);return true;}))sound(player, "minecraft:entity.item_frame.add_item");
        }
        info(player);
    }
    private void info(Player player) {
        if (brew.quality > 0) {
            var output=outputs.isEmpty()?ItemStack.empty():outputs.getFirst();
            player.sendActionBar(brewingInfo(output.isEmpty()?Component.empty():ict.minesunshineone.tavern.item.TavernDataComponents.effectiveName(output),output.getAmount(),brew.quality,brew.remaining));
        }
        else message(player, (brew.open ? "开盖" : "关盖") + "；液体 " + fluidAmount + "/4000 mB；原料 " + inputs.size() + "/4 槽；"
                + (blockEntity.blockState.get(blockEntity.blockState.<Boolean>getProperty("formed"), false) ? "顶部中心投料/取回，顶部边缘空手关盖" : "潜行空手切换盖子"));
    }
    static Component brewingInfo(Component name,int count,int quality,int remaining) {
        if(quality<=0||count<=0)return Component.translatable("message.kaleidoscope_tavern.barrel.not_brewing");
        Component level=Component.translatable("message.kaleidoscope_tavern.barrel.brew_level."+quality);
        return quality>=6?Component.translatable("message.kaleidoscope_tavern.barrel.brew_info.full",name,Component.text(count),level)
                :Component.translatable("message.kaleidoscope_tavern.barrel.brew_info.next",name,Component.text(count),level,Component.text(DrinkTooltipText.duration(Math.max(0,remaining))));
    }
    private void sound(Player player, String sound) {
        var world=player.getWorld();
        var at=new org.bukkit.Location(world,blockEntity.pos.x()+.5,blockEntity.pos.y()+.5,blockEntity.pos.z()+.5);
        boolean lid=sound.startsWith("minecraft:block.barrel.");
        // The source uses its opening cue for both lid directions, two blocks above the controller.
        if(lid){at.add(0,2,0);sound="minecraft:block.barrel.open";}
        boolean transfer=sound.startsWith("minecraft:entity.item_frame.");
        var random=java.util.concurrent.ThreadLocalRandom.current();
        world.playSound(at,sound,org.bukkit.SoundCategory.BLOCKS,transfer?.5f+random.nextFloat():1,transfer?.6f+random.nextFloat()*.7f:1);
    }
    private void startBatch() {
        BarrelRecipe recipe = tavern().barrelRecipes().match(fluid, inputs.stream().map(Items::id).toList());
        int count = recipe == null ? 16 : BarrelRecipe.yield(inputs.stream().map(ItemStack::getAmount).toList());
        ItemStack result = Items.create(recipe == null ? "kaleidoscope_tavern:vinegar" : recipe.result(), count);
        if (result == null) return; // Retain every input until CE can build the output.
        if (!brew.start(recipe == null ? 2400 : recipe.unitTime())) return;
        recipeId = recipe == null ? "kaleidoscope_tavern:empty" : recipe.id();
        batchSerial++;
        outputs.clear(); outputs.add(result); inputs.clear(); fluid = ""; fluidAmount = 0; changed();
    }
    @Override public void tick() {
        if (delivering() || !plugin.isEnabled()) return;
        renderContents();
        if (legacy) { legacyTick(); return; }
        if (recoverInputs || brew.open || brew.quality >= 6) return;
        org.bukkit.World world = (org.bukkit.World) blockEntity.world.world().platformWorld();
        if (Math.floorMod(world.getGameTime() + blockEntity.pos.hashCode(), BarrelFermentation.INTERVAL) != 0) return;
        if (brew.quality > 0) {
            if (brew.remaining <= 0) {
                BarrelRecipe recipe = tavern().barrelRecipes().get(recipeId);
                brew.unitTime = recipe == null ? 2400 : recipe.unitTime();
            }
            if (brew.check()) changed();
        }
        else if (fluidAmount == CAPACITY) startBatch();
    }
    public Set<String> carriers() {
        if (brew.quality == 0 || outputs.isEmpty()) return Set.of();
        BarrelRecipe recipe = tavern().barrelRecipes().get(recipeId);
        return recipe == null ? Set.of("kaleidoscope_tavern:empty_bottle") : recipe.carriers();
    }
    public Serving offerServing() {
        if (delivering() || !sourceOwned() || legacy || recoverInputs || brew.quality <= 0 || outputs.isEmpty()) return null;
        BarrelRecipe recipe = tavern().barrelRecipes().get(recipeId);
        ItemStack result = Items.create(recipe == null ? "kaleidoscope_tavern:vinegar" : recipe.result(), 1);
        if (result == null) return null;
        if (DrinkData.bottled(tavern(),Items.id(result))) DrinkData.quality(result, brew.quality);
        return new Serving(batchSerial, brew.quality, outputs.getFirst().getAmount(), result);
    }
    public boolean validServing(Serving serving) {
        return !delivering() && sourceOwned() && !legacy && !recoverInputs && brew.quality>0 && serving!=null && serving.remaining>0 && serving.batch==batchSerial && serving.quality==brew.quality && !outputs.isEmpty() && serving.remaining==outputs.getFirst().getAmount();
    }
    public boolean commitServing(Serving serving) {
        if (!validServing(serving)) return false;
        changed();
        outputs.getFirst().subtract(1);
        if (outputs.getFirst().isEmpty()) { outputs.clear(); recipeId = ""; brew.reset(); inputs.clear(); fluid = ""; fluidAmount = 0; batchSerial++; }
        return true;
    }
    public ItemStack extractOne() {
        Serving serving = offerServing();
        return commitServing(serving) ? serving.item() : null;
    }
    private void legacyTick() {
        if (pending != null) {
            if (--remaining <= 0) {
                legacyQuality = Math.max(2, legacyQuality); DrinkData.quality(pending, legacyQuality); super.finish();
                legacyAgeing = legacyUnitTime * legacyQuality;
            } else if (remaining % 20 == 0) changed();
        } else if (!outputs.isEmpty() && legacyQuality > 0 && legacyQuality < 6) {
            if (--legacyAgeing <= 0) {
                legacyQuality++; DrinkData.quality(outputs.getFirst(), legacyQuality); legacyAgeing = legacyUnitTime * legacyQuality;
            }
            if (legacyAgeing % 20 == 0) changed();
        }
    }
    private void legacyInteract(Player player) {
        if (pending != null) { message(player, "旧版批次加工中，剩余 " + Math.max(0, (remaining + 19) / 20) + " 秒"); return; }
        if (!player.getInventory().getItemInMainHand().isEmpty()) { message(player, "旧版成品保留中，请空手取回后使用新规则"); return; }
        var originalOutputs=copyItems(outputs);var originalInputs=copyItems(inputs);var rewards=new ArrayList<>(originalOutputs);rewards.addAll(originalInputs);
        if(claim(player,rewards,()->legacy&&pending==null&&originalOutputs.equals(outputs)&&originalInputs.equals(inputs),()->{outputs.clear();inputs.clear();legacy=false;brew.reset();brew.open=true;}))message(player, "旧版成品已完整取回；新酒桶使用四桶液体并通过龙头出酒");
    }
    @Override public void onRemove() {
        contentsElement.display.deactivate();
        BarrelBehavior behavior = blockEntity.blockState.behavior().getFirst(BarrelBehavior.class);
        if (behavior != null && blockEntity.blockState.get(blockEntity.blockState.<Boolean>getProperty("formed"), false)) {
            behavior.removeOthers((org.bukkit.World) blockEntity.world.world().platformWorld(), blockEntity.pos, blockEntity.blockState, true);
        }
        if (!legacy) outputs.clear(); // New outputs represent unbottled wine; breaking a barrel does not supply containers.
        super.onRemove(); fluid = ""; fluidAmount = 0; recipeId = ""; brew.reset();
    }
    @Override protected void saveProcess(CompoundTag data) {
        data.putInt("barrel_version", 2); data.putBoolean("legacy_batch", legacy); data.putBoolean("recover_inputs", recoverInputs);
        data.putBoolean("open", brew.open); data.putInt("quality", brew.quality); data.putInt("brew_time", brew.remaining); data.putInt("unit_time", brew.unitTime);
        data.putString("fluid", fluid); data.putInt("fluid_amount", fluidAmount); data.putString("recipe_id", recipeId);
        data.putInt("legacy_quality", legacyQuality); data.putInt("legacy_unit_time", legacyUnitTime); data.putInt("legacy_ageing", legacyAgeing);
    }
    @Override protected void loadProcess(CompoundTag data) {
        batchSerial++;
        if (data.getInt("barrel_version", 0) < 2) {
            legacy = pending != null || !outputs.isEmpty(); recoverInputs = !legacy && !inputs.isEmpty();
            legacyQuality = Math.clamp(data.getInt("quality", pending == null ? 2 : 1), 0, 6);
            legacyUnitTime = Math.clamp(data.getInt("unit_time", 2400), 1, Integer.MAX_VALUE / 6);
            legacyAgeing = Math.max(0, data.getInt("ageing", legacyUnitTime * legacyQuality)); return;
        }
        legacy = data.getBoolean("legacy_batch", false); recoverInputs = data.getBoolean("recover_inputs", false);
        brew.open = data.getBoolean("open", true); brew.quality = Math.clamp(data.getInt("quality", 0), 0, 6);
        brew.unitTime = Math.clamp(data.getInt("unit_time", 2400), 1, Integer.MAX_VALUE / 6); brew.remaining = Math.max(-1, data.getInt("brew_time", -1));
        fluid = data.getString("fluid", ""); fluidAmount = data.getInt("fluid_amount", 0); recipeId = data.getString("recipe_id", "");
        legacyQuality = Math.clamp(data.getInt("legacy_quality", 0), 0, 6); legacyUnitTime = Math.clamp(data.getInt("legacy_unit_time", 2400), 1, Integer.MAX_VALUE / 6);
        legacyAgeing = Math.max(0, data.getInt("legacy_ageing", 0));
        if (fluidAmount < 0 || fluidAmount > CAPACITY || fluidAmount > 0 && fluid.isBlank()) throw new IllegalArgumentException("Invalid saved barrel fluid");
        if (!legacy && !recoverInputs && (inputs.size() > 4 || inputs.stream().anyMatch(item -> item.getAmount() > Math.min(16, item.getMaxStackSize())))) throw new IllegalArgumentException("Invalid saved barrel ingredients");
        if (!legacy && !recoverInputs && (pending != null || outputs.size() > 1 || outputs.stream().anyMatch(item -> item.getAmount() > 16)
                || (brew.quality > 0) != !outputs.isEmpty())) throw new IllegalArgumentException("Invalid saved barrel batch");
    }
}
