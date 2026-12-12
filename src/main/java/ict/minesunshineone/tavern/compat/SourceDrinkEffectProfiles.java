package ict.minesunshineone.tavern.compat;

import net.kaleidoscope.lib.util.CeYaml;
import net.momirealms.craftengine.core.plugin.config.ConfigSection;
import net.momirealms.craftengine.core.util.Key;
import org.bukkit.configuration.ConfigurationSection;

import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.zip.ZipInputStream;

/** Recognize exact shipped profiles mistakenly marked as ticks, without rewriting server packs. */
public final class SourceDrinkEffectProfiles {
    private static final String SECTION = "kaleidoscope_tavern:effects";
    private static final String UNIT = "duration-unit";
    private static final Set<String> FILES = Set.of("configuration/effect/food_effects.yml");
    private static final int MAX_BYTES = 2_097_152;
    private final Map<Path, Map<String, Map<String, Object>>> defaults;

    private SourceDrinkEffectProfiles(Map<Path, Map<String, Map<String, Object>>> defaults) {
        this.defaults = Map.copyOf(defaults);
    }

    public static SourceDrinkEffectProfiles load(Path packRoot, InputStream bundled) throws IOException {
        return load(packRoot, bundled, FILES);
    }

    public static SourceDrinkEffectProfiles load(Path packRoot, InputStream bundled, Set<String> files) throws IOException {
        if (bundled == null) throw new IOException("Missing built-in Tavern pack");
        var defaults = new HashMap<Path, Map<String, Map<String, Object>>>();
        try (var zip = new ZipInputStream(bundled)) {
            for (var entry = zip.getNextEntry(); entry != null; entry = zip.getNextEntry()) {
                if (entry.isDirectory() || !files.contains(entry.getName())) continue;
                var bytes = zip.readNBytes(MAX_BYTES + 1);
                if (bytes.length > MAX_BYTES) throw new IOException("Oversized drink effect defaults " + entry.getName());
                var data = CeYaml.load(new String(bytes, StandardCharsets.UTF_8)).getConfigurationSection(SECTION);
                if (data == null) throw new IOException("Missing source drink section in " + entry.getName());
                var profiles = new HashMap<String, Map<String, Object>>();
                for (var id : data.getKeys(false)) {
                    var profile = data.getConfigurationSection(id);
                    if (profile == null || !"seconds".equals(profile.getString(UNIT)))
                        throw new IOException("Source profile has no seconds unit: " + id);
                    var previouslyShipped = new HashMap<>(profile.getValues(false));
                    previouslyShipped.put(UNIT,"ticks");
                    profiles.put(id, Map.copyOf(previouslyShipped));
                }
                if (defaults.put(packRoot.resolve(entry.getName()).toAbsolutePath().normalize(), Map.copyOf(profiles)) != null)
                    throw new IOException("Duplicate built-in drink file " + entry.getName());
            }
        }
        if (defaults.size() != files.size()) throw new IOException("Incomplete source drink defaults");
        return new SourceDrinkEffectProfiles(defaults);
    }

    public boolean matches(Path file, Key item, ConfigSection profile) {
        var dir = defaults.get(file.toAbsolutePath().normalize());
        if (dir == null) return false;
        var expected = dir.get(item.asString());
        return expected != null && same(expected, profile.values());
    }

    private static boolean same(Object expected, Object actual) {
        if (expected instanceof ConfigurationSection section) expected = section.getValues(false);
        if (expected instanceof Map<?, ?> a && actual instanceof Map<?, ?> b) {
            if (!a.keySet().equals(b.keySet())) return false;
            for (var key : a.keySet()) if (!same(a.get(key), b.get(key))) return false;
            return true;
        }
        if (expected instanceof List<?> a && actual instanceof List<?> b) {
            if (a.size() != b.size()) return false;
            for (int i = 0; i < a.size(); i++) if (!same(a.get(i), b.get(i))) return false;
            return true;
        }
        if (expected instanceof Number a && actual instanceof Number b) {
            try { return new BigDecimal(a.toString()).compareTo(new BigDecimal(b.toString())) == 0; }
            catch (NumberFormatException ignored) { return false; }
        }
        return Objects.equals(expected, actual);
    }
}
