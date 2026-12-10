package ict.minesunshineone.tavern.item;

import org.bukkit.Location;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Snowball;

/** Uses native throwing/fire rules, including soul fire, attached fire and portal checks. */
final class NativeMolotov {
    private NativeMolotov() { }

    static void shoot(Snowball projectile, LivingEntity shooter) {
        ItemCompatBridge.INSTANCE.shootMolotov(projectile, shooter);
    }

    static Object facing(Snowball projectile) {
        return ItemCompatBridge.INSTANCE.molotovFacing(projectile);
    }

    static BlockData fire(Location location, Object facing) {
        return ItemCompatBridge.INSTANCE.molotovFire(location, facing);
    }
}
