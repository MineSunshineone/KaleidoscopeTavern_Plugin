package ict.minesunshineone.tavern.block.entity;

import ict.minesunshineone.tavern.block.BlockCompatBridge;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;

/** Keeps the native seat exit separate from the visual passenger attachment. */
public final class WetSofaSeat {
    private WetSofaSeat() { }

    static Entity mount(Player player, double x, int y, double z, float yaw, double seatedFeetY) {
        return BlockCompatBridge.INSTANCE.mountWetSofaSeat(player, x, y, z, yaw, seatedFeetY);
    }

    public static void beforeRemove(Entity entity) {
        BlockCompatBridge.INSTANCE.beforeRemoveWetSofaSeat(entity);
    }
}
