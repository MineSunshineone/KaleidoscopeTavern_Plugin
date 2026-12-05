package ict.minesunshineone.tavern.block.entity;

import net.momirealms.craftengine.core.item.Item;
import net.momirealms.craftengine.core.loot.LootContext;
import net.momirealms.craftengine.core.loot.entry.SingleItemLootEntryContainer;
import net.momirealms.craftengine.core.loot.function.LootFunctions;
import net.momirealms.craftengine.core.plugin.config.*;
import net.momirealms.craftengine.core.plugin.context.CommonConditions;
import net.momirealms.craftengine.core.plugin.context.parameter.DirectContextParameters;
import net.momirealms.craftengine.core.util.Key;
import org.bukkit.Location;
import java.util.function.Consumer;

public final class BoardAnchorDrops extends SingleItemLootEntryContainer {
    public BoardAnchorDrops(ConfigSection section){super(Key.of("kaleidoscope_tavern:base_sandwich_board"),section.getList(ConfigKeys.of("condition(s)"),CommonConditions::fromConfig),section.getList("functions",LootFunctions::fromConfig),section.getInt("weight",1),section.getInt("quality"));}
    @Override protected void createItem(Consumer<Item> consumer,LootContext context){
        var position=context.getOptionalParameter(DirectContextParameters.POSITION);if(position.isEmpty())return;var at=position.get();
        Item item=BoardAnchors.claim(new Location((org.bukkit.World)at.world.platformWorld(),at.x,at.y,at.z));if(item!=null)consumer.accept(item);
    }
}
