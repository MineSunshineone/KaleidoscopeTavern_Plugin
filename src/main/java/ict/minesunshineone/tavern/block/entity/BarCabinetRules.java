package ict.minesunshineone.tavern.block.entity;

import net.momirealms.craftengine.core.util.Direction;

public final class BarCabinetRules {
    public record Layout(float x,float y,float z,float yaw,float scale) { }
    private BarCabinetRules() { }
    public static boolean left(Direction facing,double x,double z) {
        return switch(facing){case NORTH->x>.5;case SOUTH->x<.5;case EAST->z<.5;case WEST->z>.5;default->false;};
    }
    public static int target(boolean insert,boolean clickedLeft,boolean leftFilled,boolean rightFilled,boolean wide,boolean irregular) {
        if(insert) {
            if(wide)return -1;
            if(irregular)return !leftFilled&&!rightFilled?0:-1;
            if(clickedLeft)return !leftFilled?0:!rightFilled?1:-1;
            return !rightFilled?1:!leftFilled?0:-1;
        }
        if(wide)return leftFilled?0:-1;
        if(clickedLeft)return leftFilled?0:rightFilled?1:-1;
        return rightFilled?1:leftFilled?0:-1;
    }
    public static boolean acceptsSlot(int slot,boolean irregular,boolean wide,boolean leftFilled,boolean rightFilled) {
        if(slot<0||slot>1||wide)return false;
        if(irregular)return slot==0&&!leftFilled&&!rightFilled;
        return slot==0?!leftFilled:!rightFilled;
    }
    public static int signal(boolean left,boolean right,boolean wide){return wide&&left?3:(left?1:0)+(right?1:0);}
    public static Layout layout(Direction facing,int slot,boolean wide) {
        if(slot<0||slot>1)throw new IllegalArgumentException("Cabinet slot must be 0 or 1");
        float x=wide?0:(facing==Direction.NORTH||facing==Direction.SOUTH?.25f:-.25f)*(slot==0?1:-1);
        float yaw=switch(facing){case NORTH->0;case SOUTH->(float)Math.PI;case EAST->-(float)Math.PI/2;case WEST->(float)Math.PI/2;default->throw new IllegalArgumentException("Cabinet facing must be horizontal");};
        return new Layout(facing==Direction.NORTH?x:facing==Direction.SOUTH?-x:0,.0125f,facing==Direction.EAST?x:facing==Direction.WEST?-x:0,yaw,.9f);
    }
    public static String connection(boolean left,boolean right){return left?(right?"middle":"right"):(right?"left":"single");}
    public static String neighbor(String current,boolean left,boolean connected) {
        return left?switch(current){case "single"->connected?"right":current;case "left"->connected?"middle":current;case "right"->connected?current:"single";case "middle"->connected?current:"left";default->throw new IllegalArgumentException(current);}
            :switch(current){case "single"->connected?"left":current;case "right"->connected?"middle":current;case "left"->connected?current:"single";case "middle"->connected?current:"right";default->throw new IllegalArgumentException(current);};
    }
}
