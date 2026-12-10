package ict.minesunshineone.tavern.item;

import net.kaleidoscope.lib.item.Items;
import ict.minesunshineone.tavern.recipe.CocktailIngredients;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import java.util.*;

/** Full ingredient stacks and the undelivered result travel with the shaker item. */
public final class ShakerData {
    private static final NamespacedKey STORAGE = key("shaker_stacks"), RESULT = key("shaker_result");
    private static final NamespacedKey LEGACY = key("shaker_contents"), STARTED = key("shaker_started");
    private static final int LIMIT = 2_097_152;
    private static final String LORE_MARKER="kaleidoscope_tavern:shaker_contents";
    public record Stamp(byte[] storage,String legacy,byte[] result){
        public Stamp {if(storage!=null&&storage.length>LIMIT||result!=null&&result.length>LIMIT)throw new IllegalArgumentException("Shaker data is too large");storage=storage==null?null:storage.clone();result=result==null?null:result.clone();}
        public boolean same(Stamp other){return Arrays.equals(storage,other.storage)&&Objects.equals(legacy,other.legacy)&&Arrays.equals(result,other.result);}
    }
    private ShakerData() { }
    private static NamespacedKey key(String key) { return new NamespacedKey("kaleidoscope_tavern", key); }
    public static boolean shaker(ItemStack item) { return Items.id(item).equals("kaleidoscope_tavern:shaker"); }
    public static ItemStack repairUse(ItemStack item){
        if(item==null||item.isEmpty()||!shaker(item))return null;
        Map<String,Object> current=TavernDataComponents.consumableMap(item);
        if(current==null||!"drink".equals(TavernDataComponents.consumableAnimation(current))||TavernDataComponents.consumableSeconds(current)!=3600f||TavernDataComponents.consumableHasParticles(current)||!TavernDataComponents.consumableEffectsEmpty(current)||!"minecraft:intentionally_empty".equals(TavernDataComponents.consumableSound(current)))return null;
        ItemStack template=Items.create("kaleidoscope_tavern:shaker",1);
        Map<String,Object> next=template==null?null:TavernDataComponents.consumableMap(template);
        if(next==null||!"none".equals(TavernDataComponents.consumableAnimation(next)))return null;
        ItemStack fixed=item.clone();
        current.put("animation","none");
        TavernDataComponents.setConsumableMap(fixed,current);
        return fixed;
    }
    public static boolean legacy(ItemStack item) { return !item.getPersistentDataContainer().has(STORAGE) && item.getPersistentDataContainer().has(LEGACY); }
    public static boolean legacyLore(ItemStack item){
        var data=item.getPersistentDataContainer();if(!data.has(STORAGE)&&!data.has(LEGACY)&&!data.has(RESULT))return false;
        var lore=item.getItemMeta().lore();return lore==null||lore.stream().noneMatch(line->LORE_MARKER.equals(line.insertion()));
    }
    public static ItemStack repairLore(ItemStack item,CocktailIngredients definitions){
        ItemStack result=result(item);var contents=result==null?ingredients(item):List.<ItemStack>of();var current=item.getItemMeta().lore();
        var next=mergeLore(current,lines(contents,result,null),lines(contents,result,definitions));
        if(next.equals(current==null?List.of():current))return null;
        var repaired=item.clone();repaired.editMeta(meta->meta.lore(next));return repaired;
    }
    public static Stamp stamp(ItemStack item){var data=item.getPersistentDataContainer();return new Stamp(data.get(STORAGE,PersistentDataType.BYTE_ARRAY),data.get(LEGACY,PersistentDataType.STRING),data.get(RESULT,PersistentDataType.BYTE_ARRAY));}
    public static List<ItemStack> ingredients(ItemStack shaker) {
        byte[] bytes = shaker.getPersistentDataContainer().get(STORAGE, PersistentDataType.BYTE_ARRAY);
        if (bytes == null) {
            String old = shaker.getPersistentDataContainer().get(LEGACY, PersistentDataType.STRING);
            if (old == null || old.isEmpty()) return List.of();
            String[] ids = old.split(",", -1);
            if (ids.length > 3) throw new IllegalArgumentException("Too many legacy shaker ingredients");
            List<ItemStack> items = new ArrayList<>();
            for (String id : ids) {
                ItemStack item = Items.create(id, 1);
                if (item == null) throw new IllegalArgumentException("Missing legacy shaker ingredient: " + id);
                // The old port stored only IDs and accepted bottles at quality four or above.
                DrinkData.quality(item, 4); items.add(item);
            }
            return List.copyOf(items);
        }
        if (bytes.length > LIMIT || bytes.length < 5) throw new IllegalArgumentException("Invalid shaker data size");
        var buffer = java.nio.ByteBuffer.wrap(bytes); buffer.get(); int count = buffer.getInt();
        if (count < 0 || count > 3) throw new IllegalArgumentException("Invalid shaker ingredient count");
        for (int i = 0; i < count; i++) {
            if (buffer.remaining() < 4) throw new IllegalArgumentException("Truncated shaker ingredient");
            int length = buffer.getInt();
            if (length < 0 || length > buffer.remaining()) throw new IllegalArgumentException("Invalid shaker ingredient length");
            buffer.position(buffer.position() + length);
        }
        if (buffer.hasRemaining()) throw new IllegalArgumentException("Unexpected shaker ingredient bytes");
        List<ItemStack> result = Arrays.stream(ItemStack.deserializeItemsFromBytes(bytes)).map(item -> {
            if (item == null || item.isEmpty()) throw new IllegalArgumentException("Empty shaker ingredient");
            return item.asOne();
        }).toList();
        return List.copyOf(result);
    }
    public static ItemStack result(ItemStack shaker) {
        byte[] data = shaker.getPersistentDataContainer().get(RESULT, PersistentDataType.BYTE_ARRAY);
        if (data == null) return null;
        if (data.length == 0 || data.length > LIMIT) throw new IllegalArgumentException("Invalid shaker result size");
        ItemStack result = ItemStack.deserializeBytes(data);
        if (result.isEmpty()) throw new IllegalArgumentException("Empty shaker result");
        return result.asOne();
    }
    public static void write(ItemStack shaker, List<ItemStack> ingredients, ItemStack result, CocktailIngredients definitions) {
        if (ingredients.size() > 3 || ingredients.stream().anyMatch(item -> item == null || item.isEmpty())) throw new IllegalArgumentException("Invalid shaker inventory");
        byte[] storage = ItemStack.serializeItemsAsBytes(ingredients.stream().map(ItemStack::asOne).toList());
        byte[] output = result == null ? null : result.asOne().serializeAsBytes();
        if (storage.length > LIMIT || output != null && output.length > LIMIT) throw new IllegalArgumentException("Shaker data is too large");
        List<Component> before;
        try{ItemStack previous=result(shaker);before=lines(previous==null?ingredients(shaker):List.of(),previous,null);}catch(IllegalArgumentException invalid){before=List.of();}
        List<Component> lore=mergeLore(shaker.getItemMeta().lore(),before,lines(ingredients,result,definitions));
        shaker.editMeta(meta -> {
            var data = meta.getPersistentDataContainer();
            data.remove(LEGACY); data.remove(STARTED);
            if (ingredients.isEmpty()) data.remove(STORAGE); else data.set(STORAGE, PersistentDataType.BYTE_ARRAY, storage);
            if (output == null) data.remove(RESULT); else data.set(RESULT, PersistentDataType.BYTE_ARRAY, output);
            meta.lore(lore);
        });
    }
    private static List<Component> lines(List<ItemStack> ingredients,ItemStack result,CocktailIngredients definitions){
        List<Component> lines=new ArrayList<>();
        if(result!=null)lines.add(definitions==null?legacyLine(result):line(TavernDataComponents.effectiveName(result),-1));
        else for(var ingredient:ingredients){var definition=definitions==null?null:definitions.get(Items.id(ingredient));lines.add(definitions==null?legacyLine(ingredient):line(TavernDataComponents.effectiveName(ingredient),definition==null?-1:definition.color()));}
        return lines;
    }
    private static Component legacyLine(ItemStack item){return Component.text("▶ ",NamedTextColor.GRAY).append(TavernDataComponents.effectiveName(item)).decoration(TextDecoration.ITALIC,false);}
    static Component line(Component name,int color){return Component.text("▶ ",NamedTextColor.GRAY).append(name.color(color<0?NamedTextColor.GRAY:net.kyori.adventure.text.format.TextColor.color(color))).decoration(TextDecoration.ITALIC,false).insertion(LORE_MARKER);}
    static List<Component> mergeLore(List<Component> current,List<Component> before,List<Component> generated){
        var extra=current==null?new ArrayList<Component>():new ArrayList<>(current);
        boolean marked=extra.removeIf(line->LORE_MARKER.equals(line.insertion()));
        if(!marked&&extra.size()>=before.size()&&extra.subList(0,before.size()).equals(before))extra.subList(0,before.size()).clear();
        var oldUsage=Component.text("放置装填，空手拿起；手持右键摇制，松手定成品",NamedTextColor.DARK_GRAY).decoration(TextDecoration.ITALIC,false);
        if(!extra.isEmpty()&&extra.getFirst().equals(oldUsage))extra.removeFirst();var result=new ArrayList<>(generated);result.addAll(extra);return List.copyOf(result);
    }
}
