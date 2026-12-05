package ict.minesunshineone.tavern.block.entity.render;

import ict.minesunshineone.tavern.block.entity.BarCabinetRules;
import org.joml.Quaternionf;
import org.joml.Vector3f;

record CabinetDisplayPose(Vector3f offset,Vector3f scale,Quaternionf rotation,byte context,int brightness) {
    CabinetDisplayPose {
        offset=new Vector3f(offset);scale=new Vector3f(scale);rotation=new Quaternionf(rotation);
        if(!offset.isFinite()||!scale.isFinite()||!rotation.isFinite())throw new IllegalArgumentException("Non-finite cabinet display transform");
    }
    static CabinetDisplayPose identity(){return new CabinetDisplayPose(new Vector3f(),new Vector3f(1),new Quaternionf(),(byte)0,-1);}
    static CabinetDisplayPose placed(Vector3f position,Vector3f center,Vector3f translation,Vector3f scale,
                                     float pitch,float yaw,Quaternionf rotation,byte context,int blockLight,int skyLight) {
        var orientation=new Quaternionf().rotateY((float)Math.toRadians(-yaw)).rotateX((float)Math.toRadians(pitch));
        var offset=new Vector3f(position).sub(center).add(orientation.transform(new Vector3f(translation)));
        int light=blockLight>=0&&skyLight>=0?blockLight<<4|skyLight<<20:-1;
        return new CabinetDisplayPose(offset,scale,orientation.mul(new Quaternionf(rotation)),context,light);
    }
    CabinetDisplayPose in(BarCabinetRules.Layout cabinet) {
        var orientation=new Quaternionf().rotateY(cabinet.yaw());
        return new CabinetDisplayPose(orientation.transform(new Vector3f(offset).mul(cabinet.scale())).add(cabinet.x(),cabinet.y(),cabinet.z()),
                new Vector3f(scale).mul(cabinet.scale()),orientation.mul(new Quaternionf(rotation)),context,brightness);
    }
}
