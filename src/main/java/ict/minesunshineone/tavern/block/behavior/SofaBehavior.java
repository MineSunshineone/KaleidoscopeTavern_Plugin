package ict.minesunshineone.tavern.block.behavior;

import ict.minesunshineone.tavern.item.StoolSeats;
import ict.minesunshineone.tavern.block.entity.SofaController;
import net.momirealms.craftengine.core.block.entity.*;
import net.momirealms.craftengine.core.util.Key;
import net.momirealms.craftengine.core.block.*;
import net.momirealms.craftengine.core.entity.player.InteractionResult;
import net.momirealms.craftengine.core.plugin.config.ConfigSection;
import net.momirealms.craftengine.core.world.context.*;

/** The source sofa combines IConnectionBlock, waterlogging and its existing seat lifecycle. */
public final class SofaBehavior extends StoolBehavior {
    private final ConnectedDecorationBehavior connections;
    private final Key models;
    public SofaBehavior(BlockDefinition definition,StoolSeats seats,ConfigSection config){
        super(definition,seats,config);
        String prefix=config.getString("models","");models=prefix.isEmpty()?null:Key.of(prefix);
        connections=new ConnectedDecorationBehavior(definition,seats.plugin(),SofaBehavior.class,seats::active);
    }
    public ConnectedDecorationBehavior connectionUpdates(){return connections;}
    @Override public BlockEntityController createBlockEntityController(BlockEntity entity){return models==null?super.createBlockEntityController(entity):new SofaController(entity,seats,seat,models);}
    @Override public InteractionResult useOnBlock(UseOnContext context,ImmutableBlockState state){return useWithoutItem(context,state);}
    @Override public ImmutableBlockState updateStateForPlacement(BlockPlaceContext context,ImmutableBlockState state){return connections.updateStateForPlacement(context,super.updateStateForPlacement(context,state));}
    @Override public Object updateShape(Object block,Object[] args){return connections.update(args,super.updateShape(block,args));}
    @Override public void onPlace(Object block,Object[] args){connections.onPlace(block,args);}
    @Override public void affectNeighborsAfterRemoval(Object block,Object[] args){connections.affectNeighborsAfterRemoval(block,args);}
}
