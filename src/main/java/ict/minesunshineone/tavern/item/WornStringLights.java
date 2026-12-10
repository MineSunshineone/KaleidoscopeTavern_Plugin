package ict.minesunshineone.tavern.item;

import com.destroystokyo.paper.event.entity.EntityAddToWorldEvent;
import com.destroystokyo.paper.event.entity.EntityRemoveFromWorldEvent;
import ict.minesunshineone.tavern.plugin.KaleidoscopeTavernPlugin;
import ict.minesunshineone.tavern.recipe.StringLightRules;
import io.papermc.paper.event.player.PlayerTrackEntityEvent;
import io.papermc.paper.event.player.PlayerUntrackEntityEvent;
import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import net.kaleidoscope.lib.block.ItemDisplaySlots;
import net.kaleidoscope.lib.compat.EquipmentChangeCompat;
import net.kaleidoscope.lib.item.Items;
import net.momirealms.craftengine.bukkit.api.BukkitAdaptor;
import net.momirealms.craftengine.bukkit.util.ItemStackUtils;
import net.momirealms.craftengine.core.world.BlockPos;
import net.momirealms.craftengine.proxy.bukkit.craftbukkit.entity.CraftEntityProxy;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.GameMode;
import org.bukkit.World;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Pose;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.MainHand;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Only wearers tick. CE virtual displays reuse cached packets and never become server entities. */
public final class WornStringLights implements Listener, AutoCloseable {
    private final class Wear {
        final LivingEntity actor;
        final UUID id, world;
        final Object nativeActor;
        final Map<UUID, net.momirealms.craftengine.core.entity.player.Player> viewers = new ConcurrentHashMap<>();
        volatile ItemDisplaySlots slots;
        volatile ScheduledTask task;
        volatile net.momirealms.craftengine.core.item.Item item;
        BlockPos anchor;

        Wear(LivingEntity actor) {
            this.actor = actor;
            this.id = actor.getUniqueId();
            this.world = actor.getWorld().getUID();
            this.nativeActor = CraftEntityProxy.INSTANCE.getEntity(actor);
        }
    }

    private final KaleidoscopeTavernPlugin plugin;
    private final Map<UUID, Wear> wearing = new ConcurrentHashMap<>();
    private final AtomicBoolean reported = new AtomicBoolean();
    private volatile Listener equipmentListener;
    private volatile boolean closed;

    public WornStringLights(KaleidoscopeTavernPlugin plugin) {
        this.plugin = plugin;
    }

    private boolean active(Wear wear) {
        return !this.closed && this.plugin.isEnabled() && this.wearing.get(wear.id) == wear;
    }

    private static boolean humanoid(LivingEntity actor) {
        return actor instanceof Player || actor instanceof ArmorStand;
    }

    public void start() {
        Bukkit.getPluginManager().registerEvents(this, this.plugin);
        this.equipmentListener = EquipmentChangeCompat.register(this.plugin, EquipmentSlot.CHEST, this::watch);
        for (World world : Bukkit.getWorlds()) {
            for (Chunk chunk : world.getLoadedChunks()) {
                int x = chunk.getX(), z = chunk.getZ();
                Bukkit.getRegionScheduler().execute(this.plugin, world, x, z, () -> {
                    if (this.closed || !world.isChunkLoaded(x, z)) return;
                    for (Entity entity : world.getChunkAt(x, z).getEntities()) {
                        if (entity instanceof LivingEntity living && humanoid(living) && Bukkit.isOwnedByCurrentRegion(living)) {
                            var equipment = living.getEquipment();
                            var chest = equipment == null ? null : equipment.getChestplate();
                            if (chest != null && !chest.isEmpty()) watch(living);
                        }
                    }
                });
            }
        }
    }

    private void watch(LivingEntity actor) {
        if (this.closed || !this.plugin.isEnabled() || !humanoid(actor) || !Bukkit.isOwnedByCurrentRegion(actor) || !actor.isValid()) return;
        var equipment = actor.getEquipment();
        var stack = equipment == null ? null : equipment.getChestplate();
        Wear old = this.wearing.get(actor.getUniqueId());
        if (stack == null || stack.isEmpty() || !StringLightRules.light(Items.id(stack))) {
            if (old != null && old.actor == actor) retire(old);
            return;
        }
        if (old != null && old.actor == actor && old.world.equals(actor.getWorld().getUID())
                && old.nativeActor == CraftEntityProxy.INSTANCE.getEntity(actor)) {
            old.item = ItemStackUtils.wrap(stack).copy();
            if (old.viewers.isEmpty()) seed(old);
            if (!old.viewers.isEmpty()) ensureTick(old);
            return;
        }
        Wear wear = new Wear(actor);
        wear.item = ItemStackUtils.wrap(stack).copy();
        synchronized (this.wearing) {
            if (this.closed) return;
            old = this.wearing.put(wear.id, wear);
        }
        if (old != null) retire(old);
        seed(wear);
        if (!wear.viewers.isEmpty()) ensureTick(wear);
    }

