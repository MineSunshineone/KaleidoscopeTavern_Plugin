package ict.minesunshineone.tavern.block.behavior;

import ict.minesunshineone.kaleidoscope.util.Items;
import ict.minesunshineone.tavern.crop.*;
import net.momirealms.craftengine.bukkit.api.event.CustomBlockPlaceEvent;
import net.momirealms.craftengine.bukkit.block.behavior.WaterloggedBlockBehavior;
import net.momirealms.craftengine.bukkit.util.*;
import net.momirealms.craftengine.core.block.*;
import net.momirealms.craftengine.core.block.behavior.*;
import net.momirealms.craftengine.core.block.property.Property;
import net.momirealms.craftengine.core.entity.player.InteractionResult;
import net.momirealms.craftengine.core.plugin.config.ConfigSection;
import net.momirealms.craftengine.core.util.Key;
import net.momirealms.craftengine.core.world.context.*;
import net.momirealms.craftengine.proxy.bukkit.craftbukkit.block.CraftBlockProxy;
import net.momirealms.craftengine.proxy.minecraft.world.level.*;
import net.momirealms.craftengine.proxy.minecraft.world.level.block.state.BlockBehaviourProxy;
import org.bukkit.*;
import org.bukkit.inventory.ItemStack;
import java.util.*;

