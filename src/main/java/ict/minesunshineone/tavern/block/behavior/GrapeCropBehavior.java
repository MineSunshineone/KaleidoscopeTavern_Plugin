package ict.minesunshineone.tavern.block.behavior;

import ict.minesunshineone.tavern.crop.GrapeClimate;
import net.momirealms.craftengine.bukkit.block.behavior.BukkitBlockBehavior;
import net.momirealms.craftengine.bukkit.block.behavior.CropBlockBehavior;
import net.momirealms.craftengine.bukkit.util.BlockStateUtils;
import net.momirealms.craftengine.bukkit.util.LocationUtils;
import net.momirealms.craftengine.core.block.*;
import net.momirealms.craftengine.core.block.behavior.*;
import net.momirealms.craftengine.core.block.property.Property;
import net.momirealms.craftengine.core.entity.player.InteractionResult;
import net.momirealms.craftengine.core.plugin.config.ConfigSection;
import net.momirealms.craftengine.core.world.context.UseOnContext;
import net.momirealms.craftengine.proxy.minecraft.world.level.LevelProxy;
import net.momirealms.craftengine.proxy.minecraft.world.level.block.BlocksProxy;
import org.bukkit.inventory.ItemStack;
import java.util.*;

public final class GrapeCropBehavior extends BukkitBlockBehavior implements BonemealableBlock, RandomTickBlock {
    private final Property<Integer> age;
    private final GrapeClimate climate;
    private final String fruit;
    private final CropBlockBehavior boneMealUse;
    public GrapeCropBehavior(BlockDefinition definition, ConfigSection section) {
        super(definition);
        age = BlockBehaviorFactory.getProperty(section.path(), definition, "age", Integer.class);
        climate = GrapeClimate.parse(section);
        fruit = section.getNonNullIdentifier("fruit").asString();
        boneMealUse = CropBlockBehavior.FACTORY.create(definition, section);
    }
    @Override public boolean canRandomlyTick(ImmutableBlockState state) { return state.get(age) < 5; }
    @Override public boolean canSurvive(Object block, Object[] args) {
        Object above = LocationUtils.above(args[2]);
        if (GrapeAccess.outside(args[1], above)) return false;
        if (!GrapeAccess.readable(args[1], above)) return true;
        var support = GrapeAccess.state(args[1], above);
        var trellis = support == null ? null : support.behavior().getFirst(TrellisBehavior.class);
        return trellis != null && trellis.planted() && trellis.age(support) == 3;
    }
    @Override public Object updateShape(Object block, Object[] args) {
        return canSurvive(block, new Object[]{args[0], args[updateShape$level], args[updateShape$blockPos]}) ? args[0] : BlocksProxy.AIR$defaultState;
    }
    @Override public void randomTick(Object block, Object[] args) {
        var state = BlockStateUtils.getOptionalCustomBlockState(args[0]).orElse(null);
        if (state != null && state.get(age) < 5 && GrapeAccess.randomDouble(args[3]) < climate.chance(GrapeAccess.temperature(args[1], args[2])))
            grow(args[1], args[2], state, args[3]);
    }
    private void grow(Object level, Object pos, ImmutableBlockState state, Object random) {
        GrapeAccess.grow(level, pos, state.with(age, Math.min(5, state.get(age) + 1 + GrapeAccess.randomInt(random, 2))));
    }
    @Override public boolean isValidBonemealTarget(Object block, Object[] args) {
        var state = BlockStateUtils.getOptionalCustomBlockState(args[2]).orElse(null);
        return state != null && state.get(age) < 5;
    }
    @Override public boolean isBonemealSuccess(Object block, Object[] args) { return true; }
    @Override public void performBonemeal(Object block, Object[] args) {
        var state = BlockStateUtils.getOptionalCustomBlockState(args[3]).orElse(null);
        if (state != null && state.get(age) < 5) grow(args[0], args[2], state, args[1]);
    }
    @Override public InteractionResult useOnBlock(UseOnContext context, ImmutableBlockState state) {
        if (!GrapeAccess.shears(context) || state.get(age) < 5) return boneMealUse.useOnBlock(context, state);
        if (GrapeAccess.player(context) == null) return InteractionResult.FAIL;
        List<ItemStack> drops = new ArrayList<>(); drops.add(GrapeAccess.item(fruit, 3));
        Object random = LevelProxy.INSTANCE.getRandom(context.getLevel().minecraftWorld());
        if (GrapeAccess.randomFloat(random) < .3f) drops.add(GrapeAccess.item("kaleidoscope_tavern:green_grape", 1 + GrapeAccess.randomInt(random, 2)));
        GrapeAccess.shear(context, state, null, drops, "minecraft:block.beehive.shear");
        return InteractionResult.SUCCESS_AND_CANCEL;
    }
}
