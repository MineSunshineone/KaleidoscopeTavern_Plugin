package ict.minesunshineone.tavern.block.entity;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.phys.Vec3;
import org.bukkit.Bukkit;
import org.bukkit.craftbukkit.entity.CraftPlayer;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.CreatureSpawnEvent;

/** Keeps the native seat exit separate from the visual passenger attachment. */
public final class WetSofaSeat extends Display.ItemDisplay {
    private static final double NATIVE_EXIT = .5125 + .1;
    private static final int[][] OFFSETS = {{0,0},{1,0},{-1,0},{0,1},{0,-1}};
    private final double floorY;

    private WetSofaSeat(ServerLevel level,double floorY) {
        super(EntityTypes.ITEM_DISPLAY,level);
        this.floorY=floorY;
    }

    static Entity mount(Player player,double x,int y,double z,float yaw,double seatedFeetY) {
        var rider=((CraftPlayer)player).getHandle();
        if(!(rider.level() instanceof ServerLevel level)||rider.isPassenger())return null;
        var seat=new WetSofaSeat(level,y);
        seat.snapTo(x,y+seatedFeetY+.6,z,yaw,0);
        var entity=seat.getBukkitEntity();
        entity.setPersistent(false);
        // Do not tag it as a generic CE seat: CE would remove the vehicle and choose its own lower fallback.
        if(!level.addFreshEntity(seat,CreatureSpawnEvent.SpawnReason.CUSTOM))return null;
        if(entity.addPassenger(player))return entity;
        seat.discard();return null;
    }

    @Override public Vec3 getDismountLocationForPassenger(LivingEntity rider) {
        var preferred=new Vec3(getX(),floorY+NATIVE_EXIT,getZ());
        // Prefer the old SitEntity bounding-box top. If obstructed, look only level with it or higher.
        for(double rise:new double[]{0,.5,1})for(int[] offset:OFFSETS){
            var target=preferred.add(offset[0],rise,offset[1]);
            var box=rider.getDimensions(Pose.STANDING).makeBoundingBox(target);
            if(!ownedAndLoaded(box.minX,box.minZ,target.y)||!ownedAndLoaded(box.minX,box.maxZ,target.y)||
               !ownedAndLoaded(box.maxX,box.minZ,target.y)||!ownedAndLoaded(box.maxX,box.maxZ,target.y))continue;
            if(level().noCollision(rider,box))return target;
        }
        return preferred;
    }

    private boolean ownedAndLoaded(double x,double z,double y) {
        var at=BlockPos.containing(x,y,z);
        return Bukkit.isOwnedByCurrentRegion(getBukkitEntity().getWorld(),at.getX()>>4,at.getZ()>>4)&&level().hasChunkAt(at);
    }

    @Override public void tick() {
        super.tick();
        // A normal dismount needs the still-live entity to supply its native exit before we discard it.
        if(tickCount>1&&getPassengers().isEmpty())discard();
    }

    public static void beforeRemove(Entity entity) {
        if(entity instanceof org.bukkit.craftbukkit.entity.CraftEntity craft&&craft.getHandle() instanceof WetSofaSeat)
            entity.eject();
    }
}