public final class TrellisBehavior extends WaterloggedBlockBehavior implements BonemealableBlock, RandomTickBlock {
    private static final int[][] GROW_ORDER = {{0,1,0},{1,0,0},{-1,0,0},{0,0,1},{0,0,-1}};
    private final Property<String> type;
    private final Property<Integer> age;
    private final Property<Boolean> waxed;
    private final Key crop;
    private final GrapeClimate climate;
    private final List<Planting> planting;
    private record Planting(Key trellis, List<Key> blocks, List<Object> tags) { }
    private record Growth(Object pos, ImmutableBlockState state) { }
    public TrellisBehavior(BlockDefinition definition, ConfigSection section) {
        super(definition, BlockBehaviorFactory.getProperty(section.path(), definition, "waterlogged", Boolean.class));
        type = BlockBehaviorFactory.getProperty(section.path(), definition, "type", String.class);
        age = BlockBehaviorFactory.getOptionalProperty(definition, "age", Integer.class);
        waxed = age == null ? BlockBehaviorFactory.getProperty(section.path(), definition, "waxed", Boolean.class) : null;
        crop = age == null ? null : section.getNonNullIdentifier("crop");
        climate = GrapeClimate.parse(section);
        planting = section.getList("planting", v -> {
            var rule = v.getAsSection();
            var tags = rule.getList("ground_tags", value -> value.getAsIdentifier());
            // CE's tag cache is a plain map while behavior factories can run concurrently.
            List<Object> nativeTags;
            synchronized (BlockTags.class) { nativeTags = tags.stream().map(BlockTags::getOrCreate).toList(); }
            return new Planting(rule.getNonNullIdentifier("trellis"), rule.getList("ground_blocks", value -> value.getAsIdentifier()), nativeTags);
        });
    }
    public boolean planted() { return age != null; }
    public int age(ImmutableBlockState state) { return age == null ? -1 : state.get(age); }
    @Override public boolean canRandomlyTick(ImmutableBlockState state) { return planted(); }
    private boolean neighbor(Object level, Object pos) {
        var state = GrapeAccess.state(level, pos); return state != null && state.behavior().getFirst(TrellisBehavior.class) != null;
    }
    private boolean[] axes(Object level, Object pos) {
        boolean[] axes = new boolean[3];
        for (int i = 0; i < 3; i++) {
            int x = i == 0 ? 1 : 0, y = i == 1 ? 1 : 0, z = i == 2 ? 1 : 0;
            Object plus = GrapeAccess.offset(pos, x,y,z), minus = GrapeAccess.offset(pos,-x,-y,-z);
            if (!GrapeAccess.outside(level, plus) && !GrapeAccess.readable(level, plus)
                    || !GrapeAccess.outside(level, minus) && !GrapeAccess.readable(level, minus)) return null;
            axes[i] = !GrapeAccess.outside(level, plus) && neighbor(level, plus) || !GrapeAccess.outside(level, minus) && neighbor(level, minus);
        }
        return axes;
    }
    @Override public ImmutableBlockState updateStateForPlacement(BlockPlaceContext context, ImmutableBlockState state) {
        state = super.updateStateForPlacement(context, state);
        boolean[] axes = axes(context.getLevel().minecraftWorld(), LocationUtils.toBlockPos(context.getClickedPos()));
        if (axes == null) return null;
        int clicked = switch (context.getClickedFace().axis()) { case X -> 1; case Y -> 2; case Z -> 4; };
        return state.with(type, TrellisType.placement(axes[0], axes[1], axes[2], clicked).id());
    }
    @Override public Object updateShape(Object block, Object[] args) {
        Object wet = super.updateShape(block, args);
        var state = BlockStateUtils.getOptionalCustomBlockState(wet).orElse(null);
        if (state == null) return wet;
        boolean[] axes = axes(args[updateShape$level], args[updateShape$blockPos]);
        return axes == null ? wet : state.with(type, TrellisType.parse(state.get(type)).update(axes[0], axes[1], axes[2]).id()).customBlockState().minecraftState();
    }
    private Growth growth(Object level, Object pos, ImmutableBlockState state) {
        if (age == null) return null;
        if (state.get(age) < 3) return new Growth(pos, state.with(age, TrellisType.parse(state.get(type)).nextAge(state.get(age))));
        for (int[] step : GROW_ORDER) {
            Object target = GrapeAccess.offset(pos, step[0], step[1], step[2]);
            if (GrapeAccess.outside(level, target)) continue;
            // Adjacent Folia regions normally share a halo; never force a load or access a foreign owner.
            if (!GrapeAccess.readable(level, target)) return null;
            var neighbor = GrapeAccess.state(level, target);
            var behavior = neighbor == null ? null : neighbor.behavior().getFirst(TrellisBehavior.class);
            if (behavior != null && !behavior.planted() && !neighbor.get(behavior.waxed)) {
                var next = blockDefinition.defaultState().with(type, neighbor.get(behavior.type))
                        .with(waterloggedProperty, neighbor.get(behavior.waterloggedProperty)).with(age, step[1] == 1 ? 0 : 3);
                return new Growth(target, next);
            }
        }
        Object below = LocationUtils.below(pos);
        if (!GrapeAccess.readable(level, below) || !BlockBehaviourProxy.BlockStateBaseProxy.INSTANCE.isAir(GrapeAccess.raw(level, below))) return null;
        return new Growth(below, GrapeAccess.defaultState(crop));
    }
    private void grow(Object level, Object pos, ImmutableBlockState state) {
        Growth next = growth(level, pos, state);
        if (next != null) {
            if (LocationUtils.fromBlockPos(next.pos).equals(LocationUtils.fromBlockPos(pos))) GrapeAccess.grow(level, pos, next.state);
            else GrapeAccess.spread(level, pos, next.pos, next.state);
        }
    }
    @Override public void randomTick(Object block, Object[] args) {
        var state = BlockStateUtils.getOptionalCustomBlockState(args[0]).orElse(null);
        if (age != null && state != null && GrapeAccess.randomDouble(args[3]) < climate.chance(GrapeAccess.temperature(args[1], args[2]))) grow(args[1], args[2], state);
    }
    @Override public boolean isValidBonemealTarget(Object block, Object[] args) {
        var state = BlockStateUtils.getOptionalCustomBlockState(args[2]).orElse(null);
        return state != null && growth(args[0], args[1], state) != null;
    }
    @Override public boolean isBonemealSuccess(Object block, Object[] args) { return true; }
    @Override public void performBonemeal(Object block, Object[] args) {
        var state = BlockStateUtils.getOptionalCustomBlockState(args[3]).orElse(null);
        if (state != null) grow(args[0], args[2], state);
    }
    @Override public InteractionResult useOnBlock(UseOnContext context, ImmutableBlockState state) {
        var player = GrapeAccess.player(context); if (player == null) return InteractionResult.FAIL;
        Object level = context.getLevel().minecraftWorld(), pos = LocationUtils.toBlockPos(context.getClickedPos());
        ItemStack held = player.getInventory().getItem(GrapeAccess.slot(context));
        if (age != null) {
            if (GrapeAccess.shears(context)) {
                var bare = GrapeAccess.defaultState(Key.of("kaleidoscope_tavern:trellis"));
                bare = bare.with(bare.<String>getProperty("type"), state.get(type)).with(bare.<Boolean>getProperty("waterlogged"), state.get(waterloggedProperty));
                GrapeAccess.shear(context, state, bare, List.of(GrapeAccess.item("kaleidoscope_tavern:grapevine", 1)), "minecraft:block.beehive.shear");
                return InteractionResult.SUCCESS_AND_CANCEL;
            }
            if (held.getType() == Material.BONE_MEAL && growth(level, pos, state) != null) { context.getPlayer().swingHand(context.getHand()); return InteractionResult.SUCCESS; }
            return InteractionResult.PASS;
        }
        boolean wax = state.get(waxed);
        if (wax && org.bukkit.Tag.ITEMS_AXES.isTagged(held.getType()) || !wax && held.getType() == Material.HONEYCOMB) {
            if (GrapeAccess.set(level, pos, state.with(waxed, !wax))) {
                player.getWorld().playSound(player.getLocation(), wax ? "minecraft:item.axe.wax_off" : "minecraft:item.honeycomb.wax_on", 1, 1);
                LevelAccessorProxy.INSTANCE.levelEvent(level, wax ? 3004 : 3003, pos, 0);
            }
            return InteractionResult.SUCCESS_AND_CANCEL;
        }
        if (!Items.id(held).equals("kaleidoscope_tavern:grapevine") || !state.get(type).equals("single")) return InteractionResult.PASS;
        Object below = LocationUtils.below(pos); if (!GrapeAccess.readable(level, below)) return InteractionResult.FAIL;
        Object ground = GrapeAccess.raw(level, below);
        for (Planting rule : planting) if (rule.blocks.contains(BlockStateUtils.getBlockOwnerIdFromState(ground))
                || rule.tags.stream().anyMatch(tag -> BlockBehaviourProxy.BlockStateBaseProxy.INSTANCE.is$1(ground, tag))) {
            var planted = GrapeAccess.defaultState(rule.trellis);
            planted = planted.with(planted.<Boolean>getProperty("waterlogged"), state.get(waterloggedProperty));
            var target = CraftBlockProxy.INSTANCE.at(level, pos); ItemStack original = held.clone();
            if (!net.momirealms.craftengine.bukkit.plugin.BukkitCraftEngine.instance().antiGriefProvider()
                    .test(player, net.momirealms.craftengine.libraries.antigrieflib.Flag.PLACE, target.getLocation())) return InteractionResult.FAIL;
            var event = new CustomBlockPlaceEvent(player, target.getLocation(), planted, target, context.getHand());
            if (event.callEvent() && Bukkit.isOwnedByCurrentRegion(player) && player.getWorld() == target.getWorld()
                    && GrapeAccess.state(level, pos) == state && original.equals(player.getInventory().getItem(GrapeAccess.slot(context)))
                    && GrapeAccess.set(level, pos, planted)) {
                Items.consume(player, held);
                player.getWorld().playSound(target.getLocation(), "minecraft:block.crop.plant", 1, 1);
            }
            break;
        }
        return InteractionResult.SUCCESS_AND_CANCEL;
    }
}
