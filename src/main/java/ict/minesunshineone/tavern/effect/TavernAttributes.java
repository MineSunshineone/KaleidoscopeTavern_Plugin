package ict.minesunshineone.tavern.effect;

import java.util.Objects;
import net.kaleidoscope.lib.compat.RegistryCompat;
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
        return Objects.requireNonNull(
                RegistryCompat.attribute(modernKey, legacyKey),
                "Cannot resolve Bukkit attribute: " + modernKey + " / " + legacyKey);
    }
}
