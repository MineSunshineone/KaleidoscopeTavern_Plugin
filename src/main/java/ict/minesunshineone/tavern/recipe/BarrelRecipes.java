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
import java.util.function.Function;
import net.momirealms.craftengine.core.plugin.CraftEngine;
import org.bukkit.event.*;
import io.papermc.paper.event.server.ServerResourcesReloadedEvent;
import ict.minesunshineone.kaleidoscope.recipe.IngredientSelectors;

public final class BarrelRecipes extends RetainingSectionParser implements Listener {
    private final AddonPlugin plugin;
    private final LoadingStage stage = new LoadingStage("tavern barrel recipes");
    private final Map<String, BarrelRecipe> pending = new LinkedHashMap<>();
    private volatile Map<String, BarrelRecipe> recipes = Map.of();
    private volatile Map<String, BarrelRecipe> sources = Map.of();
    private boolean failed;
    public BarrelRecipes(AddonPlugin plugin) { this.plugin = plugin; plugin.getServer().getPluginManager().registerEvents(this,plugin); }
    @Override public Key type() { return Key.of("kaleidoscope_tavern:barrel_recipes"); }
    @Override public String[] sectionId() { return new String[]{type().asString()}; }
    @Override public LoadingStage loadingStage() { return stage; }
    @Override public List<LoadingStage> dependencies() { return List.of(LoadingStages.ITEM); }
    @Override public int count() { return pending.size(); }
    @Override public void preProcess() { pending.clear(); clearIdToPath(); failed = false; }
    @Override public void setErrorHandler(Consumer<ResourceException> handler) {
        super.setErrorHandler(error -> { failed = true; handler.accept(error); });
    }
    @Override protected void parseSection(Pack pack, Path path, Key id, ConfigSection section) {

        List<Set<String>> ingredients = section.getStringList("ingredients").stream().map(IngredientSelectors::parse).toList();
        Set<String> carriers = new HashSet<>();for(String value:section.getStringList("carriers"))carriers.addAll(IngredientSelectors.parse(value));
        if(carriers.isEmpty())throw new IllegalArgumentException("Barrel carrier selector is required: "+id);
        pending.put(id.asString(), new BarrelRecipe(id.asString(), section.getNonNullIdentifier("fluid").asString(), ingredients, carriers,
                section.getNonNullIdentifier("result").asString(), section.getInt("unit_time", 2400)));
    }
    @Override public void postProcess() {
        if (!failed) {
            var source=Collections.unmodifiableMap(new LinkedHashMap<>(pending));
            var resolved=resolve(source);
            sources=source; recipes=resolved;
        }
        else plugin.getLogger().warning("CE barrel recipe reload failed; retaining previous recipes.");
    }
    private Map<String,BarrelRecipe> resolve(Map<String,BarrelRecipe> source) {
        Map<String,BarrelRecipe> result=new LinkedHashMap<>();
        var selectors=IngredientSelectors.ce();
        source.forEach((id,recipe)->result.put(id,resolve(recipe,selectors)));
        return Collections.unmodifiableMap(result);
    }
    static BarrelRecipe resolve(BarrelRecipe source,Function<String,List<String>> tags) {
        return resolve(source,new IngredientSelectors(tags));
    }
    private static BarrelRecipe resolve(BarrelRecipe source,IngredientSelectors selectors) {
        return new BarrelRecipe(source.id(),source.fluid(),selectors.resolve(source.ingredients()),selectors.resolve(source.carriers()),source.result(),source.unitTime());
    }
    @EventHandler(priority=EventPriority.MONITOR)
    public void nativeReload(ServerResourcesReloadedEvent event) {
        if (CraftEngine.instance().isReloading()) return;
        try { recipes=resolve(sources); }
        catch (RuntimeException error) { plugin.getLogger().log(java.util.logging.Level.WARNING,"Barrel tags changed invalidly; retaining previous recipes",error); }
    }
    public BarrelRecipe match(String fluid, List<String> ingredients) { return recipes.values().stream().filter(recipe -> recipe.matches(fluid, ingredients)).findFirst().orElse(null); }
    public BarrelRecipe get(String id) { return recipes.get(id); }
    public Collection<BarrelRecipe> all() { return recipes.values(); }
}
