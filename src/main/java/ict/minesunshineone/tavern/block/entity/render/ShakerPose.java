package ict.minesunshineone.tavern.block.entity.render;

/** Source PUT animation in world axes; the model renderer flips source Y and Z. */
public record ShakerPose(float bodyYaw,float lidPitch,float lidRise) {
    public static final float ROOT_Y=(24-19.25f)/16-.5f,LID_Y=(24-19.25f+7.4167f)/16-.5f;
    public static final float DURATION=7.5f;
    private static final float[] ROOT_TIMES={0,.0833f,.1667f},ROOT_YAW={0,-4.5f,0};
    private static final float[] LID_TIMES={0,.0833f,.2083f,.2917f,.375f},LID_PITCH={0,-15,7.5f,-7.5f,0},LID_RISE={0,2,1.5f,.5f,0};
    public static ShakerPose at(float ticks){
        if(!Float.isFinite(ticks))throw new IllegalArgumentException("Invalid shaker animation age");
        if(ticks<=0||ticks>=DURATION)return new ShakerPose(0,0,0);
        float seconds=ticks/20;
        return new ShakerPose((float)Math.toRadians(-sample(seconds,ROOT_TIMES,ROOT_YAW)),(float)Math.toRadians(sample(seconds,LID_TIMES,LID_PITCH)),sample(seconds,LID_TIMES,LID_RISE)/16);
    }
    private static float sample(float time,float[] times,float[] values){
        int left=0;while(left<times.length-1&&time>times[left+1])left++;int right=Math.min(left+1,times.length-1);
        if(left==right)return values[left];float t=Math.clamp((time-times[left])/(times[right]-times[left]),0,1),a=values[Math.max(0,left-1)],b=values[left],c=values[right],d=values[Math.min(values.length-1,right+1)];
        return .5f*(2*b+(c-a)*t+(2*a-5*b+4*c-d)*t*t+(3*b-a-3*c+d)*t*t*t);
    }
}
