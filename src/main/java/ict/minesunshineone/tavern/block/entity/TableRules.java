package ict.minesunshineone.tavern.block.entity;

import net.momirealms.craftengine.core.util.Direction;

/** Source table rows lock their axis while connected; isolated tables can join either axis. */
public final class TableRules {
    public record State(Direction.Axis axis,int position) { }
    private TableRules(){ }
    public static boolean canCheck(State self,Direction.Axis axis){return axis!=Direction.Axis.Y&&(self.position==0||self.axis==axis);}
    public static State update(State self,Direction.Axis axis,State positive,State negative){
        if(!canCheck(self,axis))return self;
        boolean a=positive!=null&&(positive.axis==axis||positive.position==0),b=negative!=null&&(negative.axis==axis||negative.position==0);
        return a||b?new State(axis,a?(b?2:1):3):new State(self.axis,0);
    }
}
