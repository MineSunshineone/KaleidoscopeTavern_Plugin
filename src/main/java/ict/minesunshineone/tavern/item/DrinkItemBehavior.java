package ict.minesunshineone.tavern.item;

import net.momirealms.craftengine.bukkit.item.behavior.BlockItemBehavior;
import net.momirealms.craftengine.core.entity.player.InteractionHand;
import net.momirealms.craftengine.core.entity.player.InteractionResult;
import net.momirealms.craftengine.core.util.Key;
import net.momirealms.craftengine.core.world.context.UseOnContext;

/** Empty containers place normally; filled drinks place while sneaking and otherwise remain drinkable. */
public final class DrinkItemBehavior extends BlockItemBehavior {
    private final boolean drinkable;
    public DrinkItemBehavior(Key block, boolean drinkable) { super(block); this.drinkable = drinkable; }
    @Override public InteractionResult useOnBlock(UseOnContext context) {
        if (!drinkable || context.getPlayer() == null || context.isSecondaryUseActive()) return super.useOnBlock(context);
        org.bukkit.entity.Player player = (org.bukkit.entity.Player) context.getPlayer().platformPlayer();
        player.startUsingItem(context.getHand() == InteractionHand.MAIN_HAND ? org.bukkit.inventory.EquipmentSlot.HAND : org.bukkit.inventory.EquipmentSlot.OFF_HAND);
        return InteractionResult.SUCCESS_AND_CANCEL;
    }
}
