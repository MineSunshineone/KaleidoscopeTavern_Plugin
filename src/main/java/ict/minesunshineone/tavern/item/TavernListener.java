package ict.minesunshineone.tavern.item;

import ict.minesunshineone.kaleidoscope.util.Items;
import ict.minesunshineone.tavern.plugin.KaleidoscopeTavernPlugin;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.GameMode;
import org.bukkit.inventory.ItemStack;
import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.consumable.ItemUseAnimation;

public final class TavernListener {
    private final KaleidoscopeTavernPlugin plugin;

    public TavernListener(KaleidoscopeTavernPlugin plugin) { this.plugin = plugin; }

    public void consume(LivingEntity player, ItemStack item) {
        String id = Items.id(item);
        if(player instanceof Player actor&&actor.getGameMode()==GameMode.CREATIVE&&(id.startsWith(plugin.namespace()+":")||DrinkData.isDrink(id))){
            var consumable=item.getData(DataComponentTypes.CONSUMABLE);var remainder=item.getData(DataComponentTypes.USE_REMAINDER);
            // The source's IHasContainer returns a container in creative; vanilla USE_REMAINDER does not.
            if(consumable!=null&&consumable.animation()==ItemUseAnimation.DRINK&&remainder!=null)plugin.foodReturns().defer(actor,remainder.transformInto());
        }
        if (!plugin.effectProfiles().contains(id) && !CocktailData.signature(item)) return;
        boolean bottled = DrinkData.bottled(plugin,id);
        int quality = bottled ? DrinkData.quality(item) : 1;
        if (bottled && quality < 1) return;
        if (CocktailData.signature(item)) plugin.effectProfiles().applyEffects(player, CocktailData.effects(plugin, item), plugin.effects());
        else plugin.effectProfiles().apply(player, id, quality, plugin.effects());
    }
}
