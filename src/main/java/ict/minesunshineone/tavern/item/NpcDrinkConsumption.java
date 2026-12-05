package ict.minesunshineone.tavern.item;

import ict.minesunshineone.kaleidoscope.item.NativeConsumptionBridge;
import ict.minesunshineone.kaleidoscope.util.Items;
import ict.minesunshineone.tavern.plugin.KaleidoscopeTavernPlugin;
import net.momirealms.craftengine.bukkit.api.BukkitAdaptor;
import net.momirealms.craftengine.bukkit.util.ItemStackUtils;
import net.momirealms.craftengine.libraries.bytebuddy.agent.ByteBuddyAgent;
import net.momirealms.craftengine.libraries.bytebuddy.agent.builder.*;
import net.momirealms.craftengine.libraries.bytebuddy.asm.Advice;
import net.momirealms.craftengine.libraries.bytebuddy.dynamic.DynamicType;
import net.momirealms.craftengine.libraries.bytebuddy.utility.JavaModule;
import net.momirealms.craftengine.libraries.bytebuddy.implementation.bytecode.assign.Assigner;
import org.bukkit.*;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;
import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.consumable.ItemUseAnimation;
import java.lang.instrument.Instrumentation;
import java.lang.reflect.Method;
import java.util.*;
import java.util.concurrent.atomic.*;
import java.util.function.*;
import java.util.logging.Level;
import static net.momirealms.craftengine.libraries.bytebuddy.matcher.ElementMatchers.*;

