package ict.minesunshineone.tavern.worldgen;

import ict.minesunshineone.kaleidoscope.plugin.RetainingSectionParser;

import ict.minesunshineone.kaleidoscope.plugin.AddonPlugin;
import ict.minesunshineone.kaleidoscope.util.CapturedBlockWrite;
import ict.minesunshineone.tavern.block.behavior.WildGrapevineBehavior;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.TreeFeature;
import net.minecraft.world.level.levelgen.feature.treedecorators.TreeDecorator;
import net.momirealms.craftengine.bukkit.api.CraftEngineBlocks;
import net.momirealms.craftengine.bukkit.api.event.CraftEngineReloadEvent;
import net.momirealms.craftengine.bukkit.util.*;
import net.momirealms.craftengine.core.pack.Pack;
import net.momirealms.craftengine.core.plugin.CraftEngine;
import net.momirealms.craftengine.core.plugin.config.*;
import net.momirealms.craftengine.core.plugin.config.lifecycle.*;
import net.momirealms.craftengine.core.util.Key;
import org.bukkit.event.*;
import io.papermc.paper.event.server.ServerResourcesReloadedEvent;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.CancellationException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;

/** Uses the tree's own worldgen context and setter, including captured sapling/bonemeal trees. */
public final class WildVineWorldgen extends RetainingSectionParser implements Listener, AutoCloseable {
    private record Profile(VineDecoration decoration, Key head, Key body, List<Key> targets) { }
    private record Resolved(VineDecoration decoration, BlockState head, BlockState body) { }
    private record Snapshot(Map<Object, List<Resolved>> trees) { }
    private record Token(Snapshot snapshot, List<Resolved> decorators) { }
    private record Written(BlockPos pos, BlockState before, BlockState after, CapturedBlockWrite capture) { }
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
            // 26.3 stores configured tree records in FEATURE; CE 26.11 adapts via RegistryUtils.CONFIGURED_FEATURE.
            Object registry = RegistryUtils.lookupOrThrow(RegistryUtils.CONFIGURED_FEATURE);
            Map<Object, List<Resolved>> bindings = new IdentityHashMap<>();
            for (var entry : profiles.entrySet()) {
                Profile profile = entry.getValue();
                BlockState head = block(profile.head, true), body = block(profile.body, false);
                Set<Object> bound = Collections.newSetFromMap(new IdentityHashMap<>());
                for (Key target : profile.targets) {
                    Object feature = RegistryUtils.getRegistryValue(registry, KeyUtils.toIdentifier(target));
                    if (feature == null) continue;
                    if (!(feature instanceof TreeFeature) || !bound.add(feature)) continue;
                    bindings.computeIfAbsent(feature, unused -> new ArrayList<>()).add(new Resolved(profile.decoration, head, body));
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
    private BlockState block(Key id, boolean head) {
        var definition = CraftEngineBlocks.byId(id);
        var behavior = definition == null ? null : definition.defaultState().behavior().getFirst(WildGrapevineBehavior.class);
        if (behavior == null || behavior.head() != head) throw new IllegalArgumentException("Wrong wild grape block " + id);
        return (BlockState) definition.defaultState().customBlockState().minecraftState();
    }
    private boolean available() { return ready && !closed && plugin.isEnabled() && !CraftEngine.instance().isReloading(); }
    private Object handle(String action, Object[] args) {
        if (!available()) return null;
        try {
            if (action.equals("begin")) {
                Snapshot current = snapshot;
                List<Resolved> decorators = current.trees.get(args[0]);
                return decorators == null ? null : new Token(current, decorators);
            }
            if (action.equals("decorate")) {
                decorate((Token) args[0], (TreeDecorator.Context) args[1]);
            }
        } catch (RuntimeException error) {
            if (error instanceof CancellationException && error.getSuppressed().length == 0) return null;
            if (reported.compareAndSet(false, true)) plugin.getLogger().log(java.util.logging.Level.SEVERE, "Grape tree decoration failed; further copies suppressed until reload", error);
            ready = false;
        }
        return null;
    }
    private void decorate(Token token, TreeDecorator.Context context) {
        if (token.snapshot != snapshot) return;
        RandomSource random = context.random();
        WorldGenLevel level = (WorldGenLevel) context.level();
        Iterable<BlockPos> leaves = context.leaves();
        List<Written> written = new ArrayList<>();
        try {
            for (Resolved decoration : token.decorators) decoration.decoration.place(new VineDecoration.Space<BlockPos>() {
                @Override public Iterable<BlockPos> leaves() { return leaves; }
                @Override public BlockPos below(BlockPos pos, int count) { return pos.below(count); }
                @Override public boolean air(BlockPos pos) { return context.isAir(pos); }
                @Override public void set(BlockPos pos, boolean head) {
                    if (!available() || token.snapshot != snapshot) throw new CancellationException();
                    if (!level.ensureCanWrite(pos)) throw new CancellationException("Grape target is outside the writable generation area");
                    BlockState before = level.getBlockState(pos), after = head ? decoration.head : decoration.body;
                    if (!before.isAir()) throw new CancellationException("Grape target changed during generation");
                    var states = CapturedBlockWrite.activeStates(level);
                    var capture = states == null ? null : new CapturedBlockWrite(states, pos, after);
                    written.add(new Written(pos, before, after, capture));
                    try { context.setBlock(pos, after); } finally { if (capture != null) capture.capture(); }
                    if (!available() || token.snapshot != snapshot) throw new CancellationException();
                    if (level.getBlockState(pos) != after) throw new IllegalStateException("Native grape write rejected");
                }
                @Override public int nextInt(int bound) { return random.nextInt(bound); }
                @Override public float nextFloat() { return random.nextFloat(); }
            });
            if (!available() || token.snapshot != snapshot) throw new CancellationException();
        } catch (RuntimeException error) {
            for (int index = written.size() - 1; index >= 0; index--) {
                Written value = written.get(index);
                try {
                    if (value.capture != null) { value.capture.restore(); continue; }
                    if (level.getBlockState(value.pos) != value.after) continue;
                    context.setBlock(value.pos, value.before);
                    if (level.getBlockState(value.pos) != value.before) error.addSuppressed(new IllegalStateException("Native grape rollback rejected"));
                } catch (RuntimeException rollback) { error.addSuppressed(rollback); }
            }
            throw error;
        }
    }
    @Override public void close() { closed = true; ready = false; snapshot = new Snapshot(Map.of()); if (hook != null) hook.close(); }
}
