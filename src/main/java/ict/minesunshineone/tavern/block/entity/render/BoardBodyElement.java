package ict.minesunshineone.tavern.block.entity.render;

import net.momirealms.craftengine.bukkit.entity.furniture.element.*;
import net.momirealms.craftengine.bukkit.util.EntityUtils;
import net.momirealms.craftengine.core.entity.culling.ViewRangeCullable;
import net.momirealms.craftengine.core.entity.furniture.Furniture;
import net.momirealms.craftengine.core.entity.furniture.element.FurnitureElement;
import net.momirealms.craftengine.core.entity.player.Player;
import net.momirealms.craftengine.core.plugin.config.ConfigSection;
import java.util.Map;

/** Changing flowers replaces the cached CE item metadata, without replacing the furniture entity. */
public final class BoardBodyElement implements FurnitureElement,ViewRangeCullable {
    private final Furniture furniture;
    private volatile ItemDisplayFurnitureElement element;
    public BoardBodyElement(Furniture furniture){this.furniture=furniture;}
    public void rebuild(String item){
        var config=(ItemDisplayFurnitureElementConfig)ItemDisplayFurnitureElementConfig.FACTORY.create(ConfigSection.ofRoot(Map.of("item",item,"display_transform","NONE","translation","0,0.5,0")));
        var previous=element;element=previous==null?config.create(furniture,config.getPos(furniture)):config.transform(furniture,previous,config.getPos(furniture));
    }
    @Override public void gatherInteractableEntityId(java.util.function.IntConsumer collector){ }
    @Override public void show(Player player){var frame=element;if(frame!=null)frame.show(player);}
    @Override public void hide(Player player){var frame=element;if(frame!=null)frame.hide(player);}
    @Override public void update(Player player){var frame=element;if(frame==null)return;var pos=frame.position;player.sendPacket(EntityUtils.createUpdatePosPacket(frame.entityId,pos.x,pos.y,pos.z,pos.yRot,pos.xRot,false),false);frame.update(player);}
    @Override public void setCulled(Player player,boolean culled){var frame=element;if(frame!=null)frame.setCulled(player,culled);}
}
