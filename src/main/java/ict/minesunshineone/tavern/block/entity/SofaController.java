package ict.minesunshineone.tavern.block.entity;

import net.kaleidoscope.lib.block.ItemDisplaySlots;
import ict.minesunshineone.tavern.item.StoolSeats;
import net.momirealms.craftengine.core.block.ImmutableBlockState;
import net.momirealms.craftengine.core.block.entity.*;
import net.momirealms.craftengine.core.block.entity.render.element.BlockEntityElement;
import net.momirealms.craftengine.core.entity.seat.SeatConfig;
import net.momirealms.craftengine.core.item.Item;
import net.momirealms.craftengine.core.util.*;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import java.util.*;

/** One cached CE display per visible sofa; no ticker and no per-state waterlogged palette allocation. */
public final class SofaController extends StoolController {
    private final StoolSeats seats;
    private final Key models;
    private final ItemDisplaySlots display;
    private final Map<String,Item> cache=new HashMap<>();
    private long generation=Long.MIN_VALUE;
    private String shown;
    public SofaController(BlockEntity entity,StoolSeats seats,SeatConfig seat,Key models){super(entity,seats,seat,null);this.seats=seats;this.models=models;display=new ItemDisplaySlots(seats.plugin(),entity.pos,1,0);}
    private void rebuild(ImmutableBlockState state){
        if(generation!=seats.version()){cache.clear();shown=null;generation=seats.version();}
        Direction facing=state.get(state.<Direction>getProperty("facing"));String connection=state.get(state.<String>getProperty("connection")),frame=facing.name()+"/"+connection;
        if(frame.equals(shown))return;
        Item item=cache.computeIfAbsent(connection,value->Item.byId(Key.of(models.asString()+"/"+value)));
        if(item==null||item.isEmpty()){display.publish(Collections.singletonList(null));shown=null;return;}
        // ItemDisplayRenderer applies a built-in 180-degree Y rotation before rendering plain block models.
        float angle=-StoolBodyRules.facingYaw(facing);
        display.publish(List.of(new ItemDisplaySlots.Draw(new ItemDisplaySlots.Appearance(item,new Vector3f(1),new Quaternionf().rotateY((float)Math.toRadians(angle)),(byte)0,-1),new Vector3f())));shown=frame;
    }
    @Override public boolean hasElement(){return true;}
    @Override public void gatherElements(java.util.function.Consumer<BlockEntityElement> consumer){consumer.accept(display);}
    @Override public void onLoad(){super.onLoad();display.activate();rebuild(blockEntity.blockState);}
    @Override public void preBlockStateChange(ImmutableBlockState state){super.preBlockStateChange(state);rebuild(state);}
    @Override public void onUnload(){display.deactivate();super.onUnload();}
}
