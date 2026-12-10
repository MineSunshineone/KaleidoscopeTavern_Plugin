package ict.minesunshineone.tavern.plugin;

import io.papermc.paper.plugin.bootstrap.BootstrapContext;
import io.papermc.paper.plugin.bootstrap.PluginBootstrap;
import net.kaleidoscope.lib.plugin.SourceDataBootstrap;

/** Native registry content must be discovered before registry freeze and client synchronization. */
public final class TavernBootstrap implements PluginBootstrap {
    @Override
    public void bootstrap(BootstrapContext context) {
        SourceDataBootstrap.register(context, "source-data.zip", "tavern_source");
    }
}
