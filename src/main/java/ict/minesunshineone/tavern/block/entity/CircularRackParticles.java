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
import org.bukkit.event.Listener;

/** Rack owners publish occupancy only; each player samples lock-free Long2ObjectOpenHashMap snapshots (zero Long boxing). */
public final class CircularRackParticles implements Listener, AutoCloseable {
    private static final class WorldState {
        final Long2ObjectOpenHashMap<Map<BlockPos, Object>> mutable = new Long2ObjectOpenHashMap<>();
        volatile Long2ObjectOpenHashMap<BlockPos[]> snapshot = new Long2ObjectOpenHashMap<>(0);
    }

    private final KaleidoscopeTavernPlugin plugin;
    private final ConcurrentMap<UUID, WorldState> worlds = new ConcurrentHashMap<>();
    private final java.util.concurrent.atomic.AtomicInteger activeCount = new java.util.concurrent.atomic.AtomicInteger();
    private final AutoCloseable tickHandle;
    private volatile boolean closed;

    public CircularRackParticles(KaleidoscopeTavernPlugin plugin) {
        this.plugin = plugin;
        this.tickHandle = ClientTickCompat.register(plugin, () -> !this.closed && this.activeCount.get() > 0, this::tickPlayer);
    }

    private static long chunk(int x, int z) { return (x & 0xffffffffL) | ((long) z << 32); }

    public void update(UUID world, BlockPos pos, Object owner, boolean occupied) {
        if (this.closed) return;
        WorldState state = occupied
                ? this.worlds.computeIfAbsent(world, ignored -> new WorldState())
                : this.worlds.get(world);
        if (state == null) return;
        long key = chunk(pos.x() >> 4, pos.z() >> 4);
        int delta = 0;
        synchronized (state) {
            if (this.closed) return;
            Map<BlockPos, Object> positions = state.mutable.get(key);
            if (occupied) {
                if (positions == null) {
                    positions = new HashMap<>(2);
                    state.mutable.put(key, positions);
                }
                if (positions.put(pos, owner) == null) {
                    delta = 1;
                }
            } else if (positions != null) {
                if (positions.remove(pos, owner)) {
                    delta = -1;
                    if (positions.isEmpty()) {
                        state.mutable.remove(key);
                    }
                }
            }
            if (delta != 0) {
                Long2ObjectOpenHashMap<BlockPos[]> next = new Long2ObjectOpenHashMap<>(state.mutable.size());
                var iterator = state.mutable.long2ObjectEntrySet().fastIterator();
                while (iterator.hasNext()) {
                    var entry = iterator.next();
                    next.put(entry.getLongKey(), entry.getValue().keySet().toArray(BlockPos[]::new));
                }
                state.snapshot = next;
            }
        }
        if (delta != 0) {
            this.activeCount.addAndGet(delta);
        }
    }

    private void tickPlayer(Player player) {
        if (this.closed || this.activeCount.get() <= 0 || !this.plugin.isEnabled() || !Bukkit.isOwnedByCurrentRegion(player)) return;
        WorldState state = this.worlds.get(player.getWorld().getUID());
        if (state == null) return;
        Long2ObjectOpenHashMap<BlockPos[]> chunks = state.snapshot;
        if (chunks.isEmpty()) return;
        var point = player.getLocation();
        int x = point.getBlockX(), y = point.getBlockY(), z = point.getBlockZ();
        var random = ThreadLocalRandom.current();
        for (int cx = (x - 31) >> 4; cx <= (x + 31) >> 4; cx++) {
            for (int cz = (z - 31) >> 4; cz <= (z + 31) >> 4; cz++) {
                BlockPos[] positions = chunks.get(chunk(cx, cz));
                if (positions == null) continue;
                for (BlockPos pos : positions) {
                    int count = DisplayTickSampling.sample(pos.x() - x, pos.y() - y, pos.z() - z, .125, random);
                    for (int i = 0; i < count && !this.closed; i++) {
                        double px = pos.x() + (random.nextBoolean() ? .125 + random.nextDouble() * .25 : .875 - random.nextDouble() * .25);
                        double py = pos.y() + random.nextDouble();
                        double pz = pos.z() + (random.nextBoolean() ? .125 + random.nextDouble() * .25 : .875 - random.nextDouble() * .25);
                        player.spawnParticle(Particle.END_ROD, px, py, pz, 0, .01, .01, .01, 1);
                    }
                }
            }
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
    }
}
