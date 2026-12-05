package ict.minesunshineone.tavern.item;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import java.util.List;
import java.util.ArrayList;
import ict.minesunshineone.kaleidoscope.plugin.AddonPlugin;
import ict.minesunshineone.tavern.block.behavior.DrinkBehavior;
import net.momirealms.craftengine.bukkit.api.CraftEngineBlocks;
import net.momirealms.craftengine.core.util.Key;

public final class DrinkData {
    private static final NamespacedKey QUALITY = new NamespacedKey("kaleidoscope_tavern", "brew_level");
    private DrinkData() { }
    private static DrinkBehavior behavior(String id){
        var block=CraftEngineBlocks.byId(Key.of(id));
        return block==null?null:block.defaultState().behavior().getFirst(DrinkBehavior.class);
    }
    public static boolean isDrink(String id){return behavior(id)!=null;}
    public static boolean bottled(AddonPlugin plugin,String id) {
        var behavior=behavior(id);
        return behavior!=null?behavior.bottled:plugin.getConfig().getStringList("bottled-drinks").contains(id);
    }

    public static int quality(ItemStack item) {
        return Math.clamp(item.getPersistentDataContainer().getOrDefault(QUALITY, PersistentDataType.INTEGER, 0), 0, 6);
    }

    public static void quality(ItemStack item, int level) {
        int value = Math.clamp(level, 0, 6);
        item.editMeta(meta -> {
            int previous=meta.getPersistentDataContainer().getOrDefault(QUALITY,PersistentDataType.INTEGER,0);
            meta.lore(qualityLore(meta.lore(),previous,value));
            meta.getPersistentDataContainer().set(QUALITY, PersistentDataType.INTEGER, value);
        });
    }
    static List<Component> qualityLore(List<Component> existing,int previous,int value) {
        var lore=existing==null?new ArrayList<Component>():new ArrayList<>(existing);
        int line=previous>0?lore.indexOf(qualityLine(previous)):-1;
        if(line<0&&previous>0)line=lore.indexOf(Component.text("发酵品质："+previous+"/6"));
        if(value<=0){if(line>=0)lore.remove(line);}
        else if(line>=0)lore.set(line,qualityLine(value));else lore.add(qualityLine(value));
        return List.copyOf(lore);
    }
    static Component qualityLine(int value){
        return Component.translatable("tooltip.kaleidoscope_tavern.bottle_block.brew_level",
                Component.translatable("message.kaleidoscope_tavern.barrel.brew_level."+value))
                .color(NamedTextColor.GRAY).decoration(TextDecoration.ITALIC,false);
    }
}
