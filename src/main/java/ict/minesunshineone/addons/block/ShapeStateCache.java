package ict.minesunshineone.addons.block;

import net.momirealms.craftengine.proxy.minecraft.world.level.block.state.BlockBehaviourProxy;

/** Shape delegates must not discard CraftEngine's per-state native flags when rebuilding geometry. */
public final class ShapeStateCache {
    private ShapeStateCache() { }

    public static void rebuildGeometry(Object state) {
        var proxy = BlockBehaviourProxy.BlockStateBaseProxy.INSTANCE;
        Object fluid = proxy.getFluidState(state);
        boolean randomTicks = proxy.isRandomlyTicking(state);
        try {
            proxy.initCache(state);
        } finally {
            proxy.setFluidState(state, fluid);
            proxy.setIsRandomlyTicking(state, randomTicks);
        }
    }
}
