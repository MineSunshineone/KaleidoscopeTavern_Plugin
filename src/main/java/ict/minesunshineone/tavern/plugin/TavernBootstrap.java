package ict.minesunshineone.tavern.plugin;

import io.papermc.paper.plugin.bootstrap.BootstrapContext;
import io.papermc.paper.plugin.bootstrap.PluginBootstrap;
import io.papermc.paper.plugin.lifecycle.event.types.LifecycleEvents;
import java.io.IOException;
import java.net.URISyntaxException;
import java.util.Objects;

/** Native registry content must be discovered before registry freeze and client synchronization. */
public final class TavernBootstrap implements PluginBootstrap {
    @Override public void bootstrap(BootstrapContext context) {
        context.getLifecycleManager().registerEventHandler(LifecycleEvents.DATAPACK_DISCOVERY,event->{
            try {
                var uri=Objects.requireNonNull(TavernBootstrap.class.getResource("/datapack")).toURI();
                var pack=event.registrar().discoverPack(uri,"tavern_source",config->config.autoEnableOnServerStart(true));
                if(pack==null)throw new IllegalStateException("Tavern native datapack discovery failed");
                ict.minesunshineone.kaleidoscope.util.NativeDatapackTitle.prepare(pack);
            } catch(IOException|URISyntaxException error) {throw new IllegalStateException("Cannot discover Tavern's native registry content",error);}
        });
    }
}