/** Source IHasContainer keeps NPC drinks; retain the existing native effects and shared finish bridge. */
public final class NpcDrinkConsumption implements AutoCloseable {
    private static final class Use {
        final LivingEntity actor;final Object stack,nativeActor,hand;final Location origin;final boolean nested;final AutoCloseable guard;
        boolean preserved,ended;ItemStack container;
        Use(LivingEntity actor,Object stack,Object nativeActor,Object hand,boolean nested,AutoCloseable guard){this.actor=actor;this.stack=stack;this.nativeActor=nativeActor;this.hand=hand;this.nested=nested;this.guard=guard;origin=actor.getLocation().clone();}
    }
    private final KaleidoscopeTavernPlugin plugin;private final long activation;
    private final ThreadLocal<Deque<Use>> uses=new ThreadLocal<>();private final Method getHand;private final Object main,off;
    private final BiFunction<LivingEntity,ItemStack,Function<Throwable,ItemStack>> begin=this::begin;
    private final BiPredicate<LivingEntity,ItemStack> preserve=this::preserve;
    private Instrumentation instrumentation;private ResettableClassFileTransformer transformer;private volatile boolean closed;
    public NpcDrinkConsumption(KaleidoscopeTavernPlugin plugin){
        this.plugin=plugin;activation=plugin.activation();
        try{Class<?> living=Class.forName("net.minecraft.world.entity.LivingEntity"),hand=Class.forName("net.minecraft.world.InteractionHand"),stack=Class.forName("net.minecraft.world.item.ItemStack");getHand=living.getMethod("getItemInHand",hand);main=hand.getField("MAIN_HAND").get(null);off=hand.getField("OFF_HAND").get(null);stack.getMethod("consume",int.class,living);stack.getMethod("finishUsingItem",Class.forName("net.minecraft.world.level.Level"),living);stack.getMethod("onUseTick",Class.forName("net.minecraft.world.level.Level"),living,int.class);Class.forName("org.bukkit.craftbukkit.inventory.CraftItemStack").getMethod("asBukkitMirror",stack);}
        catch(ReflectiveOperationException error){throw new IllegalStateException("Native NPC drink API unavailable",error);}
    }
    public BiFunction<LivingEntity,ItemStack,Function<Throwable,ItemStack>> begin(){return begin;}
    public BiPredicate<LivingEntity,ItemStack> preserve(){return preserve;}
    public static DynamicType.Builder<?> visitor(DynamicType.Builder<?> builder){return builder
        .visit(Advice.to(FinishAdvice.class).on(named("finishUsingItem").and(takesArguments(2))))
        .visit(Advice.to(PortionAdvice.class).on(named("consume").and(takesArguments(2)).and(takesArgument(0,int.class)).and(takesArgument(1,named("net.minecraft.world.entity.LivingEntity")))))
        .visit(Advice.to(ShakerListener.TickAdvice.class).on(named("onUseTick").and(takesArguments(3))));}
    public void install(){
        if(transformer!=null)throw new IllegalStateException("NPC drink bridge already installed");
        try{instrumentation=ByteBuddyAgent.getInstrumentation();}catch(IllegalStateException absent){instrumentation=ByteBuddyAgent.install();}
        var failure=new AtomicReference<Throwable>();var applied=new AtomicInteger();
        transformer=new AgentBuilder.Default().disableClassFormatChanges().with(AgentBuilder.RedefinitionStrategy.RETRANSFORMATION)
            .with(new AgentBuilder.Listener.Adapter(){@Override public void onError(String name,ClassLoader loader,JavaModule module,boolean loaded,Throwable error){failure.compareAndSet(null,error);}@Override public void onTransformation(net.momirealms.craftengine.libraries.bytebuddy.description.type.TypeDescription type,ClassLoader loader,JavaModule module,boolean loaded,DynamicType dynamic){if(type.getName().equals("net.minecraft.world.item.ItemStack"))applied.incrementAndGet();}})
            .type(named("net.minecraft.world.item.ItemStack")).transform((builder,type,loader,module,domain)->visitor(builder)).installOn(instrumentation);
        if(failure.get()!=null||applied.get()!=1){transformer.reset(instrumentation,AgentBuilder.RedefinitionStrategy.RETRANSFORMATION);transformer=null;throw new IllegalStateException("NPC drink advice not fully installed",failure.get());}
    }
    private Function<Throwable,ItemStack> begin(LivingEntity actor,ItemStack item){
        if(actor==null||item==null||closed||!plugin.isEnabled()||plugin.activation()!=activation||actor instanceof Player||!Bukkit.isOwnedByCurrentRegion(actor)||item.isEmpty())return null;
        var consumable=item.getData(DataComponentTypes.CONSUMABLE);String id=Items.id(item);
        if(consumable==null||consumable.animation()!=ItemUseAnimation.DRINK||!id.startsWith(plugin.namespace()+":")&&!DrinkData.isDrink(id))return null;
        Object stack=ItemStackUtils.unwrap(item),raw=BukkitAdaptor.adapt(actor).minecraftEntity(),hand=null;
        try{if(getHand.invoke(raw,main)==stack)hand=main;else if(getHand.invoke(raw,off)==stack)hand=off;}
        catch(ReflectiveOperationException error){throw new IllegalStateException("Cannot capture NPC drink hand",error);}
        Deque<Use> active=uses.get();if(active==null){active=new ArrayDeque<>();uses.set(active);}boolean nested=active.stream().anyMatch(use->use.actor==actor);
        Use use=new Use(actor,stack,raw,hand,nested,nested?NativeConsumptionBridge.nested(actor):null);active.push(use);return failure->end(use,failure);
    }
    private boolean preserve(LivingEntity actor,ItemStack item){
        if(actor==null||item==null)return false;Deque<Use> active=uses.get();Use use=active==null?null:active.peek();
        if(use==null||use.actor!=actor||use.stack!=ItemStackUtils.unwrap(item)||!Bukkit.isOwnedByCurrentRegion(actor))return false;
        // Only Consumable's own one-portion debit; standalone consume calls and CE gate functions keep their semantics.
        boolean portion=StackWalker.getInstance().walk(frames->{var iterator=frames.iterator();while(iterator.hasNext()){var frame=iterator.next();if(frame.getClassName().equals("net.minecraft.world.item.ItemStack")&&frame.getMethodName().equals("consume")){if(!iterator.hasNext())return false;var caller=iterator.next();return caller.getClassName().equals("net.minecraft.world.item.component.Consumable")&&caller.getMethodName().equals("onConsume");}}return false;});
        if(!portion)return false;var remainder=item.getData(DataComponentTypes.USE_REMAINDER);use.container=remainder==null?null:remainder.transformInto().clone();use.preserved=true;return true;
    }
    private ItemStack end(Use use,Throwable failure){
        if(use.ended)return null;use.ended=true;
        try{
            if(failure==null&&use.preserved&&!use.nested&&use.container!=null&&!use.container.isEmpty())drop(use.actor,use.origin,use.container);
            if(failure==null&&use.hand!=null&&Bukkit.isOwnedByCurrentRegion(use.actor)){Object current=getHand.invoke(use.nativeActor,use.hand);if(current!=use.stack)return ItemStackUtils.asCraftMirror(current).clone();}
        }catch(Exception error){plugin.getLogger().log(Level.WARNING,"NPC drink finished but its container/hand notification failed",error);if(failure!=null)failure.addSuppressed(error);}
        finally{Deque<Use> active=uses.get();if(active!=null){if(active.peek()==use)active.pop();else active.remove(use);if(active.isEmpty())uses.remove();}if(use.guard!=null)try{use.guard.close();}catch(Exception error){plugin.getLogger().log(Level.WARNING,"Cannot close nested NPC drink scope",error);}}
        return null;
    }
    private void drop(LivingEntity actor,Location fallback,ItemStack item){
        if(Bukkit.isOwnedByCurrentRegion(actor)){spawn(actor.getLocation(),item);return;}
        Plugin schedulerOwner=Bukkit.getPluginManager().getPlugin("CraftEngine");if(schedulerOwner==null||!schedulerOwner.isEnabled())return;
        var claimed=new AtomicBoolean();Runnable retired=()->Bukkit.getRegionScheduler().execute(schedulerOwner,fallback,()->{if(claimed.compareAndSet(false,true))spawn(fallback,item);});
        var task=actor.getScheduler().run(schedulerOwner,t->{if(claimed.compareAndSet(false,true))spawn(actor.getLocation(),item);},retired);if(task==null)retired.run();
    }
    private void spawn(Location location,ItemStack item){var world=location.getWorld();if(world!=null&&world.isChunkLoaded(location.getBlockX()>>4,location.getBlockZ()>>4)&&Bukkit.isOwnedByCurrentRegion(location))world.dropItem(location,item.clone());}
    @Override public void close(){if(closed)return;closed=true;if(transformer!=null&&!transformer.reset(instrumentation,AgentBuilder.RedefinitionStrategy.RETRANSFORMATION))throw new IllegalStateException("NPC drink advice reset rejected");}

