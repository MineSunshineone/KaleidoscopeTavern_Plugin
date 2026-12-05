package ict.minesunshineone.tavern.recipe;

import ict.minesunshineone.kaleidoscope.plugin.RetainingSectionParser;

import ict.minesunshineone.kaleidoscope.plugin.AddonPlugin;
import net.momirealms.craftengine.core.pack.Pack;
import net.momirealms.craftengine.core.plugin.config.*;
import net.momirealms.craftengine.core.plugin.config.lifecycle.*;
import net.momirealms.craftengine.core.util.Key;
import java.nio.file.Path;
import java.util.*;
import java.util.function.Consumer;

/** Source type drives its stateful rule; bottle output and particle choice remain CE content data. */
public final class TapSources extends RetainingSectionParser {
    public record Source(TapRules.Kind kind, String block, String item, boolean lavaDrip) { }
    private final AddonPlugin plugin;
    private final LoadingStage stage = new LoadingStage("tavern tap sources");
    private final Map<String, Source> pending = new LinkedHashMap<>();
    private volatile Map<String, Source> sources = Map.of();
    private boolean failed;
    public TapSources(AddonPlugin plugin) { this.plugin = plugin; }
    @Override public Key type() { return Key.of("kaleidoscope_tavern:tap_sources"); }
    @Override public String[] sectionId() { return new String[]{type().asString()}; }
    @Override public LoadingStage loadingStage() { return stage; }
    @Override public List<LoadingStage> dependencies() { return List.of(LoadingStages.ITEM); }
    @Override public int count() { return pending.size(); }
    @Override public void preProcess() { pending.clear(); clearIdToPath(); failed = false; }
    @Override public void setErrorHandler(Consumer<ResourceException> handler) { super.setErrorHandler(error -> { failed = true; handler.accept(error); }); }
    @Override protected void parseSection(Pack pack, Path path, Key id, ConfigSection data) {

        pending.put(id.asString(), new Source(TapRules.Kind.valueOf(data.getString("kind", "").toUpperCase(Locale.ROOT)),
                data.getNonNullIdentifier("bottle_block").asString(), data.getNonNullIdentifier("bottle_item").asString(), data.getBoolean("lava_drip", false)));
    }
    @Override public void postProcess() {
        if (!failed) sources = Map.copyOf(pending);
        else plugin.getLogger().warning("CE tap source reload failed; retaining previous sources.");
    }
    public Source get(String block, boolean waterlogged) {
        Source source = sources.get(block);
        return source != null ? source : waterlogged ? sources.get("kaleidoscope_tavern:waterlogged") : null;
    }
}
