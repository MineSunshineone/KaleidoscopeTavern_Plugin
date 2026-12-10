package ict.minesunshineone.tavern.block.entity;

import ict.minesunshineone.tavern.compat.ClientTickCompat;
import ict.minesunshineone.tavern.plugin.KaleidoscopeTavernPlugin;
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

/** Rack owners publish occupancy only; each player samples nearby snapshots on their own region. */
public final class CircularRackParticles implements Listener, AutoCloseable {
    private final KaleidoscopeTavernPlugin plugin;
    private final ConcurrentMap<UUID, ConcurrentMap<Long, ConcurrentMap<BlockPos, Object>>> active = new ConcurrentHashMap<>();
    private final AutoCloseable tickHandle;
    private volatile boolean closed;

    public CircularRackParticles(KaleidoscopeTavernPlugin plugin) {
        this.plugin = plugin;
        this.tickHandle = ClientTickCompat.register(plugin, this::tickPlayer);
    }

    private static long chunk(int x, int z) { return (x & 0xffffffffL) | ((long) z << 32); }

    public void update(UUID world, BlockPos pos, Object owner, boolean occupied) {
        if (this.closed) return;
        this.active.compute(world, (id, chunks) -> {
            if (chunks == null) { if (!occupied) return null; chunks = new ConcurrentHashMap<>(); }
            chunks.compute(chunk(pos.x() >> 4, pos.z() >> 4), (key, positions) -> {
                if (positions == null) { if (!occupied) return null; positions = new ConcurrentHashMap<>(); }
                if (occupied && !this.closed) positions.put(pos, owner);
                else positions.remove(pos, owner);
                return positions.isEmpty() ? null : positions;
            });
            return chunks.isEmpty() ? null : chunks;
        });
        if (this.closed) this.active.clear();
    }

    private void tickPlayer(Player player) {
        if (this.closed || !this.plugin.isEnabled() || !Bukkit.isOwnedByCurrentRegion(player) || this.active.isEmpty()) return;
        var chunks = this.active.get(player.getWorld().getUID());
        if (chunks == null) return;
        var point = player.getLocation();
        int x = point.getBlockX(), y = point.getBlockY(), z = point.getBlockZ();
        var random = ThreadLocalRandom.current();
        for (int cx = (x - 31) >> 4; cx <= (x + 31) >> 4; cx++) {
            for (int cz = (z - 31) >> 4; cz <= (z + 31) >> 4; cz++) {
                var positions = chunks.get(chunk(cx, cz));
                if (positions == null) continue;
                for (var pos : positions.keySet()) {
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
        this.active.clear();
        try {
            this.tickHandle.close();
        } catch (Exception ignored) { }
    }
}
