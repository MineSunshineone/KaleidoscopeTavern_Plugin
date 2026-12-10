package ict.minesunshineone.tavern.effect;

import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.attribute.Attribute;

/**
 * Multi-version (1.21.1-26.3) Attribute lookups bridging 1.21.1 generic/player keys and 1.21.2+ unprefixed keys.
 */
public final class TavernAttributes {
    public static final Attribute STEP_HEIGHT = resolve("step_height", "generic.step_height");
    public static final Attribute BLOCK_INTERACTION_RANGE = resolve("block_interaction_range", "player.block_interaction_range");
    public static final Attribute ENTITY_INTERACTION_RANGE = resolve("entity_interaction_range", "player.entity_interaction_range");

    private TavernAttributes() { }

    private static Attribute resolve(String modernKey, String legacyKey) {
        Attribute modern = Registry.ATTRIBUTE.get(NamespacedKey.minecraft(modernKey));
        if (modern != null) {
            return modern;
        }
        Attribute legacy = Registry.ATTRIBUTE.get(NamespacedKey.minecraft(legacyKey));
        if (legacy != null) {
            return legacy;
        }
        throw new IllegalStateException("Cannot resolve Bukkit attribute: " + modernKey + " / " + legacyKey);
    }
}
