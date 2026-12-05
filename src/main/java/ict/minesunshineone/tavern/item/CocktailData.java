package ict.minesunshineone.tavern.item;

import com.google.gson.*;
import ict.minesunshineone.kaleidoscope.effect.EffectProfiles.Effect;
import ict.minesunshineone.kaleidoscope.util.Items;
import ict.minesunshineone.tavern.plugin.KaleidoscopeTavernPlugin;
import ict.minesunshineone.tavern.recipe.MixologyRules;
import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.CustomModelData;
import org.bukkit.Color;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.PotionMeta;
import org.bukkit.persistence.PersistentDataType;
import java.util.*;

/** A poured signature stores the merged outcome, so later CE reloads cannot change an existing drink. */
public final class CocktailData {
    private static final NamespacedKey EFFECTS = new NamespacedKey("kaleidoscope_tavern", "cocktail_effects");
    private static final NamespacedKey LEGACY = new NamespacedKey("kaleidoscope_tavern", "cocktail_ingredients");
    private CocktailData() { }
    public static boolean signature(ItemStack item) { return Items.id(item).equals("kaleidoscope_tavern:signature_cocktail"); }
    public static ItemStack pour(KaleidoscopeTavernPlugin plugin, ItemStack result, List<ItemStack> ingredients) {
        ItemStack drink = result.asOne();
        if (!signature(drink)) return drink;
        List<Effect> effects = new ArrayList<>();
        List<Integer> colors = new ArrayList<>();
        for (ItemStack ingredient : ingredients) {
            if (ingredient.getItemMeta() instanceof PotionMeta potion) {
                colors.add(0xffffff);
                for (var effect : potion.getAllEffects()) effects.add(new Effect(effect.getType().getKey().toString(),
                        Math.max(1, effect.getDuration() / 20 * 20), effect.getAmplifier(), 1));
                continue;
            }
            var definition = plugin.cocktailIngredients().get(Items.id(ingredient));
            if (definition != null && definition.color() >= 0) colors.add(definition.color());
            int quality = DrinkData.quality(ingredient);
            if (quality > 0) effects.addAll(plugin.effectProfiles().effects(Items.id(ingredient), quality));
        }
        List<Effect> merged = MixologyRules.merge(effects);
        String snapshot = encode(merged);
        drink.editMeta(meta -> meta.getPersistentDataContainer().set(EFFECTS, PersistentDataType.STRING, snapshot));
        var previous=drink.getData(DataComponentTypes.CUSTOM_MODEL_DATA);var model=CustomModelData.customModelData().addColors(List.of(Color.fromRGB(MixologyRules.mixColors(colors))));
        if(previous!=null){model.addFloats(previous.floats()).addFlags(previous.flags()).addStrings(previous.strings());if(previous.colors().size()>1)model.addColors(previous.colors().subList(1,previous.colors().size()));}
        drink.setData(DataComponentTypes.CUSTOM_MODEL_DATA,model.build());
        return drink;
    }
    public static List<Effect> effects(KaleidoscopeTavernPlugin plugin, ItemStack item) {
        String raw = item.getPersistentDataContainer().get(EFFECTS, PersistentDataType.STRING);
        String legacy = item.getPersistentDataContainer().get(LEGACY, PersistentDataType.STRING);
        return effects(raw,legacy,id->plugin.effectProfiles().effects(id,4));
    }
    public static List<Effect> effects(String raw,String legacy,java.util.function.Function<String,List<Effect>> lookup){
        if (raw != null) return decode(raw);
        if (legacy == null || legacy.isEmpty()) return List.of();
        if(legacy.length()>65536)throw new IllegalArgumentException("Legacy cocktail ingredients are too large");
        String[] ids = legacy.split(",", -1);
        if (ids.length > 3) throw new IllegalArgumentException("Invalid legacy cocktail ingredients");
        List<Effect> effects = new ArrayList<>();
        // v0.1 discarded original quality and potion data. Retain its recorded level-four behavior for existing items.
        for (String id : ids) {
            if (NamespacedKey.fromString(id) == null) throw new IllegalArgumentException("Invalid legacy cocktail ingredient");
            effects.addAll(lookup.apply(id));
        }
        return List.copyOf(effects);
    }
    public static String encode(List<Effect> effects) {
        if (effects.size() > 128) throw new IllegalArgumentException("Too many cocktail effects");
        JsonArray array = new JsonArray();
        for (Effect effect : effects) {
            validate(effect);
            JsonObject entry = new JsonObject();
            entry.addProperty("id", effect.id()); entry.addProperty("ticks", effect.ticks());
            entry.addProperty("amplifier", effect.amplifier()); entry.addProperty("probability", effect.probability());
            array.add(entry);
        }
        return array.toString();
    }
    public static List<Effect> decode(String raw) {
        if (raw.length() > 65536) throw new IllegalArgumentException("Cocktail effects are too large");
        JsonArray array = JsonParser.parseString(raw).getAsJsonArray();
        if (array.size() > 128) throw new IllegalArgumentException("Too many cocktail effects");
        List<Effect> effects = new ArrayList<>();
        for (var value : array) {
            var entry = value.getAsJsonObject();
            Effect effect = new Effect(entry.get("id").getAsString(), entry.get("ticks").getAsInt(),
                    entry.get("amplifier").getAsInt(), entry.get("probability").getAsDouble());
            validate(effect); effects.add(effect);
        }
        return List.copyOf(effects);
    }
    private static void validate(Effect effect) {
        if (NamespacedKey.fromString(effect.id()) == null || effect.ticks() < 1 || effect.ticks() > ict.minesunshineone.kaleidoscope.effect.EffectClock.MAX_TICKS
                || effect.amplifier() < 0 || effect.amplifier() > 255 || !Double.isFinite(effect.probability())
                || effect.probability() < 0 || effect.probability() > 1) throw new IllegalArgumentException("Invalid cocktail effect");
    }
}
