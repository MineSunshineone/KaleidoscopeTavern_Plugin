package ict.minesunshineone.tavern.effect;

import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.momirealms.craftengine.bukkit.api.BukkitAdaptor;
import net.momirealms.craftengine.proxy.bukkit.craftbukkit.entity.CraftEntityProxy;
import java.lang.reflect.*;
import org.bukkit.entity.Player;

/** Bind once; client-controlled entities do not expose their client velocity through server getDeltaMovement. */
final class MovementNative {
    private static final Method POWER=method(LivingEntity.class,"getJumpPower");
    private static final Field MOVED=field(ServerGamePacketListenerImpl.class,"receivedMovementThisTick");
    private MovementNative() { }
    static void validate() { if(POWER.getReturnType()!=float.class || MOVED.getType()!=boolean.class) throw new IllegalStateException("Unsupported client movement bindings"); }
    static boolean moved(Player player) {
        try { return MOVED.getBoolean(((ServerPlayer)CraftEntityProxy.INSTANCE.getEntity(player)).connection); }
        catch(ReflectiveOperationException error) { throw new IllegalStateException(error); }
    }
    static MovementRules.Motion known(Player player) {
        Vec3 vector=((ServerPlayer)CraftEntityProxy.INSTANCE.getEntity(player)).getKnownMovement();
        return new MovementRules.Motion(vector.x,vector.y,vector.z);
    }
    static float power(Player player) {
        try { return ((Number)POWER.invoke(CraftEntityProxy.INSTANCE.getEntity(player))).floatValue(); }
        catch(ReflectiveOperationException error) { throw new IllegalStateException(error); }
    }
    static void boat(Player player,int id,MovementRules.Motion velocity) {
        BukkitAdaptor.adapt(player).sendPacket(new ClientboundSetEntityMotionPacket(id,new Vec3(velocity.x(),velocity.y(),velocity.z())),false);
    }
    private static Method method(Class<?> owner,String name) { try { var method=owner.getDeclaredMethod(name); method.setAccessible(true); return method; } catch(ReflectiveOperationException error) { throw new IllegalStateException(error); } }
    private static Field field(Class<?> owner,String name) { try { var field=owner.getDeclaredField(name); field.setAccessible(true); return field; } catch(ReflectiveOperationException error) { throw new IllegalStateException(error); } }
}
