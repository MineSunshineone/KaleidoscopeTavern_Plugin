package ict.minesunshineone.kaleidoscope.util;

import org.bukkit.entity.Entity;
import org.bukkit.plugin.IllegalPluginAccessException;
import org.bukkit.plugin.Plugin;

/** Safely schedules entity-bound Folia tasks without throwing during plugin shutdown races. */
public final class SafeScheduling {
    private SafeScheduling() { }

    public static boolean safeSchedule(Entity entity, Plugin owner, Runnable action) {
        return safeSchedule(entity, owner, action, null);
    }

    public static boolean safeSchedule(Entity entity, Plugin owner, Runnable action, Runnable retired) {
        if (entity == null || owner == null || !owner.isEnabled()) {
            return false;
        }
        try {
            return entity.getScheduler().run(owner, task -> action.run(), retired) != null;
        } catch (IllegalPluginAccessException ignored) {
            return false;
        }
    }
}
