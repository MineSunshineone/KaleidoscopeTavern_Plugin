package ict.minesunshineone.kaleidoscope.util;

import io.papermc.paper.adventure.AdventureComponent;
import io.papermc.paper.datapack.DiscoveredDatapack;
import io.papermc.paper.datapack.PaperDiscoveredDatapack;
import net.kyori.adventure.text.Component;
import net.minecraft.server.packs.repository.Pack;
import java.lang.reflect.Field;
import java.util.Objects;

/** Paper's lazy title equality needs world registries before they exist during multi-pack discovery. */
public final class NativeDatapackTitle {
    private record Bindings(Field pack, Field nativeValue) { }
    private static final class Native {
        static final Bindings API = resolve();
        private static Bindings resolve() {
            try {
                Field raw = PaperDiscoveredDatapack.class.getDeclaredField("pack");
                Field cached = AdventureComponent.class.getDeclaredField("vanilla");
                raw.setAccessible(true);
                cached.setAccessible(true);
                return new Bindings(raw, cached);
            } catch (ReflectiveOperationException error) {
                throw new IllegalStateException("Unsupported native datapack title wrapper", error);
            }
        }
    }
    private NativeDatapackTitle() { }
    public static void prepare(DiscoveredDatapack discovered) {
        Objects.requireNonNull(discovered, "Datapack discovery failed");
        try {
            var api = Native.API;
            Pack pack = (Pack) api.pack.get(discovered);
            net.minecraft.network.chat.Component title = pack.getTitle();
            if (!(title instanceof AdventureComponent wrapper) || api.nativeValue.get(wrapper) != null) return;
            String name = discovered.getName();
            if (!Component.text(name).equals(wrapper.adventure$component())) throw new IllegalArgumentException("Expected unchanged literal datapack title: " + name);
            // Cache only the equivalent literal on our returned pack; no global registry or serializer changes.
            api.nativeValue.set(wrapper, net.minecraft.network.chat.Component.literal(name));
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException("Cannot prepare native datapack literal title: " + discovered.getName(), error);
        }
    }
}
