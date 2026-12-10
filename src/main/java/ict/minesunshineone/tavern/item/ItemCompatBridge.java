package ict.minesunshineone.tavern.item;

import ict.minesunshineone.tavern.compat.CompatLoader;
import io.netty.buffer.ByteBuf;
import java.util.function.BiConsumer;
import java.util.function.BiFunction;
import java.util.function.BiPredicate;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;
import net.momirealms.craftengine.core.entity.furniture.Furniture;
import net.momirealms.craftengine.core.entity.player.InteractionResult;
import net.momirealms.craftengine.core.world.BlockPos;
import net.momirealms.craftengine.core.world.context.InteractEntityContext;
import org.bukkit.Location;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.entity.Snowball;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;

/**
 * Isolated NMS/CraftBukkit/ByteBuddy operations for tavern items, implemented in src/compat/java.
 */
public interface ItemCompatBridge {
    ItemCompatBridge INSTANCE = CompatLoader.create(
            "ict.minesunshineone.tavern.item.compat.TavernItemCompat", ItemCompatBridge.class);

    record WearSnapshot(
            int fallFlyingTicks,
            int deathTime,
            int bedOrdinal,
            float standingEyeHeight,
            float scale,
            float swingProgress,
            boolean swingOffHand,
            boolean capeShown) { }

    interface LightMiningPacketHandle {
        boolean isRespawnOrConfiguration(Object packet);

        boolean isForgotten(Object packet);

        boolean isRemoved(Object packet);

        boolean isSpawn(Object packet);

        boolean isBlockUpdate(Object packet);

        boolean isSectionUpdate(Object packet);

        Object update(Object pos, Object state);

        Object lighting(Location point);

        Object position(Object packet);

        Object state(Object packet);

        int spawnId(Object packet);

        boolean removes(Object packet, int id);

        boolean sameChunk(Object packet, BlockPos point);

        void emit(Object packet, Consumer<Object> sink);

        LightMiningPackets.Raw raw(ByteBuf packet, BlockPos point, int expected, Furniture furniture);

        Object sectionState(Object packet, BlockPos point);
    }

    void releaseUsingItem(Player player);

    Object rootVehicle(Entity entity);

    boolean selectableEntity(Entity actor, Object playerVehicle);

    WearSnapshot inspectWearer(LivingEntity actor, boolean isPlayer, boolean sleeping, boolean fallFlying);

    boolean isRemoved(LivingEntity actor);

    void shootMolotov(Snowball projectile, LivingEntity shooter);

    Object molotovFacing(Snowball projectile);

    BlockData molotovFire(Location location, Object facing);

    AutoCloseable installMolotovHit(Consumer<Projectile> onHit);

    void setMolotovActive(boolean active);

    boolean permittedWater(Player player, Location location);

    InteractionResult interactWater(Player player, EquipmentSlot hand, Location anchor, BlockFace face, BooleanSupplier valid);

    InteractionResult interactBlock(InteractEntityContext context, Location anchor, BooleanSupplier valid);

    LightMiningPacketHandle createLightMiningPackets();

    AutoCloseable installNpcDrinks(
            BiFunction<LivingEntity, Object, Function<Throwable, ItemStack>> onFinish,
            BiPredicate<LivingEntity, Object> onPortion,
            Supplier<BiConsumer<Player, Object>> onShakerTick);

    void setShakerTickActive(boolean active);

    int activeHand(LivingEntity actor, Object nmsStack);

    Object handStack(LivingEntity actor, int hand);

    boolean isConsumeCallerPortion();

    net.kyori.adventure.text.Component noShadow(net.kyori.adventure.text.Component component);

    void spawnEffectParticle(org.bukkit.World world, Location location, int count,
                             double dx, double dy, double dz, double extra, org.bukkit.Color color, float power);
}
