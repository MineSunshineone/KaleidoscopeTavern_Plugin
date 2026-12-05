package ict.minesunshineone.tavern.block.behavior;

import ict.minesunshineone.kaleidoscope.effect.EffectProfiles.Effect;
import ict.minesunshineone.tavern.block.entity.DrinkController;
import ict.minesunshineone.tavern.item.DrinkData;
import ict.minesunshineone.tavern.item.DrinkSplash;
import ict.minesunshineone.tavern.plugin.KaleidoscopeTavernPlugin;
import net.momirealms.craftengine.bukkit.api.BukkitAdaptor;
import net.momirealms.craftengine.bukkit.api.CraftEngineBlocks;
import net.momirealms.craftengine.bukkit.plugin.BukkitCraftEngine;
import net.momirealms.craftengine.core.world.BlockPos;
import net.momirealms.craftengine.libraries.antigrieflib.Flag;
import org.bukkit.*;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.entity.*;
import org.bukkit.event.block.BlockBreakEvent;
import java.util.*;

public final class DrinkEvents implements Listener {
    private final KaleidoscopeTavernPlugin plugin;
    public DrinkEvents(KaleidoscopeTavernPlugin plugin) { this.plugin = plugin; }
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void drops(BlockBreakEvent event) {
        var block = event.getBlock();
        var state = CraftEngineBlocks.getCustomBlockState(block);
        if (state == null || state.behavior().getFirst(DrinkBehavior.class) == null) return;
        var entity = BukkitAdaptor.adapt(block.getWorld()).storageWorld().getBlockEntityAtIfLoaded(new BlockPos(block.getX(), block.getY(), block.getZ()));
        DrinkController controller = entity == null ? null : entity.controller.get(DrinkController.class, 0);
        if (controller != null) {
            if (!controller.pendingDelivery() && event.isDropItems() && event.getPlayer().getGameMode() != GameMode.CREATIVE) controller.allowDrops();
            else controller.suppressDrops();
        }
    }
    public static void shatter(KaleidoscopeTavernPlugin plugin, Projectile projectile, org.bukkit.block.Block block) {
        if(!plugin.isEnabled()||!Bukkit.isOwnedByCurrentRegion(block.getLocation()))return;
        var state = CraftEngineBlocks.getCustomBlockState(block);
        DrinkBehavior behavior = state == null ? null : state.behavior().getFirst(DrinkBehavior.class);
        if (behavior == null) return;
        var storage=BukkitAdaptor.adapt(block.getWorld()).storageWorld();var pos=new BlockPos(block.getX(),block.getY(),block.getZ());var entity=storage.getBlockEntityAtIfLoaded(pos,false);
        DrinkController controller=entity==null?null:entity.controller.get(DrinkController.class,0);
        if(controller==null||!entity.isValid()||entity.blockState!=state||controller.pendingDelivery())return;
        var before=controller.contents().stream().map(org.bukkit.inventory.ItemStack::clone).toList();long activation=plugin.activation(),generation=plugin.contentGeneration();
        var shooter = projectile.getShooter();
        if (shooter instanceof Player player) {
            if (!Bukkit.isOwnedByCurrentRegion(player) || !BukkitCraftEngine.instance().antiGriefProvider().test(player, Flag.BREAK, block.getLocation())) return;
        } else if (shooter instanceof Entity && !Boolean.TRUE.equals(block.getWorld().getGameRuleValue(GameRules.MOB_GRIEFING))) return;
        if(!plugin.isEnabled()||plugin.activation()!=activation||plugin.contentGeneration()!=generation||!Bukkit.isOwnedByCurrentRegion(block.getLocation())
                ||shooter instanceof Player player&&!Bukkit.isOwnedByCurrentRegion(player)||CraftEngineBlocks.getCustomBlockState(block)!=state
                ||storage.getBlockEntityAtIfLoaded(pos,false)!=entity||!controller.matches(state,before))return;
        var contents = controller.shatter();
        if(contents==null)return;
        if (controller.itemId().equals("kaleidoscope_tavern:molotov") && plugin.molotovs() != null)
            plugin.molotovs().stationary(block.getLocation().add(.5, .5, .5), shooter);
        if (behavior.bottled) contents.stream().max(Comparator.comparingInt(DrinkData::quality)).filter(item -> DrinkData.quality(item) > 0)
                .ifPresent(item -> DrinkSplash.spawn(plugin, block.getLocation(), item, DrinkData.quality(item), shooter));
        block.getWorld().playSound(block.getLocation(), "minecraft:block.glass.break", 1, 1);
        block.getWorld().spawnParticle(Particle.BLOCK, block.getLocation().add(0.5, 0.5, 0.5), 24, 0.2, 0.3, 0.2, Material.GLASS.createBlockData());
    }
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void splash(PotionSplashEvent event) {
        if (event instanceof io.papermc.paper.event.entity.WaterBottleSplashEvent) return;
        List<Effect> effects;
        try { effects = DrinkSplash.effects(event.getPotion()); }
        catch (RuntimeException error) { plugin.getLogger().warning("Invalid persisted drink splash data: " + error.getMessage()); return; }
        if (effects.isEmpty()) return;
        for (LivingEntity target : event.getAffectedEntities()) {
            List<Effect> scaled = scaledEffects(effects, event.getIntensity(target), plugin.effects()::instant);
            if (!scaled.isEmpty()) target.getScheduler().run(plugin, task -> plugin.effectProfiles().applyEffects(target, scaled, plugin.effects()), null);
        }
    }

    static List<Effect> scaledEffects(List<Effect> effects, double intensity, java.util.function.Predicate<String> instant) {
        if (!Double.isFinite(intensity) || intensity <= 0) return List.of();
        return effects.stream().map(effect -> instant.test(effect.id()) ? effect
                : new Effect(effect.id(), (int) (effect.ticks() * intensity + 0.5), effect.amplifier(), 1))
                .filter(effect -> instant.test(effect.id()) || effect.ticks() > 20).toList();
    }
}
