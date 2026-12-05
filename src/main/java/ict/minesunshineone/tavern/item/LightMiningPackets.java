package ict.minesunshineone.tavern.item;

import java.lang.invoke.*;
import java.lang.reflect.*;
import java.util.*;
import java.util.function.Consumer;
import io.netty.buffer.ByteBuf;
import it.unimi.dsi.fastutil.ints.IntList;
import net.momirealms.craftengine.bukkit.api.BukkitAdaptor;
import net.momirealms.craftengine.core.world.BlockPos;
import net.momirealms.craftengine.core.entity.furniture.Furniture;
import net.momirealms.craftengine.core.util.FriendlyByteBuf;
import org.bukkit.Location;

/** Native packets and unframed buffer views; no world/entity state is read on a channel thread. */
final class LightMiningPackets {
    enum Raw { PASS,REPLACE,APPEND,RESTORE,LEAVE,REMOVED,HIDE }
    private final int rawBlock,rawSection,rawChunk,rawForget,rawSpawn,rawRemove,rawRespawn,rawConfiguration;
    final Class<?> block,section,spawn,removed,respawn,configuration,chunkData,forgotten;
    private final Class<?> bundle;
    private final Object delimiter;
    private final MethodHandle bundleParts,chunkX,chunkZ,forgottenPos,forgottenX,forgottenZ;
    private final MethodHandle blockPos,blockState,spawnId,removedIds,sectionPos,positions,states,sectionKey;
    private final Constructor<?> update,light,chunk;
    private final Method lightEngine;
    LightMiningPackets(){
        try{
            var ids=clientIds();rawBlock=id(ids,"block_update");rawSection=id(ids,"section_blocks_update");rawChunk=id(ids,"level_chunk_with_light");rawForget=id(ids,"forget_level_chunk");rawSpawn=id(ids,"add_entity");rawRemove=id(ids,"remove_entities");rawRespawn=id(ids,"respawn");rawConfiguration=id(ids,"start_configuration");
            block=type("ClientboundBlockUpdatePacket");section=type("ClientboundSectionBlocksUpdatePacket");spawn=type("ClientboundAddEntityPacket");removed=type("ClientboundRemoveEntitiesPacket");respawn=type("ClientboundRespawnPacket");configuration=type("ClientboundStartConfigurationPacket");var lookup=MethodHandles.lookup();
            bundle=Class.forName("net.minecraft.network.protocol.BundlePacket");bundleParts=lookup.unreflect(bundle.getMethod("subPackets")).asType(MethodType.methodType(Object.class,Object.class));
            delimiter=bundleDelimiter();
            chunkData=type("ClientboundLevelChunkWithLightPacket");forgotten=type("ClientboundForgetLevelChunkPacket");chunkX=lookup.unreflect(chunkData.getMethod("x")).asType(MethodType.methodType(int.class,Object.class));chunkZ=lookup.unreflect(chunkData.getMethod("z")).asType(MethodType.methodType(int.class,Object.class));forgottenPos=lookup.unreflect(forgotten.getMethod("pos")).asType(MethodType.methodType(Object.class,Object.class));
            var pos=Class.forName("net.minecraft.core.BlockPos");var state=Class.forName("net.minecraft.world.level.block.state.BlockState");
            update=block.getConstructor(pos,state);blockPos=lookup.unreflect(block.getMethod("getPos")).asType(MethodType.methodType(Object.class,Object.class));blockState=lookup.unreflect(block.getMethod("getBlockState")).asType(MethodType.methodType(Object.class,Object.class));
            spawnId=lookup.unreflect(spawn.getMethod("getId")).asType(MethodType.methodType(int.class,Object.class));removedIds=lookup.unreflect(removed.getMethod("entityIds")).asType(MethodType.methodType(Object.class,Object.class));
            sectionPos=getter(lookup,section,"sectionPos");positions=getter(lookup,section,"positions");states=getter(lookup,section,"states");sectionKey=lookup.unreflect(Class.forName("net.minecraft.core.SectionPos").getMethod("asLong")).asType(MethodType.methodType(long.class,Object.class));
            var chunkPos=Class.forName("net.minecraft.world.level.ChunkPos");chunk=chunkPos.getConstructor(int.class,int.class);forgottenX=lookup.unreflect(chunkPos.getMethod("x")).asType(MethodType.methodType(int.class,Object.class));forgottenZ=lookup.unreflect(chunkPos.getMethod("z")).asType(MethodType.methodType(int.class,Object.class));light=type("ClientboundLightUpdatePacket").getConstructor(chunkPos,Class.forName("net.minecraft.world.level.lighting.LevelLightEngine"),BitSet.class,BitSet.class);lightEngine=Class.forName("net.minecraft.world.level.Level").getMethod("getLightEngine");
        }catch(ReflectiveOperationException error){throw new IllegalStateException("Native lamp mining packet API changed",error);}
    }
    private static Class<?> type(String name)throws ClassNotFoundException{return Class.forName("net.minecraft.network.protocol.game."+name);}
    private static int id(Map<String,Integer> ids,String name){var result=ids.get("minecraft:"+name);if(result==null)throw new IllegalStateException("Missing native play packet "+name);return result;}
    private static Object bundleDelimiter()throws ReflectiveOperationException{
        Object template=Class.forName("net.minecraft.network.protocol.game.GameProtocols").getField("CLIENTBOUND_TEMPLATE").get(null);var access=Class.forName("net.minecraft.core.RegistryAccess");
        Object decorator=Class.forName("net.minecraft.network.RegistryFriendlyByteBuf").getMethod("decorator",access).invoke(null,access.getField("EMPTY").get(null));
        Object protocol=Class.forName("net.minecraft.network.protocol.SimpleUnboundProtocol").getMethod("bind",java.util.function.Function.class).invoke(template,decorator),bundler=Class.forName("net.minecraft.network.ProtocolInfo").getMethod("bundlerInfo").invoke(protocol);
        Object empty=Class.forName("net.minecraft.network.protocol.game.ClientboundBundlePacket").getConstructor(Iterable.class).newInstance(List.of());var output=new ArrayList<Object>();
        Class.forName("net.minecraft.network.protocol.BundlerInfo").getMethod("unbundlePacket",Class.forName("net.minecraft.network.protocol.Packet"),Consumer.class).invoke(bundler,empty,(Consumer<Object>)output::add);
        if(output.size()!=2||output.getFirst()!=output.getLast()||!Class.forName("net.minecraft.network.protocol.BundleDelimiterPacket").isInstance(output.getFirst()))throw new IllegalStateException("Cannot resolve canonical play bundle delimiter");return output.getFirst();
    }
    private static Map<String,Integer> clientIds()throws ReflectiveOperationException{
        var result=new HashMap<String,Integer>();Object protocol=Class.forName("net.minecraft.network.protocol.game.GameProtocols").getField("CLIENTBOUND_TEMPLATE").get(null);
        Object details=Class.forName("net.minecraft.network.ProtocolInfo$DetailsProvider").getMethod("details").invoke(protocol);var visitor=Class.forName("net.minecraft.network.ProtocolInfo$Details$PacketVisitor");var name=Class.forName("net.minecraft.network.protocol.PacketType").getMethod("id");
        Object sink=Proxy.newProxyInstance(visitor.getClassLoader(),new Class<?>[]{visitor},(proxy,method,args)->{if(!method.getName().equals("accept"))throw new IllegalStateException("Unexpected packet visitor callback "+method);result.put(name.invoke(args[0]).toString(),(Integer)args[1]);return null;});
        Class.forName("net.minecraft.network.ProtocolInfo$Details").getMethod("listPackets",visitor).invoke(details,sink);return Map.copyOf(result);
    }
    private static MethodHandle getter(MethodHandles.Lookup lookup,Class<?> type,String name)throws ReflectiveOperationException{var field=type.getDeclaredField(name);field.setAccessible(true);return lookup.unreflectGetter(field).asType(MethodType.methodType(Object.class,Object.class));}
    Object update(Object pos,Object state){try{return update.newInstance(pos,state);}catch(ReflectiveOperationException error){throw new IllegalStateException("Cannot create lamp client update",error);}}
    Object lighting(Location point){try{return light.newInstance(chunk.newInstance(point.getBlockX()>>4,point.getBlockZ()>>4),lightEngine.invoke(BukkitAdaptor.adapt(point.getWorld()).minecraftWorld()),null,null);}catch(ReflectiveOperationException error){throw new IllegalStateException("Cannot snapshot lamp lighting",error);}}
    Object position(Object packet){try{return (Object)blockPos.invokeExact(packet);}catch(Throwable error){throw failure(error);}}
    Object state(Object packet){try{return (Object)blockState.invokeExact(packet);}catch(Throwable error){throw failure(error);}}
    int spawnId(Object packet){try{return (int)spawnId.invokeExact(packet);}catch(Throwable error){throw failure(error);}}
    boolean removes(Object packet,int id){try{return ((IntList)(Object)removedIds.invokeExact(packet)).contains(id);}catch(Throwable error){throw failure(error);}}
    boolean sameChunk(Object packet,BlockPos point){try{
        if(chunkData.isInstance(packet))return (int)chunkX.invokeExact(packet)==point.x()>>4&&(int)chunkZ.invokeExact(packet)==point.z()>>4;
        if(forgotten.isInstance(packet)){Object at=forgottenPos.invokeExact(packet);return (int)forgottenX.invokeExact(at)==point.x()>>4&&(int)forgottenZ.invokeExact(at)==point.z()>>4;}return false;
    }catch(Throwable error){throw failure(error);}}
    void emit(Object packet,Consumer<Object> sink){if(bundle.isInstance(packet)){sink.accept(delimiter);flat(packet,sink);sink.accept(delimiter);}else sink.accept(packet);}
    private void flat(Object packet,Consumer<Object> sink){try{if(bundle.isInstance(packet))for(Object part:(Iterable<?>)(Object)bundleParts.invokeExact(packet))flat(part,sink);else sink.accept(packet);}catch(Throwable error){throw failure(error);}}
    // ByteBuf writes reach this handler before NMS/CE encoding; read a view and leave framing/remapping to the pipeline.
    Raw raw(ByteBuf packet,BlockPos point,int expected,Furniture furniture){
        if(!packet.isReadable())return Raw.PASS;var reader=new FriendlyByteBuf(packet.duplicate());int type=reader.readVarInt();
        if(type==rawRespawn||type==rawConfiguration)return Raw.LEAVE;
        if(type==rawBlock){var at=reader.readBlockPos();int state=reader.readVarInt();return point.equals(at)?state==expected?Raw.REPLACE:Raw.RESTORE:Raw.PASS;}
        if(type==rawSpawn)return furniture.hitboxByEntityId(reader.readVarInt())!=null?Raw.HIDE:Raw.PASS;
        if(type==rawRemove){int count=reader.readVarInt();if(count<0||count>reader.readableBytes())throw new IllegalArgumentException("Invalid entity removal count");for(int i=0;i<count;i++)if(reader.readVarInt()==furniture.metaDataEntityId)return Raw.REMOVED;return Raw.PASS;}
        if(type==rawChunk)return reader.readInt()==point.x()>>4&&reader.readInt()==point.z()>>4?Raw.RESTORE:Raw.PASS;
        if(type==rawForget)return reader.readLong()==((long)(point.x()>>4)&0xffffffffL|((long)(point.z()>>4)&0xffffffffL)<<32)?Raw.LEAVE:Raw.PASS;
        if(type==rawSection){
            if(reader.readLong()!=sectionAt(point))return Raw.PASS;
            int count=reader.readVarInt();if(count<0||count>reader.readableBytes())throw new IllegalArgumentException("Invalid section update count");int local=localAt(point);
            for(int i=0;i<count;i++){long entry=reader.readVarLong();if((entry&0xfff)==local)return entry>>>12==expected?Raw.APPEND:Raw.RESTORE;}
        }
        return Raw.PASS;
    }
    private static long sectionAt(BlockPos point){return ((long)(point.x()>>4)&0x3fffffL)<<42|((long)(point.z()>>4)&0x3fffffL)<<20|((long)(point.y()>>4)&0xfffffL);}
    private static int localAt(BlockPos point){return (point.x()&15)<<8|(point.z()&15)<<4|point.y()&15;}
    Object sectionState(Object packet,BlockPos point){
        try{
            long expected=sectionAt(point);
            Object section=sectionPos.invokeExact(packet);if((long)sectionKey.invokeExact(section)!=expected)return null;
            var at=(short[])(Object)positions.invokeExact(packet);var values=(Object[])(Object)states.invokeExact(packet);int local=localAt(point);
            for(int i=0;i<at.length;i++)if((at[i]&0xfff)==local)return values[i];return null;
        }catch(Throwable error){throw failure(error);}
    }
    private static RuntimeException failure(Throwable error){return error instanceof RuntimeException value?value:new IllegalStateException("Cannot inspect lamp mining packet",error);}
}
