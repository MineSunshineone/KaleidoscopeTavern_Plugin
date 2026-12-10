package ict.minesunshineone.tavern.block.entity;

import ict.minesunshineone.tavern.compat.ClientTickCompat;
import ict.minesunshineone.tavern.plugin.KaleidoscopeTavernPlugin;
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

/** Reuses rack display-tick sampling; only original vanilla particle providers are sent. */
public final class IncenseParticles implements Listener, AutoCloseable {
    private record Entry(Object owner, Particle particle, double offset, double range) { }

    private final KaleidoscopeTavernPlugin plugin;
    private final Map<UUID, ConcurrentMap<Long, ConcurrentMap<BlockPos, Entry>>> sources = new ConcurrentHashMap<>();
    private final AutoCloseable tickHandle;
    private volatile boolean closed;

    public IncenseParticles(KaleidoscopeTavernPlugin plugin) {
        this.plugin = plugin;
        this.tickHandle = ClientTickCompat.register(plugin, this::tickPlayer);
    }

    public boolean active() { return !this.closed && this.plugin.isEnabled(); }

    private static long chunk(int x, int z) { return (x & 0xffffffffL) | ((long) z << 32); }

    public void remove(UUID world, BlockPos pos, Object owner) { update(world, pos, owner, false, null, 0, 0); }

    public void update(UUID world, BlockPos pos, Object owner, boolean open, Particle particle, double offset, double range) {
        if (this.closed) return;
        boolean show = open && particle != null;
        this.sources.compute(world, (id, chunks) -> {
            if (chunks == null) { if (!show) return null; chunks = new ConcurrentHashMap<>(); }
            chunks.compute(chunk(pos.x() >> 4, pos.z() >> 4), (key, positions) -> {
                if (positions == null) { if (!show) return null; positions = new ConcurrentHashMap<>(); }
                positions.compute(pos, (spot, previous) -> show && !this.closed
                        ? new Entry(owner, particle, offset, range)
                        : previous != null && previous.owner == owner ? null : previous);
                return positions.isEmpty() ? null : positions;
            });
            return chunks.isEmpty() ? null : chunks;
        });
        if (this.closed) this.sources.clear();
    }

    private void tickPlayer(Player player) {
        if (!active() || this.sources.isEmpty() || !Bukkit.isOwnedByCurrentRegion(player)) return;
        var chunks = this.sources.get(player.getWorld().getUID());
        if (chunks == null) return;
        var point = player.getLocation();
        int x = point.getBlockX(), y = point.getBlockY(), z = point.getBlockZ();
        var random = ThreadLocalRandom.current();
        for (int cx = (x - 31) >> 4; cx <= (x + 31) >> 4; cx++) {
            for (int cz = (z - 31) >> 4; cz <= (z + 31) >> 4; cz++) {
                var positions = chunks.get(chunk(cx, cz));
                if (positions == null) continue;
                for (var value : positions.entrySet()) {
                    var pos = value.getKey();
                    var entry = value.getValue();
                    int sampled = DisplayTickSampling.sample(pos.x() - x, pos.y() - y, pos.z() - z, random);
                    for (int index = 0; index < sampled && !this.closed; index++) {
                        for (int particle = 0; particle < 5; particle++) {
                            player.spawnParticle(entry.particle,
                                    pos.x() + .5 + (random.nextDouble() - .5) * 32,
                                    pos.y() + .5 + entry.offset + random.nextDouble() * entry.range,
                                    pos.z() + .5 + (random.nextDouble() - .5) * 32,
                                    1, 0, 0, 0, 0);
                        }
                    }
                }
            }
        }
    }

    @Override
    public void close() {
        this.closed = true;
        this.sources.clear();
        try {
            this.tickHandle.close();
        } catch (Exception ignored) { }
        HandlerList.unregisterAll(this);
    }
}
