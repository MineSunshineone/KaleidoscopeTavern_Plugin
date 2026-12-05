package ict.minesunshineone.tavern.effect;

public final class ExperienceDrainRules {
    public static final double RADIUS=8,TOUCH_DISTANCE=1.5;
    public static final int INTERVAL=5;
    public record Pull(boolean touch,double x,double y,double z){ }
    private ExperienceDrainRules(){ }
    public static Pull pull(double px,double py,double pz,double ox,double oy,double oz){
        float dx=(float)(ox-px),dy=(float)(oy-py),dz=(float)(oz-pz);float distance=(float)Math.sqrt(dx*dx+dy*dy+dz*dz);
        double x=px-ox,y=py+.5-oy,z=pz-oz,length=Math.sqrt(x*x+y*y+z*z),speed=Math.min(.5+1d/distance,1.5);
        if(!Double.isFinite(length)||!Float.isFinite(distance))throw new IllegalArgumentException("Invalid XP attraction positions");
        if(length<1e-4)return new Pull(distance<TOUCH_DISTANCE,0,0,0);
        return new Pull(distance<TOUCH_DISTANCE,x/length*speed,y/length*speed,z/length*speed);
    }
}
