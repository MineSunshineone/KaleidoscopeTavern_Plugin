package ict.minesunshineone.tavern.item;

import java.util.function.BooleanSupplier;
import net.momirealms.craftengine.core.entity.player.InteractionResult;
import net.momirealms.craftengine.core.world.context.InteractEntityContext;
import org.bukkit.Location;

/** Use the real lamp/board block through native/Paper/CE rules, without a temporary replacement block. */
public final class LightBlockInteraction {
    private LightBlockInteraction() { }

    public static InteractionResult interact(InteractEntityContext context, Location anchor, BooleanSupplier valid) {
        return ItemCompatBridge.INSTANCE.interactBlock(context, anchor, valid);
    }
}
