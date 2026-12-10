package ict.minesunshineone.tavern.item;

import java.util.function.BooleanSupplier;
import net.momirealms.craftengine.core.entity.player.InteractionResult;
import org.bukkit.Location;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Player;
import org.bukkit.inventory.EquipmentSlot;

/** Native bucket rules at the hitbox's real block, with a per-call Bukkit event result for Folia. */
public final class LightWaterInteraction {
    private LightWaterInteraction() { }

    public static boolean permitted(Player player, Location location) {
        return ItemCompatBridge.INSTANCE.permittedWater(player, location);
    }

    public static InteractionResult interact(Player player, EquipmentSlot hand, Location anchor, BlockFace face, BooleanSupplier valid) {
        return ItemCompatBridge.INSTANCE.interactWater(player, hand, anchor, face, valid);
    }
}
