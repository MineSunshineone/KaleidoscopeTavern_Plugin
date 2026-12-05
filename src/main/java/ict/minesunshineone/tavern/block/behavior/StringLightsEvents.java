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
    private final java.lang.reflect.Method reason, destroyed;
    public StringLightsEvents() {
        try {
            reason = Class.forName("net.minecraft.world.entity.Entity").getMethod("getRemovalReason");
            destroyed = Class.forName("net.minecraft.world.entity.Entity$RemovalReason").getMethod("shouldDestroy");
        } catch (ReflectiveOperationException error) { throw new IllegalStateException("Native entity removal API changed", error); }
    }
    @EventHandler(priority = EventPriority.MONITOR)
    public void removed(EntityRemoveFromWorldEvent event) {
        if (!(event.getEntity() instanceof org.bukkit.entity.ItemDisplay)) return;
        if (!StringLightsController.ownsAnchor(event.getEntity())) return;
        String id = event.getEntity().getPersistentDataContainer().get(BukkitFurnitureManager.FURNITURE_KEY, PersistentDataType.STRING);
        if (id == null || !StringLightRules.light(id)) return;
        // RemovalReason is set before this event; unloads and dimension transfers must retain the real lamp block.
        try {
            Object removal = reason.invoke(BukkitAdaptor.adapt(event.getEntity()).minecraftEntity());
            if (removal == null || !Boolean.TRUE.equals(destroyed.invoke(removal))) return;
        } catch (ReflectiveOperationException error) { Bukkit.getLogger().log(java.util.logging.Level.SEVERE, "Cannot classify tavern light removal", error); return; }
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
