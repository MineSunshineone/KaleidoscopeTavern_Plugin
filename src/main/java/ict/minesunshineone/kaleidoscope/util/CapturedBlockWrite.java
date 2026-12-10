package ict.minesunshineone.kaleidoscope.util;

import io.papermc.paper.threadedregions.RegionizedWorldData;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.bukkit.craftbukkit.block.CraftBlockState;
import java.util.Map;
import java.util.Objects;

/** Preserve native capture records rather than submitting a second AIR proposal when undoing a tree. */
public final class CapturedBlockWrite {
    private final Map<BlockPos, CraftBlockState> states;
    private final BlockPos pos;
    private final BlockState target;
    private final CraftBlockState before;
    private final BlockState beforeState;
    private final int beforeFlags;
    private CraftBlockState written;
    private int writtenFlags;
    public CapturedBlockWrite(Map<BlockPos, CraftBlockState> states, BlockPos pos, BlockState target) {
        this.states = Objects.requireNonNull(states); this.pos = Objects.requireNonNull(pos); this.target = Objects.requireNonNull(target);
        before = states.get(pos); beforeState = before == null ? null : before.getHandle(); beforeFlags = before == null ? 0 : before.getFlags();
    }
    public static Map<BlockPos, CraftBlockState> activeStates(Object level) {
        if (!(level instanceof Level nativeLevel)) return null;
        RegionizedWorldData data = nativeLevel.getCurrentWorldData();
        return data.captureTreeGeneration ? data.capturedBlockStates : null;
    }
    public void capture() { written = states.get(pos); if (written != null) writtenFlags = written.getFlags(); }
    public boolean matches() { return written != null && states.get(pos) == written && written.getHandle() == target && written.getFlags() == writtenFlags; }
    public void restore() {
        if (!matches()) return;
        if (before == null) { states.remove(pos, written); return; }
        if (before == written) {
            before.setBlock(beforeState);
            before.setFlags(beforeFlags);
        } else states.replace(pos, written, before);
    }
}
