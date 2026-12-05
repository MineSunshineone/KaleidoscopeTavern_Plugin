package ict.minesunshineone.tavern.block.entity;

import ict.minesunshineone.kaleidoscope.effect.EffectEntities;
import ict.minesunshineone.tavern.plugin.KaleidoscopeTavernPlugin;
import net.momirealms.craftengine.core.block.ImmutableBlockState;
import net.momirealms.craftengine.core.block.entity.*;
import net.momirealms.craftengine.core.block.entity.tick.BlockEntityTicker;
import net.momirealms.craftengine.core.plugin.CraftEngine;
import net.momirealms.craftengine.core.world.CEWorld;
import org.bukkit.*;
import org.bukkit.damage.*;
import org.bukkit.entity.*;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicBoolean;

/** Open blocks pulse on source world time; cross-region targets use the existing owned entity visitor. */
public final class IncenseController extends BlockEntityController {
    private static final class Native {
        static final Class<?> LIVING=type();
        static final Tag<EntityType> UNDEAD=Objects.requireNonNull(Bukkit.getTag(Tag.REGISTRY_ENTITY_TYPES,NamespacedKey.minecraft("undead"),EntityType.class),"Missing vanilla undead tag");
        private static Class<?> type(){try{return Class.forName("net.minecraft.world.entity.LivingEntity");}catch(ClassNotFoundException error){throw new ExceptionInInitializerError(error);}}
    }
    private final KaleidoscopeTavernPlugin plugin;
    private final IncenseParticles particles;
    private final Particle large;
    private final double offset,range;
    private final AtomicBoolean querying=new AtomicBoolean(),reported=new AtomicBoolean();
    private volatile boolean loaded,open;
    private volatile long revision;
    private long previous=Long.MIN_VALUE;
    public IncenseController(BlockEntity entity,KaleidoscopeTavernPlugin plugin,IncenseParticles particles,Particle large,double offset,double range){super(entity);this.plugin=plugin;this.particles=particles;this.large=large;this.offset=offset;this.range=range;}
    public static void validate(){Objects.requireNonNull(Native.LIVING);Objects.requireNonNull(Native.UNDEAD);}
    private World world(){return (World)blockEntity.world.world().platformWorld();}
    private boolean owned(){return loaded&&particles.active()&&blockEntity.world!=null&&blockEntity.isValid()&&!CraftEngine.instance().isReloading()&&Bukkit.isOwnedByCurrentRegion(world(),blockEntity.pos.x()>>4,blockEntity.pos.z()>>4)&&blockEntity.world.getBlockEntityAtIfLoaded(blockEntity.pos,false)==blockEntity;}
    private boolean live(long version,long generation,long activation){return loaded&&open&&revision==version&&particles.active()&&plugin.contentGeneration()==generation&&plugin.activation()==activation&&!CraftEngine.instance().isReloading();}
    private void publish(ImmutableBlockState state){open=state.get(state.<Boolean>getProperty("open"));revision++;if(loaded&&blockEntity.world!=null)particles.update(blockEntity.world.world().uuid(),blockEntity.pos,this,open,large,offset,range);}
    @Override public void onLoad(){loaded=true;publish(blockEntity.blockState);}
    @Override public void preBlockStateChange(ImmutableBlockState state){publish(state);}
    @Override public void onUnload(){loaded=false;revision++;if(blockEntity.world!=null)particles.remove(blockEntity.world.world().uuid(),blockEntity.pos,this);}
    @Override public void onRemove(){onUnload();}
    @Override public <C extends BlockEntityController> BlockEntityTicker<C> createBlockEntityTicker(CEWorld world,ImmutableBlockState state){return state.get(state.<Boolean>getProperty("open"))?createTickerHelper((BlockEntityTicker<IncenseController>)(level,pos,block,value)->value.tick()):null;}
    private void tick(){
        if(!owned()||!open)return;long time=world().getGameTime();if(!IncenseRules.due(time,previous)||!querying.compareAndSet(false,true))return;previous=time;
        long version=revision,generation=plugin.contentGeneration(),activation=plugin.activation();World world=world();var pos=blockEntity.pos;var area=IncenseRules.area(pos.x(),pos.y(),pos.z());
        try{
            var magic=DamageSource.builder(DamageType.MAGIC).build();
            EffectEntities.visit(plugin,new Location(world,pos.x()+.5,pos.y()+.5,pos.z()+.5),area,Native.LIVING,LivingEntity.class,()->live(version,generation,activation),target->{
                if(target.isDead()||!Native.UNDEAD.isTagged(target.getType()))return;
                target.damage(1,magic);
                if(live(version,generation,activation)&&Bukkit.isOwnedByCurrentRegion(target)&&target.isValid()&&!target.isDead()&&target.getWorld()==world&&area.overlaps(target.getBoundingBox())&&target instanceof ZombieVillager zombie&&zombie.getHealth()<=1)zombie.setConversionTime(IncenseRules.CURE_TICKS);
            }).whenComplete((ignored,error)->{querying.set(false);if(error!=null)report(error);});
        }catch(RuntimeException|LinkageError error){querying.set(false);report(error);}
    }
    private void report(Throwable error){if(particles.active()&&reported.compareAndSet(false,true))plugin.getLogger().log(java.util.logging.Level.SEVERE,"Incense undead pulse failed",error);}
}
