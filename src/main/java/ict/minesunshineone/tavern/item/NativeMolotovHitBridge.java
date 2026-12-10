package ict.minesunshineone.tavern.item;

import java.util.function.Consumer;
import org.bukkit.entity.Projectile;

/** Tagged carrier snowballs use the source's no-damage hit and fire after native block interaction. */
public final class NativeMolotovHitBridge implements AutoCloseable {
    private final AutoCloseable handle;

    public NativeMolotovHitBridge(Consumer<Projectile> onHit) {
        this.handle = ItemCompatBridge.INSTANCE.installMolotovHit(onHit);
    }

    public void setActive(boolean active) {
        ItemCompatBridge.INSTANCE.setMolotovActive(active);
    }

    @Override
    public void close() {
        try {
            this.handle.close();
        } catch (RuntimeException error) {
            throw error;
        } catch (Exception error) {
            throw new IllegalStateException("Could not restore native snowball hit methods", error);
        }
    }
}
