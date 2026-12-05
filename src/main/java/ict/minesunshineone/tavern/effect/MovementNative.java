package ict.minesunshineone.tavern.effect;

import net.momirealms.craftengine.bukkit.api.BukkitAdaptor;
import net.momirealms.craftengine.proxy.bukkit.craftbukkit.entity.CraftEntityProxy;
import net.momirealms.craftengine.proxy.minecraft.world.phys.Vec3Proxy;
import java.lang.reflect.*;
import org.bukkit.entity.Player;

/** Bind once; client-controlled entities do not expose their client velocity through server getDeltaMovement. */
final class MovementNative {
    private static final Class<?> SERVER_PLAYER=type("net.minecraft.server.level.ServerPlayer"), LIVING=type("net.minecraft.world.entity.LivingEntity");
    private static final Method KNOWN=method(SERVER_PLAYER,"getKnownMovement"), POWER=method(LIVING,"getJumpPower");
    private static final Field CONNECTION=field(SERVER_PLAYER,"connection"), MOVED=field(type("net.minecraft.server.network.ServerGamePacketListenerImpl"),"receivedMovementThisTick");
    private static final Constructor<?> MOTION=constructor(type("net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket"),int.class,Vec3Proxy.CLASS);
    private MovementNative() { }
    static void validate() { if(POWER.getReturnType()!=float.class || MOVED.getType()!=boolean.class) throw new IllegalStateException("Unsupported client movement bindings"); }
    static boolean moved(Player player) {
        try { return MOVED.getBoolean(CONNECTION.get(CraftEntityProxy.INSTANCE.getEntity(player))); }
        catch(ReflectiveOperationException error) { throw new IllegalStateException(error); }
    }
    static MovementRules.Motion known(Player player) {
        Object vector=call(KNOWN,CraftEntityProxy.INSTANCE.getEntity(player));
        return new MovementRules.Motion(Vec3Proxy.INSTANCE.getX(vector),Vec3Proxy.INSTANCE.getY(vector),Vec3Proxy.INSTANCE.getZ(vector));
    }
    static float power(Player player) { return ((Number)call(POWER,CraftEntityProxy.INSTANCE.getEntity(player))).floatValue(); }
    static void boat(Player player,int id,MovementRules.Motion velocity) {
        try { BukkitAdaptor.adapt(player).sendPacket(MOTION.newInstance(id,Vec3Proxy.INSTANCE.newInstance(velocity.x(),velocity.y(),velocity.z())),false); }
        catch(ReflectiveOperationException error) { throw new IllegalStateException(error); }
    }
    private static Class<?> type(String name) { try { return Class.forName(name); } catch(ClassNotFoundException error) { throw new IllegalStateException(error); } }
    private static Method method(Class<?> owner,String name) { try { var method=owner.getDeclaredMethod(name); method.setAccessible(true); return method; } catch(ReflectiveOperationException error) { throw new IllegalStateException(error); } }
    private static Field field(Class<?> owner,String name) { try { var field=owner.getDeclaredField(name); field.setAccessible(true); return field; } catch(ReflectiveOperationException error) { throw new IllegalStateException(error); } }
    private static Constructor<?> constructor(Class<?> owner,Class<?>... args) { try { return owner.getConstructor(args); } catch(ReflectiveOperationException error) { throw new IllegalStateException(error); } }
    private static Object call(Method method,Object target) { try { return method.invoke(target); } catch(ReflectiveOperationException error) { throw new IllegalStateException(error); } }
}
