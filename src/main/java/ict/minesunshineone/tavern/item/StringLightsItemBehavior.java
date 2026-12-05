package ict.minesunshineone.tavern.item;

import ict.minesunshineone.tavern.plugin.KaleidoscopeTavernPlugin;
import ict.minesunshineone.tavern.block.entity.StringLightsController;
import net.momirealms.craftengine.bukkit.item.behavior.FurnitureItemBehavior;
import net.momirealms.craftengine.core.item.behavior.*;
import net.momirealms.craftengine.core.entity.player.InteractionResult;
import net.momirealms.craftengine.core.util.*;
import net.momirealms.craftengine.core.world.*;
import net.momirealms.craftengine.core.world.context.*;
import org.bukkit.Bukkit;
import org.bukkit.Location;

public final class StringLightsItemBehavior extends ItemBehavior implements FurnitureItem {
    private static final ThreadLocal<Boolean> PLACING = ThreadLocal.withInitial(() -> false);
    private final KaleidoscopeTavernPlugin plugin;
    private final FurnitureItemBehavior delegate;
    public StringLightsItemBehavior(KaleidoscopeTavernPlugin plugin, FurnitureItemBehavior delegate) { this.plugin = plugin; this.delegate = delegate; }
    @Override public Key furniture() { return delegate.furniture(); }
    public static boolean placing() { return PLACING.get(); }
    @Override public InteractionResult useOnBlock(UseOnContext context) {
        if (!plugin.isEnabled() || context.getPlayer() == null) return InteractionResult.FAIL;
        var world = (org.bukkit.World) context.getLevel().platformWorld(); var clicked = context.getClickedPos();
        if (!Bukkit.isOwnedByCurrentRegion((org.bukkit.entity.Player) context.getPlayer().platformPlayer())
                || !Bukkit.isOwnedByCurrentRegion(new Location(world, clicked.x(), clicked.y(), clicked.z()))) return InteractionResult.FAIL;
        var placement = new BlockPlaceContext(context); var pos = placement.getClickedPos();
        Location target = new Location(world, pos.x(), pos.y(), pos.z());
        if (pos.y() < world.getMinHeight() || pos.y() >= world.getMaxHeight() || !Bukkit.isOwnedByCurrentRegion(target)
                || !placement.canPlace() || StringLightsController.at(target) != null) return InteractionResult.FAIL;
        Direction face = context.getClickedFace().stepY() == 0 ? context.getClickedFace() : Direction.UP;
        var hit = new BlockHitResult(new Vec3d(pos.x() + .5, pos.y(), pos.z() + .5), face, clicked, context.isInside());
        var normalized = new UseOnContext(context.getLevel(), context.getPlayer(), context.getHand(), context.getItem(), hit);
        boolean previous = PLACING.get(); PLACING.set(true);
        try { return delegate.place(normalized); }
        catch (StringLightsController.PlacementRejected rejected) { rejected.abort(); return InteractionResult.FAIL; }
        finally { if (previous) PLACING.set(true); else PLACING.remove(); }
    }
}
