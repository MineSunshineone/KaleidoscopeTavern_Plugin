package ict.minesunshineone.tavern.block.behavior;

import ict.minesunshineone.tavern.block.entity.StringLightsController;
import net.momirealms.craftengine.bukkit.api.event.*;
import net.momirealms.craftengine.bukkit.plugin.BukkitCraftEngine;
import net.momirealms.craftengine.libraries.antigrieflib.Flag;
import org.bukkit.*;
import org.bukkit.event.*;
import com.destroystokyo.paper.event.entity.EntityRemoveFromWorldEvent;
import net.momirealms.craftengine.bukkit.api.BukkitAdaptor;
import net.momirealms.craftengine.bukkit.entity.furniture.BukkitFurnitureManager;
import ict.minesunshineone.tavern.recipe.StringLightRules;
import org.bukkit.persistence.PersistentDataType;

public final class StringLightsEvents implements Listener {
    @EventHandler(priority = EventPriority.MONITOR)
    public void removed(EntityRemoveFromWorldEvent event) {
        if (!(event.getEntity() instanceof org.bukkit.entity.ItemDisplay)) return;
        if (!StringLightsController.ownsAnchor(event.getEntity())) return;
        String id = event.getEntity().getPersistentDataContainer().get(BukkitFurnitureManager.FURNITURE_KEY, PersistentDataType.STRING);
        if (id == null || !StringLightRules.light(id)) return;
        // RemovalReason is set before this event; unloads and dimension transfers must retain the real lamp block.
        net.minecraft.world.entity.Entity.RemovalReason removal = ((net.minecraft.world.entity.Entity) BukkitAdaptor.adapt(event.getEntity()).minecraftEntity()).getRemovalReason();
        if (removal == null || !removal.shouldDestroy()) return;
        var location = event.getEntity().getLocation();
        var controller = StringLightsController.at(location);
        if (controller == null) StringLightsController.cleanupUnlinked(location);
        else if (controller.represents(event.getEntity().getUniqueId())) controller.metadataRemoved();
    }
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void place(FurniturePlaceEvent event) {
        var controller = event.furniture().controller.get(StringLightsController.class, 0);
        if (controller == null) return;
        try { if (!controller.stage(event.player())) event.setCancelled(true); }
        catch (RuntimeException invalid) { event.setCancelled(true); Bukkit.getLogger().log(java.util.logging.Level.SEVERE, "Cannot place tavern light anchor", invalid); }
    }
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void breaking(FurnitureBreakEvent event) {
        var controller = event.furniture().controller.get(StringLightsController.class, 0);
        if (controller == null) return;
        if (!controller.owned() || !Bukkit.isOwnedByCurrentRegion(event.player()) || !BukkitCraftEngine.instance().antiGriefProvider().test(event.player(), Flag.BREAK, controller.anchor())) event.setCancelled(true);
        if (!Boolean.TRUE.equals(event.location().getWorld().getGameRuleValue(GameRules.BLOCK_DROPS))) event.setDropItems(false);
    }
}
