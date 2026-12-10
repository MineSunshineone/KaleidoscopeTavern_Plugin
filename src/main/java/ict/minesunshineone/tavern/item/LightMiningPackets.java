package ict.minesunshineone.tavern.item;

import io.netty.buffer.ByteBuf;
import java.util.function.Consumer;
import net.momirealms.craftengine.core.entity.furniture.Furniture;
import net.momirealms.craftengine.core.world.BlockPos;
import org.bukkit.Location;

/** Native packets and unframed buffer views; no world/entity state is read on a channel thread. */
public final class LightMiningPackets {
    public enum Raw { PASS, REPLACE, APPEND, RESTORE, LEAVE, REMOVED, HIDE }

    private final ItemCompatBridge.LightMiningPacketHandle handle;

    LightMiningPackets() {
        this.handle = ItemCompatBridge.INSTANCE.createLightMiningPackets();
    }

    boolean isRespawnOrConfiguration(Object packet) { return this.handle.isRespawnOrConfiguration(packet); }

    boolean isForgotten(Object packet) { return this.handle.isForgotten(packet); }

    boolean isRemoved(Object packet) { return this.handle.isRemoved(packet); }

    boolean isSpawn(Object packet) { return this.handle.isSpawn(packet); }

    boolean isBlockUpdate(Object packet) { return this.handle.isBlockUpdate(packet); }

    boolean isSectionUpdate(Object packet) { return this.handle.isSectionUpdate(packet); }

    Object update(Object pos, Object state) { return this.handle.update(pos, state); }

    Object lighting(Location point) { return this.handle.lighting(point); }

    Object position(Object packet) { return this.handle.position(packet); }

    Object state(Object packet) { return this.handle.state(packet); }

    int spawnId(Object packet) { return this.handle.spawnId(packet); }

    boolean removes(Object packet, int id) { return this.handle.removes(packet, id); }

    boolean sameChunk(Object packet, BlockPos point) { return this.handle.sameChunk(packet, point); }

    void emit(Object packet, Consumer<Object> sink) { this.handle.emit(packet, sink); }

    Raw raw(ByteBuf packet, BlockPos point, int expected, Furniture furniture) { return this.handle.raw(packet, point, expected, furniture); }

    Object sectionState(Object packet, BlockPos point) { return this.handle.sectionState(packet, point); }
}
