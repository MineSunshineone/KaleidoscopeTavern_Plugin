package ict.minesunshineone.tavern.compat;

import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.Plugin;

/**
 * Multi-version (1.21.1-26.3) shared per-player tick dispatcher:
 * multiplexes subscribers onto a single Paper 1.21.2+ ClientTickEndEvent listener
 * (or a single per-player entity scheduler on Paper 1.21.1) and short-circuits
 * before touching the event when no subscriber has active work.
 */
public final class ClientTickCompat {
    private static final Map<Plugin, Dispatcher> DISPATCHERS = new ConcurrentHashMap<>();

    private record Subscriber(BooleanSupplier hasWork, Consumer<Player> onTick) { }

    private ClientTickCompat() { }

    public static AutoCloseable register(Plugin plugin, Consumer<Player> onTick) {
        return register(plugin, () -> true, onTick);
    }

    public static AutoCloseable register(Plugin plugin, BooleanSupplier hasWork, Consumer<Player> onTick) {
        Subscriber subscriber = new Subscriber(hasWork, onTick);
        Dispatcher dispatcher;
        synchronized (DISPATCHERS) {
            dispatcher = DISPATCHERS.computeIfAbsent(plugin, Dispatcher::create);
            dispatcher.subscribers.add(subscriber);
        }
        return () -> {
            synchronized (DISPATCHERS) {
                dispatcher.subscribers.remove(subscriber);
                if (dispatcher.subscribers.isEmpty() && DISPATCHERS.remove(plugin, dispatcher)) {
                    dispatcher.close();
                }
            }
        };
    }

    private static final class Dispatcher implements AutoCloseable {
        final CopyOnWriteArrayList<Subscriber> subscribers = new CopyOnWriteArrayList<>();
        final AutoCloseable backing;

        private Dispatcher(AutoCloseable backing) {
            this.backing = backing;
        }

        private boolean anyActive() {
            for (Subscriber sub : this.subscribers) {
                if (sub.hasWork.getAsBoolean()) {
                    return true;
                }
            }
            return false;
        }

        private void dispatch(Player player) {
            for (Subscriber sub : this.subscribers) {
                if (sub.hasWork.getAsBoolean()) {
                    sub.onTick.accept(player);
                }
            }
        }

        @SuppressWarnings("unchecked")
        static Dispatcher create(Plugin plugin) {
            Dispatcher[] holder = new Dispatcher[1];
            AutoCloseable backing;
            try {
                Class<? extends Event> eventClass = (Class<? extends Event>)
                        Class.forName("io.papermc.paper.event.packet.ClientTickEndEvent");
                MethodHandle getPlayer = MethodHandles.publicLookup()
                        .unreflect(eventClass.getMethod("getPlayer"))
                        .asType(MethodType.methodType(Player.class, Object.class));
                Listener listener = new Listener() { };
                Bukkit.getPluginManager().registerEvent(
                        eventClass,
                        listener,
                        EventPriority.MONITOR,
                        (ignored, event) -> {
                            Dispatcher self = holder[0];
                            if (self == null || !self.anyActive() || !eventClass.isInstance(event)) {
                                return;
                            }
                            try {
                                Player online = (Player) getPlayer.invokeExact((Object) event);
                                if (online != null) {
                                    self.dispatch(online);
                                }
                            } catch (Throwable error) {
                                if (error instanceof Error err) {
                                    throw err;
                                }
                                throw new IllegalStateException("Cannot dispatch ClientTickEndEvent", error);
                            }
                        },
                        plugin,
                        false
                );
                backing = () -> HandlerList.unregisterAll(listener);
            } catch (ClassNotFoundException | NoSuchMethodException | IllegalAccessException legacy1211) {
                backing = new LegacyTicker(plugin, () -> {
                    Dispatcher self = holder[0];
                    return self != null && self.anyActive();
                }, player -> {
                    Dispatcher self = holder[0];
                    if (self != null) {
                        self.dispatch(player);
                    }
                });
            }
            Dispatcher dispatcher = new Dispatcher(backing);
            holder[0] = dispatcher;
            return dispatcher;
        }

        @Override
        public void close() {
            try {
                this.backing.close();
            } catch (Exception ignored) { }
        }
    }

    private static final class LegacyTicker implements Listener, AutoCloseable {
        private final Plugin plugin;
        private final BooleanSupplier anyActive;
        private final Consumer<Player> onTick;
        private final Map<UUID, ScheduledTask> tasks = new ConcurrentHashMap<>();
        private volatile boolean closed;

        LegacyTicker(Plugin plugin, BooleanSupplier anyActive, Consumer<Player> onTick) {
            this.plugin = plugin;
            this.anyActive = anyActive;
            this.onTick = onTick;
            Bukkit.getPluginManager().registerEvents(this, plugin);
            for (Player player : Bukkit.getOnlinePlayers()) {
                watch(player);
            }
        }

        private void watch(Player player) {
            if (this.closed || !this.plugin.isEnabled()) {
                return;
            }
            UUID id = player.getUniqueId();
            ScheduledTask task = player.getScheduler().runAtFixedRate(this.plugin, ignored -> {
                if (!this.closed && this.plugin.isEnabled() && this.anyActive.getAsBoolean() && player.isOnline()) {
                    this.onTick.accept(player);
                }
            }, () -> this.tasks.remove(id), 1L, 1L);
            if (task != null) {
                ScheduledTask old = this.tasks.put(id, task);
                if (old != null) {
                    old.cancel();
                }
                if (this.closed) {
                    task.cancel();
                    this.tasks.remove(id, task);
                }
            }
        }

        @EventHandler(priority = EventPriority.MONITOR)
        public void join(PlayerJoinEvent event) {
            watch(event.getPlayer());
        }

        @EventHandler(priority = EventPriority.MONITOR)
        public void quit(PlayerQuitEvent event) {
            ScheduledTask task = this.tasks.remove(event.getPlayer().getUniqueId());
            if (task != null) {
                task.cancel();
            }
        }

        @Override
        public void close() {
            this.closed = true;
            HandlerList.unregisterAll(this);
            for (ScheduledTask task : this.tasks.values()) {
                task.cancel();
            }
            this.tasks.clear();
        }
    }
}
