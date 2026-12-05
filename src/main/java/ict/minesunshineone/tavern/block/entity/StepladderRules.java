package ict.minesunshineone.tavern.block.entity;

import net.momirealms.craftengine.core.util.Direction;
import java.util.List;

/** The two source step boxes per half, including the open space behind the upper steps. */
public final class StepladderRules {
    public record Box(double x,double y,double z,double maxX,double maxY,double maxZ) { }
    private StepladderRules(){ }
    public static List<Box> boxes(Direction facing,boolean upper){
        if(upper)return switch(facing){
            case SOUTH->List.of(new Box(0,0,0,16,16,4),new Box(0,0,4,16,8,8));
            case EAST->List.of(new Box(0,0,0,4,16,16),new Box(4,0,0,8,8,16));
            case WEST->List.of(new Box(12,0,0,16,16,16),new Box(8,0,0,12,8,16));
            default->List.of(new Box(0,0,12,16,16,16),new Box(0,0,8,16,8,12));
        };
        return switch(facing){
            case SOUTH->List.of(new Box(0,0,0,16,16,12),new Box(0,0,12,16,8,16));
            case EAST->List.of(new Box(0,0,0,12,16,16),new Box(12,0,0,16,8,16));
            case WEST->List.of(new Box(4,0,0,16,16,16),new Box(0,0,0,4,8,16));
            default->List.of(new Box(0,0,4,16,16,16),new Box(0,0,0,16,8,4));
        };
    }
}
