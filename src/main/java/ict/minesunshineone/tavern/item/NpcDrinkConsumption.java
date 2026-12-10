package ict.minesunshineone.tavern.item;

import ict.minesunshineone.tavern.plugin.KaleidoscopeTavernPlugin;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.BiConsumer;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.logging.Level;
import net.kaleidoscope.lib.compat.ItemCompat;
import net.kaleidoscope.lib.consumption.ConsumptionService;
import net.kaleidoscope.lib.item.Items;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;

/** Source IHasContainer keeps NPC drinks; retain the existing native effects and shared finish bridge. */
public final class NpcDrinkConsumption implements AutoCloseable {
    private static final class Use {
        final LivingEntity actor;
        final Object stack;
        final int hand;
        final Location origin;
        final boolean nested;
        final AutoCloseable guard;
        boolean preserved, ended;
        ItemStack container;

        Use(LivingEntity actor, Object stack, int hand, boolean nested, AutoCloseable guard) {
            this.actor = actor;
            this.stack = stack;
            this.hand = hand;
            this.nested = nested;
            this.guard = guard;
            this.origin = actor.getLocation().clone();
        }
    }

    private final KaleidoscopeTavernPlugin plugin;
    private final long activation;
    private final Supplier<BiConsumer<Player, Object>> shakerTickSupplier;
    private final ThreadLocal<Deque<Use>> uses = new ThreadLocal<>();
    private AutoCloseable handle;
    private volatile boolean closed;

    public NpcDrinkConsumption(KaleidoscopeTavernPlugin plugin) {
        this(plugin, () -> null);
    }

    public NpcDrinkConsumption(KaleidoscopeTavernPlugin plugin, Supplier<BiConsumer<Player, Object>> shakerTickSupplier) {
        this.plugin = plugin;
        this.activation = plugin.activation();
        this.shakerTickSupplier = shakerTickSupplier;
    }

    public void install() {
        if (this.handle != null) {
            throw new IllegalStateException("NPC drink bridge already installed");
        }
        this.handle = ItemCompatBridge.INSTANCE.installNpcDrinks(this::begin, this::preserve, this.shakerTickSupplier);
    }

    private Function<Throwable, ItemStack> begin(LivingEntity actor, Object nativeStack) {
        if (actor == null || nativeStack == null || this.closed || !this.plugin.isEnabled()
                || this.plugin.activation() != this.activation || actor instanceof Player
                || !Bukkit.isOwnedByCurrentRegion(actor)) {
            return null;
        }
        ItemStack item = ItemCompat.asCraftMirror(nativeStack);
        if (item == null || item.isEmpty()) {
            return null;
        }
        String id = Items.id(item);
        if (!TavernDataComponents.isDrinkConsumable(item)
                || (!id.startsWith(this.plugin.namespace() + ":") && !DrinkData.isDrink(id))) {
            return null;
        }
        int hand = ItemCompatBridge.INSTANCE.activeHand(actor, nativeStack);
        Deque<Use> active = this.uses.get();
        if (active == null) {
            active = new ArrayDeque<>();
            this.uses.set(active);
        }
        boolean nested = active.stream().anyMatch(use -> use.actor == actor);
        Use use = new Use(actor, nativeStack, hand, nested, nested ? ConsumptionService.instance().beginNested(actor) : null);
        active.push(use);
        return failure -> end(use, failure);
    }

    private boolean preserve(LivingEntity actor, Object nativeStack) {
        if (actor == null || nativeStack == null) {
            return false;
        }
        Deque<Use> active = this.uses.get();
        Use use = active == null ? null : active.peek();
        if (use == null || use.actor != actor || use.stack != nativeStack || !Bukkit.isOwnedByCurrentRegion(actor)) {
            return false;
        }
        if (!ItemCompatBridge.INSTANCE.isConsumeCallerPortion()) {
            return false;
        }
        ItemStack item = ItemCompat.asCraftMirror(nativeStack);
        ItemStack remainder = TavernDataComponents.useRemainderItem(item);
        use.container = remainder == null ? null : remainder.clone();
        use.preserved = true;
        return true;
    }

    private ItemStack end(Use use, Throwable failure) {
        if (use.ended) {
            return null;
        }
        use.ended = true;
        try {
            if (failure == null && use.preserved && !use.nested && use.container != null && !use.container.isEmpty()) {
                drop(use.actor, use.origin, use.container);
            }
            if (failure == null && use.hand != 0 && Bukkit.isOwnedByCurrentRegion(use.actor)) {
                Object current = ItemCompatBridge.INSTANCE.handStack(use.actor, use.hand);
                if (current != null && current != use.stack) {
                    return ItemCompat.asBukkitCopy(current);
                }
            }
        } catch (Exception error) {
            this.plugin.getLogger().log(Level.WARNING, "NPC drink finished but its container/hand notification failed", error);
            if (failure != null) {
                failure.addSuppressed(error);
            }
        } finally {
            Deque<Use> active = this.uses.get();
            if (active != null) {
                if (active.peek() == use) {
                    active.pop();
                } else {
                    active.remove(use);
                }
                if (active.isEmpty()) {
                    this.uses.remove();
                }
            }
            if (use.guard != null) {
                try {
                    use.guard.close();
                } catch (Exception error) {
                    this.plugin.getLogger().log(Level.WARNING, "Cannot close nested NPC drink scope", error);
                }
            }
        }
        return null;
    }

    private void drop(LivingEntity actor, Location fallback, ItemStack item) {
        if (Bukkit.isOwnedByCurrentRegion(actor)) {
            spawn(actor.getLocation(), item);
            return;
        }
        Plugin schedulerOwner = Bukkit.getPluginManager().getPlugin("CraftEngine");
        if (schedulerOwner == null || !schedulerOwner.isEnabled()) {
            return;
        }
        AtomicBoolean claimed = new AtomicBoolean();
        Runnable retired = () -> Bukkit.getRegionScheduler().execute(schedulerOwner, fallback, () -> {
            if (claimed.compareAndSet(false, true)) {
                spawn(fallback, item);
            }
        });
        Object task = actor.getScheduler().run(schedulerOwner, ignored -> {
            if (claimed.compareAndSet(false, true)) {
                spawn(actor.getLocation(), item);
            }
        }, retired);
        if (task == null) {
            retired.run();
        }
    }

    private void spawn(Location location, ItemStack item) {
        org.bukkit.World world = location.getWorld();
        if (world != null && world.isChunkLoaded(location.getBlockX() >> 4, location.getBlockZ() >> 4)
                && Bukkit.isOwnedByCurrentRegion(location)) {
            world.dropItem(location, item.clone());
        }
    }

    @Override
    public void close() {
        if (this.closed) {
            return;
        }
        this.closed = true;
        if (this.handle != null) {
            try {
                this.handle.close();
            } catch (RuntimeException error) {
                throw error;
            } catch (Exception error) {
                throw new IllegalStateException("NPC drink advice reset rejected", error);
            }
        }
    }
}
