package ict.minesunshineone.tavern.block.behavior;

import ict.minesunshineone.tavern.block.entity.*;
import ict.minesunshineone.tavern.item.SandwichBoardItemBehavior;
import net.momirealms.craftengine.bukkit.api.event.FurniturePlaceEvent;
import org.bukkit.event.*;

public final class BoardAnchorEvents implements Listener {
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true) public void placing(FurniturePlaceEvent event){
        if(!SandwichBoardItemBehavior.placing())return;var board=TextBoards.board(event.furniture());if(board==null)return;
        if(!board.stageAnchor())event.setCancelled(true);
    }
}
