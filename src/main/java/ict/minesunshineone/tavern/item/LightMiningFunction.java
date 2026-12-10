package ict.minesunshineone.tavern.item;

import net.kaleidoscope.lib.hook.NativeHookRegistry;
import net.momirealms.craftengine.core.entity.furniture.Furniture;
import net.momirealms.craftengine.core.plugin.context.CommonFunctionType;
import net.momirealms.craftengine.core.plugin.context.Context;
import net.momirealms.craftengine.core.plugin.context.function.Function;
import net.momirealms.craftengine.core.plugin.context.parameter.DirectContextParameters;
import net.momirealms.craftengine.core.registry.BuiltInRegistries;
import net.momirealms.craftengine.core.registry.Registries;
import net.momirealms.craftengine.core.registry.WritableRegistry;
import net.momirealms.craftengine.core.util.Key;
import net.momirealms.craftengine.core.util.ResourceKey;
import org.bukkit.entity.Player;

/** The registered CE function dispatches through NativeHookRegistry across plugin reload lifetimes. */
public final class LightMiningFunction implements Function<Context> {
    public static final String ID = "kaleidoscope_tavern:mine_light";
    public static final String HOOK_KEY = "tavern:mine_light";

    @FunctionalInterface
    public interface Handler {
        boolean handle(Player player, Furniture furniture, boolean afterBreak);
    }

    private LightMiningFunction() { }

    public static void bind(Handler handler) {
        NativeHookRegistry.bind(HOOK_KEY, (java.util.function.Function<Object[], Boolean>) args ->
                handler.handle((Player) args[0], (Furniture) args[1], (Boolean) args[2]));
    }

    public static void unbind() {
        NativeHookRegistry.unbind(HOOK_KEY);
    }

    @Override
    @SuppressWarnings("unchecked")
    public void run(Context context) {
        var event = context.getOptionalParameter(DirectContextParameters.EVENT);
        if (event.isEmpty() || event.get().isCancelled()) {
            return;
        }
        var player = context.getOptionalParameter(DirectContextParameters.PLAYER);
        var furniture = context.getOptionalParameter(DirectContextParameters.FURNITURE);
        if (player.isEmpty() || furniture.isEmpty()) {
            return;
        }
        Object raw = NativeHookRegistry.get(HOOK_KEY);
        if (!(raw instanceof java.util.function.Function<?, ?> fn)) {
            event.get().setCancelled(true);
            return;
        }
        try {
            Object cancel = ((java.util.function.Function<Object[], Object>) fn).apply(new Object[]{
                    (Player) player.get().platformPlayer(),
                    furniture.get(),
                    context.getOptionalParameter(DirectContextParameters.HIT_TIMES).isEmpty()
            });
            if (Boolean.TRUE.equals(cancel)) {
                event.get().setCancelled(true);
            }
        } catch (RuntimeException | LinkageError error) {
            event.get().setCancelled(true);
            throw error;
        }
    }

    @SuppressWarnings("unchecked")
    public static void register() {
        Key id = Key.of(ID);
        if (BuiltInRegistries.COMMON_FUNCTION_TYPE.getValue(id) != null) {
            return;
        }
        CommonFunctionType<LightMiningFunction> function = new CommonFunctionType<>(id, section -> new LightMiningFunction());
        ((WritableRegistry<CommonFunctionType<? extends Function<Context>>>) BuiltInRegistries.COMMON_FUNCTION_TYPE)
                .register(ResourceKey.create(Registries.COMMON_FUNCTION_TYPE.location(), id), function);
    }
}
