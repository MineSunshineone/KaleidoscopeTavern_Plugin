package ict.minesunshineone.tavern.item;

import ict.minesunshineone.kaleidoscope.util.Items;
import ict.minesunshineone.kaleidoscope.util.PreparedPlayerOutput;
import ict.minesunshineone.tavern.block.entity.DrinkController;
import ict.minesunshineone.tavern.plugin.KaleidoscopeTavernPlugin;
import net.momirealms.craftengine.bukkit.api.CraftEngineBlocks;
import net.momirealms.craftengine.bukkit.item.behavior.BlockItemBehavior;
import net.momirealms.craftengine.bukkit.plugin.BukkitCraftEngine;
import net.momirealms.craftengine.bukkit.util.AdventureModeUtils;
import net.momirealms.craftengine.bukkit.util.ItemStackUtils;
import net.momirealms.craftengine.core.plugin.config.Config;
import net.momirealms.craftengine.core.block.property.Property;
import net.momirealms.craftengine.core.entity.player.InteractionHand;
import net.momirealms.craftengine.core.entity.player.InteractionResult;
import net.momirealms.craftengine.core.util.Direction;
import net.momirealms.craftengine.core.util.Key;
import net.momirealms.craftengine.core.world.context.UseOnContext;
import net.momirealms.craftengine.libraries.antigrieflib.Flag;
import org.bukkit.Location;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.EquipmentSlot;
import java.util.*;
import java.util.function.BooleanSupplier;
import net.momirealms.craftengine.core.plugin.CraftEngine;

