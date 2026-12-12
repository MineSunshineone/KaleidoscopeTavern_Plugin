package ict.minesunshineone.tavern.block.entity;

import ict.minesunshineone.tavern.compat.ClientTickCompat;
import ict.minesunshineone.tavern.plugin.KaleidoscopeTavernPlugin;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.ThreadLocalRandom;
import net.kaleidoscope.lib.block.DisplayTickSampling;
import net.momirealms.craftengine.core.world.BlockPos;
import org.bukkit.Bukkit;
import org.bukkit.Particle;
import org.bukkit.entity.Player;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;

/** Reuses rack display-tick sampling with lock-free Long2ObjectOpenHashMap snapshots (zero Long boxing). */
public final class IncenseParticles implements Listener, AutoCloseable {
    private record Entry(BlockPos pos, Object owner, Particle particle, Object data, double offset, double range) { }

    private static final class WorldState {
        final Long2ObjectOpenHashMap<Map<BlockPos, Entry>> mutable = new Long2ObjectOpenHashMap<>();
        volatile Long2ObjectOpenHashMap<Entry[]> snapshot = new Long2ObjectOpenHashMap<>(0);
    }

    private final KaleidoscopeTavernPlugin plugin;
    private final ConcurrentMap<UUID, WorldState> worlds = new ConcurrentHashMap<>();
    private final java.util.concurrent.atomic.AtomicInteger activeCount = new java.util.concurrent.atomic.AtomicInteger();
    private final AutoCloseable tickHandle;
    private volatile boolean closed;

    public IncenseParticles(KaleidoscopeTavernPlugin plugin) {
        this.plugin = plugin;
        this.tickHandle = ClientTickCompat.register(plugin, () -> !this.closed && this.activeCount.get() > 0, this::tickPlayer);
    }

    public boolean active() { return !this.closed && this.plugin.isEnabled(); }

    private static long chunk(int x, int z) { return (x & 0xffffffffL) | ((long) z << 32); }

    public void remove(UUID world, BlockPos pos, Object owner) { update(world, pos, owner, false, null, null, 0, 0); }

    public void update(UUID world, BlockPos pos, Object owner, boolean open, Particle particle, Object data, double offset, double range) {
        if (this.closed) return;
        boolean show = open;
        WorldState state = show
                ? this.worlds.computeIfAbsent(world, ignored -> new WorldState())
                : this.worlds.get(world);
        if (state == null) return;
        long key = chunk(pos.x() >> 4, pos.z() >> 4);
        int delta = 0;
        boolean changed = false;
        synchronized (state) {
            if (this.closed) return;
            Map<BlockPos, Entry> positions = state.mutable.get(key);
            if (show) {
                if (positions == null) {
                    positions = new HashMap<>(2);
                    state.mutable.put(key, positions);
                }
                if (positions.put(pos, new Entry(pos, owner, particle, data, offset, range)) == null) {
                    delta = 1;
                }
                changed = true;
            } else if (positions != null) {
                Entry previous = positions.get(pos);
                if (previous != null && previous.owner == owner) {
                    positions.remove(pos);
                    delta = -1;
                    changed = true;
                    if (positions.isEmpty()) {
                        state.mutable.remove(key);
                    }
                }
            }
            if (changed) {
                Long2ObjectOpenHashMap<Entry[]> next = new Long2ObjectOpenHashMap<>(state.mutable.size());
                var iterator = state.mutable.long2ObjectEntrySet().fastIterator();
                while (iterator.hasNext()) {
                    var entry = iterator.next();
                    next.put(entry.getLongKey(), entry.getValue().values().toArray(Entry[]::new));
                }
                state.snapshot = next;
            }
        }
        if (delta != 0) {
            this.activeCount.addAndGet(delta);
        }
    }

    private void tickPlayer(Player player) {
        if (!active() || this.activeCount.get() <= 0 || !Bukkit.isOwnedByCurrentRegion(player)) return;
        WorldState state = this.worlds.get(player.getWorld().getUID());
        if (state == null) return;
        Long2ObjectOpenHashMap<Entry[]> chunks = state.snapshot;
        if (chunks.isEmpty()) return;
        var point = player.getLocation();
        int x = point.getBlockX(), y = point.getBlockY(), z = point.getBlockZ();
        var random = ThreadLocalRandom.current();
        for (int cx = (x - 31) >> 4; cx <= (x + 31) >> 4; cx++) {
            for (int cz = (z - 31) >> 4; cz <= (z + 31) >> 4; cz++) {
                Entry[] entries = chunks.get(chunk(cx, cz));
                if (entries == null) continue;
                for (Entry entry : entries) {
                    BlockPos pos = entry.pos;
                    int dx = pos.x() - x, dy = pos.y() - y, dz = pos.z() - z;
                    if (dx * dx + dy * dy + dz * dz <= 24 * 24 && random.nextInt(3) == 0) {
                        double bx = pos.x() + 0.5 + (random.nextDouble() - 0.5) * 0.24;
                        double by = pos.y() + 0.45 + random.nextDouble() * 0.15;
                        double bz = pos.z() + 0.5 + (random.nextDouble() - 0.5) * 0.24;
                        player.spawnParticle(Particle.SMOKE, bx, by, bz, 0, 0, 0.03, 0, 1.0);
                        if (entry.particle != null) {
                            spawn(player, entry.particle, entry.data,
                                    pos.x() + 0.5 + (random.nextDouble() - 0.5) * 1.2,
                                    pos.y() + 0.55 + random.nextDouble() * 0.8,
                                    pos.z() + 0.5 + (random.nextDouble() - 0.5) * 1.2);
                        }
                    }
                    if (entry.particle == null) {
                        continue;
                    }
                    int sampled = DisplayTickSampling.sample(dx, dy, dz, random);
                    for (int index = 0; index < sampled && !this.closed; index++) {
                        for (int particle = 0; particle < 5; particle++) {
                            spawn(player, entry.particle, entry.data,
                                    pos.x() + .5 + (random.nextDouble() - .5) * 32,
                                    pos.y() + .5 + entry.offset + random.nextDouble() * entry.range,
                                    pos.z() + .5 + (random.nextDouble() - .5) * 32);
                        }
                    }
                }
            }
        }
    }

    private static void spawn(Player player, Particle particle, Object data, double x, double y, double z) {
        if (data != null) {
            player.spawnParticle(particle, x, y, z, 1, 0, 0, 0, 0, data);
        } else {
            player.spawnParticle(particle, x, y, z, 1, 0, 0, 0, 0);
        }
    }

    @Override
    public void close() {
        this.closed = true;
        this.activeCount.set(0);
        this.worlds.clear();
        try {
            this.tickHandle.close();
        } catch (Exception ignored) { }
        HandlerList.unregisterAll(this);
    }
}