    private void ensureTick(Wear wear) {
        if (!active(wear) || wear.task != null) return;
        wear.task = wear.actor.getScheduler().runAtFixedRate(this.plugin, task -> tick(wear), () -> retire(wear), 1, 1);
        if (wear.task == null) retire(wear);
        else if (!active(wear)) wear.task.cancel();
    }

    private void seed(Wear wear) {
        for (Player viewer : wear.actor.getTrackedBy()) {
            var user = BukkitAdaptor.adapt(viewer);
            if (user != null) wear.viewers.put(viewer.getUniqueId(), user);
        }
        if (wear.actor instanceof Player player) {
            var user = BukkitAdaptor.adapt(player);
            if (user != null) wear.viewers.put(player.getUniqueId(), user);
        }
    }

    private void tick(Wear wear) {
        if (!active(wear) || !wear.actor.isValid() || !wear.actor.getWorld().getUID().equals(wear.world)
                || CraftEntityProxy.INSTANCE.getEntity(wear.actor) != wear.nativeActor) {
            retire(wear);
            return;
        }
        if (wear.viewers.isEmpty()) {
            if (wear.slots != null) wear.slots.deactivate();
            wear.slots = null;
            wear.anchor = null;
            wear.task.cancel();
            wear.task = null;
            return;
        }
        try {
            var at = wear.actor.getLocation();
            BlockPos next = new BlockPos(at.getBlockX(), at.getBlockY(), at.getBlockZ());
            boolean created = false;
            if (wear.anchor == null || Math.abs(next.x() - wear.anchor.x()) > 8
                    || Math.abs(next.y() - wear.anchor.y()) > 8 || Math.abs(next.z() - wear.anchor.z()) > 8) {
                if (wear.slots != null) wear.slots.deactivate();
                wear.anchor = next;
                wear.slots = new ItemDisplaySlots(this.plugin, next, 1, 1, 4f);
                created = true;
                if (!active(wear)) {
                    wear.slots.deactivate();
                    return;
                }
            }
            Pose pose = wear.actor.getPose();
            boolean crouch = pose == Pose.SNEAKING;
            boolean swim = pose == Pose.SWIMMING;
            boolean sleeping = pose == Pose.SLEEPING;
            boolean fallFlying = pose == Pose.FALL_FLYING;
            ItemCompatBridge.WearSnapshot snapshot = ItemCompatBridge.INSTANCE.inspectWearer(
                    wear.actor, wear.actor instanceof Player, sleeping, fallFlying);
            float rootPitch = 0, extraYaw = 0;
            if (swim) rootPitch = (float) Math.toRadians(-90 - (wear.actor.isInWater() ? at.getPitch() : 0));
            if (fallFlying) {
                float ticks = snapshot.fallFlyingTicks();
                rootPitch = (float) Math.toRadians(-90 - at.getPitch()) * Math.min(1, ticks * ticks / 100f);
                var velocity = wear.actor.getVelocity();
                var look = at.getDirection();
                double a = velocity.getX() * velocity.getX() + velocity.getZ() * velocity.getZ();
                double b = look.getX() * look.getX() + look.getZ() * look.getZ();
                if (a > 0 && b > 0) {
                    extraYaw = (float) (Math.signum(velocity.getX() * look.getZ() - velocity.getZ() * look.getX())
                            * Math.acos(Math.clamp((velocity.getX() * look.getX() + velocity.getZ() * look.getZ()) / Math.sqrt(a * b), -1, 1)));
                }
            }
            int deathTicks = snapshot.deathTime();
            float roll = deathTicks <= 0 ? 0 : (float) Math.PI / 2 * Math.min(1, (float) Math.sqrt(Math.max(0, (deathTicks - 1) / 20f * 1.6f)));
            int bed = snapshot.bedOrdinal();
            float bodyX = crouch ? .5f : 0, bodyY = 0, bodyZ = 0, yaw = wear.actor.getBodyYaw();
            if (wear.actor instanceof Player player && snapshot.swingProgress() > 0) {
                bodyY = WornLightPose.attackBodyY(snapshot.swingProgress(), player.getMainHand() == MainHand.LEFT, snapshot.swingOffHand());
            }
            if (wear.actor instanceof ArmorStand stand) {
                var body = stand.getBodyPose();
                bodyX = (float) body.getX();
                bodyY = (float) body.getY();
                bodyZ = (float) body.getZ();
                yaw = at.getYaw();
            }
            boolean flipped = WornLightPose.upsideDownName(wear.actor.getName()) && (!(wear.actor instanceof Player) || snapshot.capeShown());
            float upside = flipped ? (float) wear.actor.getHeight() : 0;
            float size = snapshot.scale();
            if (!Float.isFinite(size) || size <= 0) throw new IllegalArgumentException("Invalid worn-light entity scale");
            var input = new WornLightPose.Input(yaw, size, bodyX, bodyY, bodyZ, crouch, rootPitch, extraYaw, roll, bed,
                    bed >= 0 ? snapshot.standingEyeHeight() : 0, swim, upside);
            var matrix = WornLightPose.matrix(input);
            if (!matrix.isFinite()) throw new IllegalArgumentException("Non-finite worn-light pose");
            var offset = matrix.getTranslation(new Vector3f())
                    .add((float) (at.getX() - wear.anchor.x() - .5), (float) (at.getY() - wear.anchor.y() - .5), (float) (at.getZ() - wear.anchor.z() - .5));
            var light = wear.actor.getEyeLocation().getBlock();
            boolean burning = wear.actor.getFireTicks() > 0 || wear.actor.isVisualFire();
            int brightness = (burning ? 15 : light.getLightFromBlocks()) << 4 | light.getLightFromSky() << 20;
            var appearance = new ItemDisplaySlots.Appearance(wear.item, matrix.getScale(new Vector3f()),
                    matrix.getUnnormalizedRotation(new Quaternionf()).normalize(), (byte) 5, brightness);
            boolean hidden = wear.actor instanceof Player player
                    && (player.getGameMode() == GameMode.SPECTATOR || this.plugin.effects() != null && this.plugin.effects().grassHidesModel(player));
            wear.slots.publish(hidden ? List.of() : List.of(new ItemDisplaySlots.Draw(appearance, offset)));
            if (created) {
                for (var user : wear.viewers.values()) {
                    if (wear.slots != null && active(wear)) wear.slots.showIfAbsent(user);
                }
            }
        } catch (RuntimeException | LinkageError error) {
            retire(wear);
            if (this.reported.compareAndSet(false, true)) {
                this.plugin.getLogger().log(java.util.logging.Level.WARNING, "Worn light rendering stopped; equipped item retained", error);
            }
        }
    }