    public static final class FinishAdvice {
        @Advice.OnMethodEnter
        @SuppressWarnings({"rawtypes","unchecked"})
        public static Function enter(@Advice.This Object stack,@Advice.Argument(1) Object nativeActor)throws ReflectiveOperationException{
            if(nativeActor==null)return null;Object value=Class.forName("net.minecraft.world.entity.Entity").getMethod("getBukkitEntity").invoke(nativeActor);if(!(value instanceof LivingEntity actor)||actor instanceof Player)return null;
            Plugin owner=Bukkit.getPluginManager().getPlugin("KaleidoscopeTavernPlugin");if(owner==null)return null;Object callback=owner.getClass().getMethod("ictNpcDrinkScope").invoke(owner);
            if(!(callback instanceof BiFunction begin))return null;ItemStack item=(ItemStack)Class.forName("org.bukkit.craftbukkit.inventory.CraftItemStack").getMethod("asBukkitMirror",Class.forName("net.minecraft.world.item.ItemStack")).invoke(null,stack);return (Function)begin.apply(actor,item);
        }
        @Advice.OnMethodExit(onThrowable=Throwable.class)
        @SuppressWarnings({"rawtypes","unchecked"})
        public static void exit(@Advice.Enter Function end,@Advice.Thrown Throwable failure,@Advice.Return(readOnly=false,typing=Assigner.Typing.DYNAMIC) Object result)throws ReflectiveOperationException{
            if(end==null)return;Object replacement=end.apply(failure);if(failure==null&&replacement instanceof ItemStack item)result=Class.forName("org.bukkit.craftbukkit.inventory.CraftItemStack").getMethod("asNMSCopy",ItemStack.class).invoke(null,item);
        }
    }
    public static final class PortionAdvice {
        @Advice.OnMethodEnter(skipOn=Advice.OnNonDefaultValue.class)
        @SuppressWarnings({"rawtypes","unchecked"})
        public static boolean enter(@Advice.This Object stack,@Advice.Argument(0) int count,@Advice.Argument(1) Object nativeActor)throws ReflectiveOperationException{
            if(count!=1||nativeActor==null)return false;Object value=Class.forName("net.minecraft.world.entity.Entity").getMethod("getBukkitEntity").invoke(nativeActor);if(!(value instanceof LivingEntity actor)||actor instanceof Player)return false;
            Plugin owner=Bukkit.getPluginManager().getPlugin("KaleidoscopeTavernPlugin");if(owner==null)return false;Object callback=owner.getClass().getMethod("ictPreserveNpcDrinkPortion").invoke(owner);if(!(callback instanceof BiPredicate predicate))return false;
            ItemStack item=(ItemStack)Class.forName("org.bukkit.craftbukkit.inventory.CraftItemStack").getMethod("asBukkitMirror",Class.forName("net.minecraft.world.item.ItemStack")).invoke(null,stack);return predicate.test(actor,item);
        }
    }
}
