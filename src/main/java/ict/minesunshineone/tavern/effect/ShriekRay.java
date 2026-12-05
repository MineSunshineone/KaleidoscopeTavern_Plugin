package ict.minesunshineone.tavern.effect;

import org.bukkit.util.Vector;

/** Source arithmetic retains native look vectors and float damage before widening to Bukkit types. */
record ShriekRay(double x,double y,double z,double dx,double dy,double dz,float damage) {
    static float damage(float health){return health*1.2f;}
    boolean hits(double tx,double ty,double tz,float height,float width){
        double cx=tx,cy=ty+height/2.0,cz=tz;double dot=(cx-x)*dx+(cy-y)*dy+(cz-z)*dz;if(dot<0||dot>32)return false;
        double px=x+dx*dot-cx,py=y+dy*dot-cy,pz=z+dz*dot-cz;return Math.sqrt(px*px+py*py+pz*pz)<=1+width/2.0;
    }
    Vector impulse(){double lengthSquared=dx*dx+dz*dz;if(lengthSquared<.001)return new Vector(0,.28,0);double length=Math.sqrt(lengthSquared);return new Vector(dx/length*.63,.28,dz/length*.63);}
}
