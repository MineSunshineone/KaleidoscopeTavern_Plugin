package ict.minesunshineone.tavern.block.entity;

import net.momirealms.craftengine.core.util.Direction;

public final class PendantLampRules {
    public record Box(double x,double y,double z,double maxX,double maxY,double maxZ) { }
    private PendantLampRules(){ }
    public static Box outline(Direction facing,boolean upper){return facing.axis()==Direction.Axis.X?new Box(5,upper?0:1,1,11,16,15):new Box(1,upper?0:1,5,15,16,11);}
}
