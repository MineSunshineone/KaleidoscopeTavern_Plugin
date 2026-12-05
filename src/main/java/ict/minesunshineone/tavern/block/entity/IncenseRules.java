package ict.minesunshineone.tavern.block.entity;

import org.bukkit.util.BoundingBox;

public final class IncenseRules {
    public static final int INTERVAL=120,CURE_TICKS=60,RADIUS=32;
    public record Mode(boolean open,boolean powered){
        public Mode toggle(){return new Mode(!open,powered);}
        public Mode power(boolean signal){return powered==signal?this:new Mode(signal,signal);}
    }
    private IncenseRules(){ }
    public static boolean due(long time,long previous){return time!=previous&&time%INTERVAL==0;}
    public static BoundingBox area(int x,int y,int z){return new BoundingBox(x-RADIUS,y-RADIUS,z-RADIUS,x+RADIUS+1d,y+RADIUS+1d,z+RADIUS+1d);}
}
