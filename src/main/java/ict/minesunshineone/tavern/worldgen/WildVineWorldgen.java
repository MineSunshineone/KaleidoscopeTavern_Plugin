package ict.minesunshineone.tavern.worldgen;

import ict.minesunshineone.tavern.block.behavior.WildGrapevineBehavior;
import io.papermc.paper.event.server.ServerResourcesReloadedEvent;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CancellationException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import net.kaleidoscope.lib.plugin.AddonPlugin;
import net.kaleidoscope.lib.plugin.RetainingSectionParser;
import net.momirealms.craftengine.bukkit.api.CraftEngineBlocks;
import net.momirealms.craftengine.bukkit.api.event.CraftEngineReloadEvent;
import net.momirealms.craftengine.bukkit.util.KeyUtils;
import net.momirealms.craftengine.bukkit.util.RegistryUtils;
import net.momirealms.craftengine.core.pack.Pack;
import net.momirealms.craftengine.core.plugin.CraftEngine;
import net.momirealms.craftengine.core.plugin.config.ConfigSection;
import net.momirealms.craftengine.core.plugin.config.ResourceException;
import net.momirealms.craftengine.core.plugin.config.lifecycle.LoadingStage;
import net.momirealms.craftengine.core.plugin.config.lifecycle.LoadingStages;
import net.momirealms.craftengine.core.util.Key;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;

/** Uses the tree's own worldgen context and setter, including captured sapling/bonemeal trees. */
public final class WildVineWorldgen extends RetainingSectionParser implements Listener, AutoCloseable {
    private record Profile(VineDecoration decoration, Key head, Key body, List<Key> targets) { }
    private record Snapshot(Map<Object, List<ResolvedVine>> trees) { }
    private record Token(Snapshot snapshot, List<ResolvedVine> decorators) { }

    private final AddonPlugin plugin;
    private final LoadingStage stage = new LoadingStage("tavern grape tree decorators");
    private final Map<Key, Profile> pending = new LinkedHashMap<>();
    private volatile Map<Key, Profile> profiles = Map.of();
    private volatile Snapshot snapshot = new Snapshot(Map.of());
    private volatile boolean ready, closed;
    private boolean failed;
    private NativeTreeGeneration hook;
    private final AtomicBoolean reported = new AtomicBoolean();

    public WildVineWorldgen(AddonPlugin plugin) { this.plugin = plugin; }

    public void install() { hook = new NativeTreeGeneration(getClass().getClassLoader(), this::handle); }

    public int profileCount() { return profiles.size(); }

    public int boundTreeCount() { return snapshot.trees.size(); }

    public boolean generationReady() { return available(); }

    @Override public Key type() { return Key.of("kaleidoscope_tavern:grape_worldgen"); }

    @Override public String[] sectionId() { return new String[]{type().asString()}; }

    @Override public LoadingStage loadingStage() { return stage; }

    @Override public List<LoadingStage> dependencies() { return List.of(LoadingStages.BLOCK); }

    @Override public int count() { return pending.size(); }

    @Override public void preProcess() { ready = false; pending.clear(); clearIdToPath(); failed = false; }

    @Override public void setErrorHandler(Consumer<ResourceException> handler) { super.setErrorHandler(error -> { failed = true; handler.accept(error); }); }

    @Override protected void parseSection(Pack pack, Path path, Key id, ConfigSection data) {
        pending.put(id, new Profile(new VineDecoration(data.getFloat("probability", .002f), data.getInt("max_vine_count", 3), data.getInt("vine_chain_length", 3)),
                data.getNonNullIdentifier("head"), data.getNonNullIdentifier("body"),
                data.getValue("targets") == null ? List.of(id) : data.getNonEmptyList("targets", value -> value.getAsIdentifier())));
    }

    @Override public void postProcess() {
        if (!failed) profiles = Collections.unmodifiableMap(new LinkedHashMap<>(pending));
        else plugin.getLogger().warning("Grape worldgen configuration failed; retaining previous source profiles.");
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void rebind(CraftEngineReloadEvent event) { bind(); }

    @EventHandler(priority = EventPriority.MONITOR)
    public void rebindResources(ServerResourcesReloadedEvent event) { if (!CraftEngine.instance().isReloading()) bind(); }

    private void bind() {
        if (closed || !plugin.isEnabled()) return;
        try {
            Object registry = RegistryUtils.lookupOrThrow(RegistryUtils.CONFIGURED_FEATURE);
            Map<Object, List<ResolvedVine>> bindings = new IdentityHashMap<>();
            for (var entry : profiles.entrySet()) {
                Profile profile = entry.getValue();
                Object head = block(profile.head, true), body = block(profile.body, false);
                Set<Object> bound = Collections.newSetFromMap(new IdentityHashMap<>());
                for (Key target : profile.targets) {
                    Object feature = RegistryUtils.getRegistryValue(registry, KeyUtils.toIdentifier(target));
                    Object key = WorldgenCompatBridge.INSTANCE.resolveTreeBindingKey(feature);
                    if (key == null || !bound.add(key)) continue;
                    bindings.computeIfAbsent(key, unused -> new ArrayList<>())
                            .add(new ResolvedVine(profile.decoration, head, body));
                }
                if (bound.isEmpty()) plugin.getLogger().warning("No native tree matches grape worldgen profile " + entry.getKey());
            }
            bindings.replaceAll((config, decorators) -> List.copyOf(decorators));
            snapshot = new Snapshot(Collections.unmodifiableMap(bindings)); reported.set(false); ready = true;
        } catch (RuntimeException error) {
            ready = false;
            plugin.getLogger().log(java.util.logging.Level.SEVERE, "Cannot resolve grape tree decoration bindings; generation paused", error);
        }
    }

    private Object block(Key id, boolean head) {
        var definition = CraftEngineBlocks.byId(id);
        var behavior = definition == null ? null : definition.defaultState().behavior().getFirst(WildGrapevineBehavior.class);
        if (behavior == null || behavior.head() != head) throw new IllegalArgumentException("Wrong wild grape block " + id);
        return definition.defaultState().customBlockState().minecraftState();
    }

    private boolean available() { return ready && !closed && plugin.isEnabled() && !CraftEngine.instance().isReloading(); }

    private Object handle(String action, Object[] args) {
        if (!available()) return null;
        try {
            if (action.equals("begin")) {
                Snapshot current = snapshot;
                Object key = WorldgenCompatBridge.INSTANCE.resolveTreeRuntimeKey(args[0]);
                List<ResolvedVine> decorators = key == null ? null : current.trees.get(key);
                return decorators == null ? null : new Token(current, decorators);
            }
            if (action.equals("decorate")) {
                Token token = (Token) args[0];
                if (token.snapshot != snapshot) return null;
                WorldgenCompatBridge.INSTANCE.decorateTree(args[1], token.decorators, () -> available() && token.snapshot == snapshot);
            }
        } catch (RuntimeException error) {
            if (error instanceof CancellationException && error.getSuppressed().length == 0) return null;
            if (reported.compareAndSet(false, true)) plugin.getLogger().log(java.util.logging.Level.SEVERE, "Grape tree decoration failed; further copies suppressed until reload", error);
            ready = false;
        }
        return null;
    }

    @Override public void close() { closed = true; ready = false; snapshot = new Snapshot(Map.of()); if (hook != null) hook.close(); }
}