    private void retire(Wear wear) {
        this.wearing.remove(wear.id, wear);
        if (wear.task != null) wear.task.cancel();
        if (wear.slots != null) wear.slots.deactivate();
        wear.viewers.clear();
    }

    @EventHandler public void added(EntityAddToWorldEvent event) {
        if (!(event.getEntity() instanceof Player || event.getEntity() instanceof ArmorStand)) return;
        LivingEntity actor = (LivingEntity) event.getEntity();
        var equipment = actor.getEquipment();
        var chest = equipment == null ? null : equipment.getChestplate();
        if (chest == null || chest.isEmpty()) return;
        actor.getScheduler().run(this.plugin, task -> watch(actor), null);
    }

    @EventHandler public void removed(EntityRemoveFromWorldEvent event) {
        Wear wear = this.wearing.get(event.getEntity().getUniqueId());
        if (wear == null || wear.actor != event.getEntity()) return;
        if (ItemCompatBridge.INSTANCE.isRemoved(wear.actor)) retire(wear);
    }

    @EventHandler public void changedWorld(PlayerChangedWorldEvent event) {
        Wear wear = this.wearing.get(event.getPlayer().getUniqueId());
        if (wear != null && wear.actor == event.getPlayer()) retire(wear);
        watch(event.getPlayer());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void tracked(PlayerTrackEntityEvent event) {
        Wear wear = this.wearing.get(event.getEntity().getUniqueId());
        if (wear == null || wear.actor != event.getEntity()) return;
        var viewer = event.getPlayer();
        wear.actor.getScheduler().run(this.plugin, task -> {
            if (!active(wear) || Bukkit.getPlayer(viewer.getUniqueId()) != viewer || !wear.actor.getTrackedBy().contains(viewer)) return;
            var user = BukkitAdaptor.adapt(viewer);
            if (user != null) {
                wear.viewers.put(viewer.getUniqueId(), user);
                ensureTick(wear);
                var slots = wear.slots;
                if (slots != null) slots.showIfAbsent(user);
            }
        }, null);
    }

    @EventHandler public void untracked(PlayerUntrackEntityEvent event) {
        Wear wear = this.wearing.get(event.getEntity().getUniqueId());
        if (wear == null || wear.actor != event.getEntity()) return;
        UUID id = event.getPlayer().getUniqueId();
        var user = wear.viewers.get(id);
        var slots = wear.slots;
        if (user != null && user.platformPlayer() == event.getPlayer() && wear.viewers.remove(id, user) && slots != null) slots.hide(user);
    }

    @EventHandler public void quit(PlayerQuitEvent event) {
        UUID id = event.getPlayer().getUniqueId();
        Wear own = this.wearing.get(id);
        if (own != null && own.actor == event.getPlayer()) retire(own);
        for (Wear wear : this.wearing.values()) {
            var user = wear.viewers.get(id);
            if (user != null && user.platformPlayer() == event.getPlayer() && wear.viewers.remove(id, user) && wear.slots != null) wear.slots.hide(user);
        }
    }

    @EventHandler public void reload(net.momirealms.craftengine.bukkit.api.event.CraftEngineReloadEvent event) {
        for (Wear wear : this.wearing.values()) wear.actor.getScheduler().run(this.plugin, task -> watch(wear.actor), null);
    }

    @Override public void close() {
        List<Wear> old;
        synchronized (this.wearing) {
            this.closed = true;
            old = List.copyOf(this.wearing.values());
            this.wearing.clear();
        }
        EquipmentChangeCompat.unregister(this.equipmentListener);
        HandlerList.unregisterAll(this);
        for (Wear wear : old) retire(wear);
    }
}
