package ict.minesunshineone.tavern.item;

import ict.minesunshineone.tavern.plugin.KaleidoscopeTavernPlugin;
import net.momirealms.craftengine.bukkit.plugin.BukkitCraftEngine;
import net.momirealms.craftengine.libraries.antigrieflib.Flag;
import org.bukkit.*;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Snowball;
import org.bukkit.event.block.BlockIgniteEvent;
import java.util.*;
import java.util.concurrent.ThreadLocalRandom;

/** Sample each column once, then resolve and change blocks only on their owning region. */
final class MolotovFire {
    private record Candidate(Location location, BlockData previous, Object facing) { }
    private final KaleidoscopeTavernPlugin plugin;
    private volatile boolean closed;
    MolotovFire(KaleidoscopeTavernPlugin plugin) { this.plugin = plugin; }
    void close() { closed = true; }
    void ignite(Snowball projectile, UUID player, Object facing, Location impact) {
        int centerX = impact.getBlockX(), centerY = impact.getBlockY(), centerZ = impact.getBlockZ();
        World world = impact.getWorld();
        for (var column : MolotovRules.columns(() -> ThreadLocalRandom.current().nextFloat())) {
            int x = centerX + column.x(), z = centerZ + column.z();
            dispatch(new Location(world, x, centerY, z), () -> {
                for (int dy = -1; dy <= 1; dy++) {
                    Location location = new Location(world, x, centerY + dy, z);
                    if (NativeMolotov.fire(location, facing) == null) continue;
                    var candidate = new Candidate(location, location.getBlock().getBlockData(), facing);
                    var actor = player == null ? null : Bukkit.getPlayer(player);
                    if (actor == null) apply(projectile, candidate);
                    else if (Bukkit.isOwnedByCurrentRegion(actor)) {
                        if (BukkitCraftEngine.instance().antiGriefProvider().test(actor, Flag.PLACE, location)) apply(projectile, candidate);
                    }
                    else {
                        // A retired callback only queues a global callback; it never edits a world or changes chunk tickets.
                        Runnable offline = () -> {
                            if (!closed && plugin.isEnabled()) Bukkit.getGlobalRegionScheduler().run(plugin, ignored -> dispatch(location, () -> apply(projectile, candidate)));
                        };
                        var permission = actor.getScheduler().run(plugin, task -> {
                            if (!closed && BukkitCraftEngine.instance().antiGriefProvider().test(actor, Flag.PLACE, location)) dispatch(location, () -> apply(projectile, candidate));
                        }, offline);
                        if (permission == null) offline.run();
                    }
                    break;
                }
            });
        }
        world.playSound(impact, "minecraft:item.firecharge.use", SoundCategory.BLOCKS, 2, 1);
        world.playSound(impact, "minecraft:block.glass.break", SoundCategory.BLOCKS, 2, 1);
        world.spawnParticle(Particle.FLAME, impact.clone().add(0, .5, 0), 30, 3, 1, 3, .1);
        world.spawnParticle(Particle.SMOKE, impact.clone().add(0, .5, 0), 20, 3, 1, 3, .1);
    }
    private void dispatch(Location location, Runnable action) {
        if (closed || !plugin.isEnabled() || !location.getWorld().isChunkLoaded(location.getBlockX() >> 4, location.getBlockZ() >> 4)) return;
        Runnable checked = () -> { if (!closed && plugin.isEnabled() && location.getWorld().isChunkLoaded(location.getBlockX() >> 4, location.getBlockZ() >> 4)) action.run(); };
        if (Bukkit.isOwnedByCurrentRegion(location)) checked.run();
        else Bukkit.getRegionScheduler().execute(plugin, location, checked);
    }
    private void apply(Snowball source, Candidate candidate) {
        if (closed || !plugin.isEnabled()) return;
        var block = candidate.location.getBlock();
        if (!block.getBlockData().equals(candidate.previous)) return;
        BlockData fire = NativeMolotov.fire(candidate.location, candidate.facing);
        if (fire == null) return;
        var event = new BlockIgniteEvent(block, BlockIgniteEvent.IgniteCause.FIREBALL, source);
        if (!event.callEvent() || closed || !plugin.isEnabled() || !block.getBlockData().equals(candidate.previous)) return;
        // Event listeners may change supporting blocks without changing the target cell.
        fire = NativeMolotov.fire(candidate.location, candidate.facing);
        if (fire != null) block.setBlockData(fire, true);
    }
}
