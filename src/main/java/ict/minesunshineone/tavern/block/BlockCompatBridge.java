package ict.minesunshineone.tavern.block;

import ict.minesunshineone.tavern.compat.CompatLoader;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;

/**
 * Isolated NMS/CraftBukkit operations for tavern blocks and entities, implemented in src/compat/java.
 */
public interface BlockCompatBridge {
    BlockCompatBridge INSTANCE = CompatLoader.create(
            "ict.minesunshineone.tavern.block.compat.TavernBlockCompat", BlockCompatBridge.class);

    boolean projectileMayInteract(Object nmsLevel, Object nmsProjectile, int x, int y, int z);

    boolean shouldDestroyRemovalReason(Entity entity);

    int[] dyeTextColors();

    Class<?> livingEntityClass();

    float biomeBaseTemperature(Object level, Object blockPos);

    boolean handleBlockSpreadEvent(Object level, Object sourcePos, Object targetPos, Object nmsBlockState, int flags);

    Entity mountWetSofaSeat(Player player, double x, int y, double z, float yaw, double seatedFeetY);

    void beforeRemoveWetSofaSeat(Entity entity);

    void openBoardEditor(Player player, boolean sandwich, String initialText,
                         ict.minesunshineone.tavern.block.entity.BoardTextData.Alignment initialAlignment,
                         int limit,
                         java.util.function.BiConsumer<String, ict.minesunshineone.tavern.block.entity.BoardTextData.Alignment> onSave);
}
