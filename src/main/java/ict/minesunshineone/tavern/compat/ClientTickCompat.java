package ict.minesunshineone.tavern.compat;

import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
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
 * Multi-version (1.21.1-26.3) per-player tick bridge:
 * registers Paper 1.21.2+ ClientTickEndEvent dynamically when present,
 * falling back to per-player entity scheduler tasks on Paper 1.21.1.
 */
public final class ClientTickCompat {
    private ClientTickCompat() { }

    @SuppressWarnings("unchecked")
    public static AutoCloseable register(Plugin plugin, Consumer<Player> onTick) {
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
                        if (!eventClass.isInstance(event)) {
                            return;
                        }
                        try {
                            Player online = (Player) getPlayer.invokeExact((Object) event);
                            if (online != null) {
                                onTick.accept(online);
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
            return () -> HandlerList.unregisterAll(listener);
        } catch (ClassNotFoundException | NoSuchMethodException | IllegalAccessException legacy1211) {
            return new LegacyTicker(plugin, onTick);
        }
    }

    private static final class LegacyTicker implements Listener, AutoCloseable {
        private final Plugin plugin;
        private final Consumer<Player> onTick;
        private final Map<UUID, ScheduledTask> tasks = new ConcurrentHashMap<>();
        private volatile boolean closed;

        LegacyTicker(Plugin plugin, Consumer<Player> onTick) {
            this.plugin = plugin;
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
                if (!this.closed && this.plugin.isEnabled() && player.isOnline()) {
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
