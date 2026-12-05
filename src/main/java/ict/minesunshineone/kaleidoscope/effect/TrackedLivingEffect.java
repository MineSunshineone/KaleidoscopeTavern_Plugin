package ict.minesunshineone.kaleidoscope.effect;

import io.papermc.paper.event.player.PlayerTrackEntityEvent;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.network.protocol.common.custom.DiscardedPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.momirealms.craftengine.bukkit.api.BukkitAdaptor;
import org.bukkit.Bukkit;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.plugin.java.JavaPlugin;

import java.nio.ByteBuffer;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Projects authoritative state only on transitions or when a client starts tracking an active entity. */
public final class TrackedLivingEffect implements Listener, AutoCloseable {
    private final Identifier channel;
    private final JavaPlugin plugin;
    private final Map<UUID, LivingEntity> carriers = new HashMap<>();
    private boolean closed;

    public TrackedLivingEffect(JavaPlugin plugin, String channel) {
        this.plugin = plugin;
        this.channel = Identifier.fromNamespaceAndPath("ict_kaleidoscope", channel);
    }

    public void start() { Bukkit.getPluginManager().registerEvents(this, plugin); }

    public synchronized void update(LivingEntity actor, boolean active) {
        if (closed || !Bukkit.isOwnedByCurrentRegion(actor)) return;
        if (active) {
            if (carriers.put(actor.getUniqueId(), actor) == actor) return;
        } else if (!carriers.remove(actor.getUniqueId(), actor)) return;
        if (BukkitAdaptor.adapt(actor).minecraftEntity() instanceof net.minecraft.world.entity.LivingEntity nms
                && nms.level() instanceof ServerLevel level) {
            var packet = state(actor, active);
            // The native tracking entry can be absent while a self connection is already active.
            if (nms instanceof ServerPlayer player && player.connection != null) player.connection.send(packet);
            level.getChunkSource().sendToTrackingPlayers(nms, packet);
        }
    }

    public synchronized void departed(LivingEntity actor) { carriers.remove(actor.getUniqueId(), actor); }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void tracking(PlayerTrackEntityEvent event) {
        if (!(event.getEntity() instanceof LivingEntity actor) || !isCarrier(actor)) return;
        // Paper's track event precedes the add-entity bundle; the client validates the native ID and UUID.
        var viewer = event.getPlayer();
        actor.getScheduler().run(plugin, task -> afterPairing(actor, viewer), null);
    }

    private synchronized boolean isCarrier(LivingEntity actor) {
        return !closed && carriers.get(actor.getUniqueId()) == actor;
    }

    private synchronized void afterPairing(LivingEntity actor, Player viewer) {
        if (isCarrier(actor) && actor.getTrackedBy().contains(viewer)) send(viewer, state(actor, true));
    }

    static byte[] encode(int entityId, UUID identity, boolean active) {
        return ByteBuffer.allocate(Integer.BYTES + 2 * Long.BYTES + 1).putInt(entityId).putLong(identity.getMostSignificantBits())
                .putLong(identity.getLeastSignificantBits()).put((byte) (active ? 1 : 0)).array();
    }

    private ClientboundCustomPayloadPacket state(LivingEntity actor, boolean active) {
        return payload(encode(actor.getEntityId(), actor.getUniqueId(), active));
    }

    private ClientboundCustomPayloadPacket payload(byte[] data) {
        return new ClientboundCustomPayloadPacket(new DiscardedPayload(channel, data));
    }

    private static void send(Player viewer, ClientboundCustomPayloadPacket packet) {
        if (BukkitAdaptor.adapt(viewer).minecraftEntity() instanceof ServerPlayer player && player.connection != null)
            player.connection.send(packet);
    }

    @Override public synchronized void close() {
        closed = true;
        HandlerList.unregisterAll(this);
        if (!carriers.isEmpty()) {
            var reset = payload(new byte[0]);
            for (Player viewer : Bukkit.getOnlinePlayers()) send(viewer, reset);
        }
        carriers.clear();
    }
}