public final class ShakerItemBehavior extends BlockItemBehavior {
    private final KaleidoscopeTavernPlugin plugin;
    public ShakerItemBehavior(Key block, KaleidoscopeTavernPlugin plugin) { super(block); this.plugin = plugin; }
    @Override public InteractionResult useOnBlock(UseOnContext context) {
        if(!plugin.isEnabled()||context.getPlayer()==null||CraftEngine.instance().isReloading())return InteractionResult.FAIL;
        Player player = (Player) context.getPlayer().platformPlayer();
        if(!Bukkit.isOwnedByCurrentRegion(player)||player.getGameMode()==GameMode.SPECTATOR)return InteractionResult.FAIL;
        var pos = context.getClickedPos(); var world = (org.bukkit.World) context.getLevel().platformWorld();
        if(player.getWorld()!=world)return InteractionResult.FAIL;
        Location location = new Location(world, pos.x(), pos.y(), pos.z());
        if(!known(location))return InteractionResult.FAIL;
        var current=CraftEngineBlocks.getCustomBlockState(location.getBlock());
        EquipmentSlot hand=context.getHand()==InteractionHand.MAIN_HAND?EquipmentSlot.HAND:EquipmentSlot.OFF_HAND;
        var inventory=player.getInventory();ItemStack shaker=inventory.getItem(hand).clone();
        if(!ShakerData.shaker(shaker))return InteractionResult.FAIL;
        ItemStack result = ShakerData.result(shaker);
        if(current==null||!current.owner().value().id().asString().equals("kaleidoscope_tavern:empty_glassware")||result==null){
            var adjacent=pos.relative(context.getClickedFace());return known(new Location(world,adjacent.x(),adjacent.y(),adjacent.z()))?super.useOnBlock(context):InteractionResult.FAIL;
        }
        if(player.getGameMode()==GameMode.ADVENTURE&&!AdventureModeUtils.canPlace(ItemStackUtils.wrap(shaker),context.getLevel(),pos,
                (Config.simplifyAdventurePlaceCheck()?current.visualBlockState():current.customBlockState()).minecraftState()))return InteractionResult.PASS;
        if(shaker.getAmount()!=1||!ShakerData.shaker(shaker))return InteractionResult.FAIL;
        long activation=plugin.activation(),generation=plugin.contentGeneration();var origin=player.getLocation();var mode=player.getGameMode();int selected=inventory.getHeldItemSlot();var before=PreparedPlayerOutput.snapshot(inventory);
        var definition = CraftEngineBlocks.byId(Key.of(Items.id(result)));
        if (definition == null || definition.defaultState().behavior().getFirst(ict.minesunshineone.tavern.block.behavior.DrinkBehavior.class) == null) return InteractionResult.FAIL;
        var entity = context.getLevel().storageWorld().getBlockEntityAtIfLoaded(pos,false);
        DrinkController empty = entity == null ? null : entity.controller.get(DrinkController.class, 0);
        if (empty == null || empty.contents().size() != 1) return InteractionResult.FAIL;
        ItemStack saved = empty.contents().getFirst().asOne();
        if(!empty.matches(current,saved))return InteractionResult.FAIL;
        byte[] refund=saved.serializeAsBytes();if(refund.length>2_097_152)throw new IllegalArgumentException("Glassware data is too large to preserve safely");
        ItemStack poured = CocktailData.pour(plugin, result, ShakerData.ingredients(shaker));
        ItemStack cleared = shaker.clone();
        ShakerData.write(cleared, java.util.List.of(), null, plugin.cocktailIngredients());
        var next = definition.defaultState();
        Property<Direction> facing = current.getProperty("facing");
        if (facing != null) next = next.with(next.<Direction>getProperty("facing"), current.get(facing));
        Property<Boolean> water = current.getProperty("waterlogged");
        if (water != null) next = next.with(next.<Boolean>getProperty("waterlogged"), current.get(water));
        BooleanSupplier active=()->plugin.isEnabled()&&plugin.activation()==activation&&plugin.contentGeneration()==generation&&!CraftEngine.instance().isReloading()
                &&Bukkit.isOwnedByCurrentRegion(player)&&Bukkit.getPlayer(player.getUniqueId())==player&&player.getInventory()==inventory&&origin.equals(player.getLocation())&&mode==player.getGameMode()&&selected==inventory.getHeldItemSlot()&&known(location);
        BooleanSupplier allowed=()->{
            if(!active.getAsBoolean()||!empty.matches(current,saved)||!PreparedPlayerOutput.same(before,PreparedPlayerOutput.snapshot(inventory)))return false;
            for(var flag:new Flag[]{Flag.INTERACT,Flag.BREAK,Flag.PLACE})if(!BukkitCraftEngine.instance().antiGriefProvider().test(player,flag,location)||!active.getAsBoolean()||!empty.matches(current,saved)||!PreparedPlayerOutput.same(before,PreparedPlayerOutput.snapshot(inventory)))return false;
            return true;
        };
        var after=new ArrayList<>(before);after.set(hand==EquipmentSlot.HAND?selected:40,cleared);
        BooleanSupplier sourceValid=()->active.getAsBoolean()&&PreparedPlayerOutput.same(after,PreparedPlayerOutput.snapshot(inventory));
        DrinkController[] filled={null};boolean[] attempted={false};var destination=next;UUID playerId=player.getUniqueId();UUID[] ticket={null};
        boolean committed=PreparedPlayerOutput.replaceHand(player,hand,shaker,cleared,List.of(),plugin,allowed,()->{
            if(!sourceValid.getAsBoolean()||!empty.matches(current,saved))return false;attempted[0]=true;
            filled[0]=empty.replaceWith(destination,poured,sourceValid,()->{
                if(ticket[0]==null)ticket[0]=UUID.randomUUID();plugin.drinkReturns().remember(ticket[0],playerId,refund);plugin.drinkReturns().retry(player);
            });return filled[0]!=null;
        });
        if(attempted[0])try{
            if(committed)DrinkController.publish(location,current,destination);
            else if(known(location)&&CraftEngineBlocks.getCustomBlockState(location.getBlock())==current)DrinkController.publish(location,destination,current);
        }catch(RuntimeException|LinkageError notification){plugin.getLogger().log(java.util.logging.Level.WARNING,"Drink transaction finished but its block notification failed",notification);}
        if(!committed)return InteractionResult.FAIL;
        if(!active.getAsBoolean())return InteractionResult.SUCCESS_AND_CANCEL;
        world.playSound(location, "minecraft:item.bottle.fill", org.bukkit.SoundCategory.BLOCKS, 1, 1);
        world.spawnParticle(org.bukkit.Particle.EFFECT, location.add(0.5, 0.5, 0.5), 20, 0.1, 0.1, 0.1, 0.5, new org.bukkit.Particle.Spell(org.bukkit.Color.WHITE, 1));
        return InteractionResult.SUCCESS_AND_CANCEL;
    }
    private static boolean known(Location location){return location.getWorld().isChunkLoaded(location.getBlockX()>>4,location.getBlockZ()>>4)&&Bukkit.isOwnedByCurrentRegion(location);}
}
