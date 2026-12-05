package ict.minesunshineone.tavern.block.behavior;

import net.momirealms.craftengine.bukkit.block.behavior.BukkitBlockBehavior;
import net.momirealms.craftengine.bukkit.util.*;
import net.momirealms.craftengine.core.block.*;
import net.momirealms.craftengine.core.block.behavior.*;
import net.momirealms.craftengine.core.block.property.Property;
import net.momirealms.craftengine.core.entity.player.InteractionResult;
import net.momirealms.craftengine.core.plugin.config.ConfigSection;
import net.momirealms.craftengine.core.util.Key;
import net.momirealms.craftengine.core.world.context.*;
import net.momirealms.craftengine.proxy.minecraft.core.DirectionProxy;
import net.momirealms.craftengine.proxy.minecraft.world.level.*;
import net.momirealms.craftengine.proxy.minecraft.world.level.block.SupportTypeProxy;
import net.momirealms.craftengine.proxy.minecraft.world.level.block.state.BlockBehaviourProxy;
import java.util.List;

public final class WildGrapevineBehavior extends BukkitBlockBehavior implements RandomTickBlock, BonemealableBlock {
    private final Property<Integer> age;
    private final Property<Boolean> sheared;
    private final Key head, body;
    private final Object leaves;
    private final double chance;
    public WildGrapevineBehavior(BlockDefinition definition, ConfigSection section) {
        super(definition);
        age = BlockBehaviorFactory.getOptionalProperty(definition, "age", Integer.class);
        sheared = age == null ? null : BlockBehaviorFactory.getProperty(section.path(), definition, "sheared", Boolean.class);
        head = section.getNonNullIdentifier("head"); body = section.getNonNullIdentifier("body");
        chance = section.getDouble("chance", .15);
        if (!Double.isFinite(chance) || chance < 0 || chance > 1) throw new IllegalArgumentException("Invalid wild grape growth chance");
        synchronized (BlockTags.class) { leaves = BlockTags.getOrCreate(Key.of("minecraft:leaves")); }
    }
    public boolean head() { return age != null; }
    private boolean vine(ImmutableBlockState state) { return state != null && (state.owner().value().id().equals(head) || state.owner().value().id().equals(body)); }
    @Override public boolean canRandomlyTick(ImmutableBlockState state) { return age != null && state.get(age) < 25; }
    @Override public boolean canSurvive(Object block, Object[] args) {
        Object above = LocationUtils.above(args[2]);
        if (GrapeAccess.outside(args[1], above)) return false;
        if (!GrapeAccess.readable(args[1], above)) return true;
        Object support = GrapeAccess.raw(args[1], above);
        return vine(BlockStateUtils.getOptionalCustomBlockState(support).orElse(null))
                || BlockBehaviourProxy.BlockStateBaseProxy.INSTANCE.is$1(support, leaves)
                || BlockBehaviourProxy.BlockStateBaseProxy.INSTANCE.isFaceSturdy(support, args[1], above, DirectionProxy.DOWN, SupportTypeProxy.FULL);
    }
    @Override public ImmutableBlockState updateStateForPlacement(BlockPlaceContext context, ImmutableBlockState state) {
        Object level = context.getLevel().minecraftWorld(), pos = LocationUtils.toBlockPos(context.getClickedPos());
        Object below = LocationUtils.below(pos);
        if (GrapeAccess.readable(level, below) && vine(GrapeAccess.state(level, below))) return GrapeAccess.defaultState(body);
        var next = GrapeAccess.defaultState(head);
        return next.with(next.<Integer>getProperty("age"), GrapeAccess.randomInt(LevelProxy.INSTANCE.getRandom(level), 25));
    }
    @Override public Object updateShape(Object block, Object[] args) {
        Object level = args[updateShape$level], pos = args[updateShape$blockPos];
        boolean survives = canSurvive(block, new Object[]{args[0], level, pos});
        var direction = DirectionUtils.fromNMSDirection(args[updateShape$direction]);
        if (direction == net.momirealms.craftengine.core.util.Direction.UP && !survives) LevelAccessorProxy.INSTANCE.scheduleTick$0(level, pos, block, 1);
        Object below = LocationUtils.below(pos);
        if (!GrapeAccess.readable(level, below)) return args[0];
        var state = BlockStateUtils.getOptionalCustomBlockState(args[0]).orElse(null);
        if (state == null) return args[0];
        if (age != null && (direction == net.momirealms.craftengine.core.util.Direction.DOWN
                || direction == net.momirealms.craftengine.core.util.Direction.UP && survives) && vine(GrapeAccess.state(level, below)))
            return GrapeAccess.defaultState(body).customBlockState().minecraftState();
        if (age == null && direction == net.momirealms.craftengine.core.util.Direction.DOWN && !vine(GrapeAccess.state(level, below))) {
            var next = GrapeAccess.defaultState(head);
            Object converted = next.with(next.<Integer>getProperty("age"), GrapeAccess.randomInt(args[7], 25)).customBlockState().minecraftState();
            if (!survives) LevelAccessorProxy.INSTANCE.scheduleTick$0(level, pos, BlockStateUtils.getBlockOwner(converted), 1);
            return converted;
        }
        return args[0];
    }
    @Override public void tick(Object block, Object[] args) {
        if (!canSurvive(block, args)) LevelWriterProxy.INSTANCE.destroyBlock(args[1], args[2], true);
    }
    private Object headPos(Object level, Object pos) {
        for (Object cursor = pos; GrapeAccess.readable(level, cursor); cursor = LocationUtils.below(cursor)) {
            var state = GrapeAccess.state(level, cursor);
            if (!vine(state)) return null;
            if (state.owner().value().id().equals(head)) return cursor;
        }
        return null;
    }
    @Override public void randomTick(Object block, Object[] args) {
        var state = BlockStateUtils.getOptionalCustomBlockState(args[0]).orElse(null);
        if (age != null && state != null && state.get(age) < 25 && !state.get(sheared) && GrapeAccess.randomDouble(args[3]) < chance)
            grow(args[1], args[2], state);
    }
    private void grow(Object level, Object pos, ImmutableBlockState state) {
        Object below = LocationUtils.below(pos);
        if (GrapeAccess.readable(level, below) && BlockBehaviourProxy.BlockStateBaseProxy.INSTANCE.isAir(GrapeAccess.raw(level, below)))
            GrapeAccess.spread(level, pos, below, state.with(state.<Integer>getProperty("age"), Math.min(25, state.get(state.<Integer>getProperty("age")) + 1)));
    }
    @Override public boolean isValidBonemealTarget(Object block, Object[] args) {
        Object head = headPos(args[0], args[1]); if (head == null) return false;
        var state = GrapeAccess.state(args[0], head);
        if (state.get(state.<Boolean>getProperty("sheared"))) return false;
        Object below = LocationUtils.below(head);
        return age == null || GrapeAccess.readable(args[0], below) && BlockBehaviourProxy.BlockStateBaseProxy.INSTANCE.isAir(GrapeAccess.raw(args[0], below));
    }
    @Override public boolean isBonemealSuccess(Object block, Object[] args) { return true; }
    @Override public void performBonemeal(Object block, Object[] args) {
        Object head = headPos(args[0], args[2]); if (head == null) return;
        var state = GrapeAccess.state(args[0], head);
        if (!state.get(state.<Boolean>getProperty("sheared"))) grow(args[0], head, state);
    }
    @Override public InteractionResult useOnBlock(UseOnContext context, ImmutableBlockState state) {
        if (age == null || !GrapeAccess.shears(context)) return InteractionResult.PASS;
        if (GrapeAccess.player(context) == null) return InteractionResult.FAIL;
        if (!state.get(sheared)) GrapeAccess.shear(context, state, state.with(sheared, true), List.of(), "minecraft:entity.sheep.shear");
        return InteractionResult.SUCCESS_AND_CANCEL;
    }
}
