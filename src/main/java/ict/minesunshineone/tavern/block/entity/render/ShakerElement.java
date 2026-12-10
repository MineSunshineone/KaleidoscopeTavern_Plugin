package ict.minesunshineone.tavern.block.entity.render;

import net.kaleidoscope.lib.block.ItemDisplaySlots;
import net.kaleidoscope.lib.plugin.AddonPlugin;
import net.momirealms.craftengine.core.item.Item;
import net.momirealms.craftengine.core.util.Key;
import net.momirealms.craftengine.core.world.BlockPos;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import java.util.List;

public final class ShakerElement {
    private static final Key BODY=Key.of("show:kaleidoscope_tavern/shaker/body"),LID=Key.of("show:kaleidoscope_tavern/shaker/lid");
    public final ItemDisplaySlots display;
    private final AddonPlugin plugin;
    private Item body,lid;
    private long generation=Long.MIN_VALUE;
    private float renderedAge=Float.NaN;
    public ShakerElement(AddonPlugin plugin,BlockPos pos){this.plugin=plugin;display=new ItemDisplaySlots(plugin,pos,2,1);}
    public void reset(){renderedAge=Float.NaN;generation=Long.MIN_VALUE;}
    public boolean isIdleUpToDate(){return renderedAge==ShakerPose.DURATION&&generation==plugin.contentGeneration()&&body!=null&&lid!=null;}
    public void render(float age){
        age=age<0||age>=ShakerPose.DURATION?ShakerPose.DURATION:age;
        if(generation!=plugin.contentGeneration()||body==null||lid==null){body=Item.byId(BODY);lid=Item.byId(LID);generation=plugin.contentGeneration();renderedAge=Float.NaN;}
        if(body==null||lid==null)return;if(age==renderedAge)return;
        var pose=ShakerPose.at(age);var yaw=new Quaternionf().rotateY(pose.bodyYaw());
        display.publish(List.of(new ItemDisplaySlots.Draw(new ItemDisplaySlots.Appearance(body,new Vector3f(1),yaw,(byte)0,-1),new Vector3f(0,ShakerPose.ROOT_Y,0)),
            new ItemDisplaySlots.Draw(new ItemDisplaySlots.Appearance(lid,new Vector3f(1),new Quaternionf(yaw).rotateX(pose.lidPitch()),(byte)0,-1),new Vector3f(0,ShakerPose.LID_Y+pose.lidRise(),0))));renderedAge=age;
    }
}
