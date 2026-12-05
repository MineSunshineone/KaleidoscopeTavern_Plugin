package ict.minesunshineone.tavern.crop;

import ict.minesunshineone.addons.block.ShapeStateCache;
import ict.minesunshineone.tavern.block.behavior.*;
import net.momirealms.craftengine.bukkit.api.CraftEngineBlocks;
import net.momirealms.craftengine.bukkit.api.event.CraftEngineReloadEvent;
import net.momirealms.craftengine.bukkit.util.BlockStateUtils;
import net.momirealms.craftengine.core.block.*;
import net.momirealms.craftengine.proxy.minecraft.world.level.block.state.BlockBehaviourProxy;
import net.momirealms.craftengine.proxy.minecraft.world.phys.AABBProxy;
import net.momirealms.craftengine.proxy.minecraft.world.phys.shapes.ShapesProxy;
import org.bukkit.event.*;
import java.util.*;

/** Native shape delegates; vanilla client carrier selection/collision still needs client acceptance. */
public final class GrapeShapes implements Listener, AutoCloseable {
    private record Original(DelegatingBlock block, Object state, BlockShape shape, Shape installed, boolean collision) { }
    private record Shape(Object outline, Object collision) implements BlockShape {
        @Override public Object getShape(Object block, Object state, Object level, Object pos, Object context) { return outline; }
        @Override public Object getCollisionShape(Object block, Object state, Object level, Object pos, Object context) { return collision; }
        @Override public Object getSupportShape(Object block, Object state, Object level, Object pos) { return collision; }
    }
    private final List<Original> originals = new ArrayList<>();
    @EventHandler(priority = EventPriority.MONITOR)
    public synchronized void reload(CraftEngineReloadEvent event) {
        close();
        Object empty = box(new double[]{0,0,0,0,0,0});
        for (var definition : CraftEngineBlocks.loadedBlocks().values()) for (var state : definition.variantProvider().states()) {
            boolean trellis = state.behavior().getFirst(TrellisBehavior.class) != null;
            boolean fruit = state.behavior().getFirst(GrapeCropBehavior.class) != null;
            boolean wild = state.behavior().getFirst(WildGrapevineBehavior.class) != null;
            if (!trellis && !fruit && !wild) continue;
            Object nativeState = state.customBlockState().minecraftState();
            var owner = (DelegatingBlock) BlockStateUtils.getBlockOwner(nativeState);
            Object outline, collision;
            if (trellis) {
                var type = TrellisType.parse(state.get(state.<String>getProperty("type")));
                outline = union(type.boxes(true)); collision = union(type.boxes(false));
            } else {
                outline = box(fruit ? new double[]{2,6,2,14,16,14} : new double[]{1,0,1,15,16,15}); collision = empty;
            }
            var installed=new Shape(outline,collision);
            originals.add(new Original(owner,nativeState,owner.shapeDelegate().value(),installed,BlockBehaviourProxy.INSTANCE.hasCollision(owner)));
            owner.shapeDelegate().bindValue(installed);
            BlockBehaviourProxy.INSTANCE.setHasCollision(owner, trellis);
            ShapeStateCache.rebuildGeometry(nativeState);
        }
    }
    private static Object box(double[] bounds) {
        return ShapesProxy.INSTANCE.create(AABBProxy.INSTANCE.newInstance(bounds[0]/16, bounds[1]/16, bounds[2]/16, bounds[3]/16, bounds[4]/16, bounds[5]/16));
    }
    private static Object union(List<double[]> boxes) {
        Object result = box(boxes.getFirst());
        for (int i = 1; i < boxes.size(); i++) result = ShapesProxy.INSTANCE.or(result, box(boxes.get(i)));
        return result;
    }
    @Override public synchronized void close() {
        for (Original original : originals.reversed()) if(original.block.shapeDelegate().value()==original.installed){
            original.block.shapeDelegate().bindValue(original.shape);
            BlockBehaviourProxy.INSTANCE.setHasCollision(original.block, original.collision);
            ShapeStateCache.rebuildGeometry(original.state);
        }
        originals.clear();
    }
}
