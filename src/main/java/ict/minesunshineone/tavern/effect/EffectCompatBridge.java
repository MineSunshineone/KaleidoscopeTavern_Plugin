package ict.minesunshineone.tavern.effect;

import ict.minesunshineone.tavern.compat.CompatLoader;
import java.util.Collection;
import java.util.List;
import java.util.function.BiFunction;
import java.util.function.Consumer;
import org.bukkit.Location;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ExperienceOrb;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/**
 * Isolated NMS/CraftBukkit/ByteBuddy operations for tavern status effects, implemented in src/compat/java.
 */
public interface EffectCompatBridge {
    EffectCompatBridge INSTANCE = CompatLoader.create(
            "ict.minesunshineone.tavern.effect.compat.TavernEffectCompat", EffectCompatBridge.class);

    Class<?> livingEntityClass();

    Class<?> mobEntityClass();

    Class<?> experienceOrbEntityClass();

    float maxHealth(LivingEntity entity);

    void heal(LivingEntity entity, float amount);

    int tickCount(Player player);

    void resetTakeXpDelay(Player player);

    void playerTouchOrb(ExperienceOrb orb, Player player);

    boolean isCropBlock(Object nmsBlock);

    void causeFoodExhaustion(Player player, float exhaustion);

    void clearMobTarget(Mob mob);

    double[] eyeAndLook(LivingEntity actor);

    float health(LivingEntity actor);

    float[] dimensions(LivingEntity entity);

    /** Bit 0: damage accepted; Bit 1: not cancelled (push still applies). */
    int sonicBoomHit(LivingEntity actor, LivingEntity target, float damage);

    float entityRandomFloat(LivingEntity entity);

    ItemStack damageToOneRemaining(ItemStack original);

    SoundCategory entitySoundSource(Entity entity);

    boolean zenithTeleport(LivingEntity actor, Location destination, Consumer<Entity> onDelivered);

    void validateMovement();

    boolean playerMoved(Player player);

    MovementRules.Motion knownMovement(Player player);

    float jumpPower(Player player);

    void sendEntityMotion(Player player, int entityId, MovementRules.Motion velocity);

    Object beginCaptureDrops(World world, List<Object> drops);

    void endCaptureDrops(World world, Object token);

    boolean destroyBlock(World world, Player player, int x, int y, int z, boolean dropItems);

    void handleBlockDropItemEvent(Block block, BlockState before, Player player, List<Object> drops);

    void wearRandomArmor(Player player, World world, Runnable onNoArmor);

    boolean isTeamPacket(Object packet);

    String teamPacketName(Object packet);

    int teamPacketMode(Object packet);

    Collection<String> teamPacketPlayers(Object packet);

    Object teamPacketParameters(Object packet);

    Object copyTeamPacket(String team, int mode, Object parameters, Collection<String> players);

    Object createYellowTeamParameters(String name);

    AutoCloseable installPlayerRespawn(ClassLoader pluginLoader, Consumer<Object> handler);

    WaterWalkingHandle installWaterWalking(ClassLoader pluginLoader, BiFunction<Object, Object, Object> handler);
}
