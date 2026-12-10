package ict.minesunshineone.tavern.item;

import java.lang.invoke.*;
import java.util.*;
import java.util.function.Consumer;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.SectionPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.protocol.*;
import net.minecraft.network.protocol.game.*;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.momirealms.craftengine.bukkit.api.BukkitAdaptor;
import net.momirealms.craftengine.core.world.BlockPos;
import net.momirealms.craftengine.core.entity.furniture.Furniture;
import net.momirealms.craftengine.core.util.FriendlyByteBuf;
import org.bukkit.Location;

/** Native packets and unframed buffer views; no world/entity state is read on a channel thread. */
final class LightMiningPackets {
    enum Raw { PASS,REPLACE,APPEND,RESTORE,LEAVE,REMOVED,HIDE }
    private final int rawBlock,rawSection,rawChunk,rawForget,rawSpawn,rawRemove,rawRespawn,rawConfiguration;
    final Class<?> block=ClientboundBlockUpdatePacket.class,section=ClientboundSectionBlocksUpdatePacket.class,spawn=ClientboundAddEntityPacket.class,removed=ClientboundRemoveEntitiesPacket.class,respawn=ClientboundRespawnPacket.class,configuration=ClientboundStartConfigurationPacket.class,chunkData=ClientboundLevelChunkWithLightPacket.class,forgotten=ClientboundForgetLevelChunkPacket.class;
    private final Packet<?> delimiter;
    private final MethodHandle sectionPos,positions,states;
    LightMiningPackets(){
        try{
            var ids=clientIds();rawBlock=id(ids,"block_update");rawSection=id(ids,"section_blocks_update");rawChunk=id(ids,"level_chunk_with_light");rawForget=id(ids,"forget_level_chunk");rawSpawn=id(ids,"add_entity");rawRemove=id(ids,"remove_entities");rawRespawn=id(ids,"respawn");rawConfiguration=id(ids,"start_configuration");
            delimiter=bundleDelimiter();
            var lookup=MethodHandles.lookup();
            sectionPos=getter(lookup,ClientboundSectionBlocksUpdatePacket.class,"sectionPos");
            positions=getter(lookup,ClientboundSectionBlocksUpdatePacket.class,"positions");
            states=getter(lookup,ClientboundSectionBlocksUpdatePacket.class,"states");
        }catch(ReflectiveOperationException error){throw new IllegalStateException("Native lamp mining packet API changed",error);}
    }
    private static int id(Map<String,Integer> ids,String name){var result=ids.get("minecraft:"+name);if(result==null)throw new IllegalStateException("Missing native play packet "+name);return result;}
    private static Packet<?> bundleDelimiter(){
        var protocol=GameProtocols.CLIENTBOUND_TEMPLATE.bind(RegistryFriendlyByteBuf.decorator(RegistryAccess.EMPTY));
        var output=new ArrayList<Packet<?>>();
        protocol.bundlerInfo().unbundlePacket(new ClientboundBundlePacket(List.of()),output::add);
        if(output.size()!=2||output.getFirst()!=output.getLast()||!(output.getFirst() instanceof BundleDelimiterPacket<?>))throw new IllegalStateException("Cannot resolve canonical play bundle delimiter");
        return output.getFirst();
    }
    private static Map<String,Integer> clientIds(){
        var result=new HashMap<String,Integer>();
        GameProtocols.CLIENTBOUND_TEMPLATE.details().listPackets((type,packetId)->result.put(type.id().toString(),packetId));
        return Map.copyOf(result);
    }
    private static MethodHandle getter(MethodHandles.Lookup lookup,Class<?> type,String name)throws ReflectiveOperationException{var field=type.getDeclaredField(name);field.setAccessible(true);return lookup.unreflectGetter(field).asType(MethodType.methodType(Object.class,Object.class));}
    Object update(Object pos,Object state){return new ClientboundBlockUpdatePacket((net.minecraft.core.BlockPos)pos,(BlockState)state);}
    Object lighting(Location point){return new ClientboundLightUpdatePacket(new ChunkPos(point.getBlockX()>>4,point.getBlockZ()>>4),((Level)BukkitAdaptor.adapt(point.getWorld()).minecraftWorld()).getLightEngine(),null,null);}
    Object position(Object packet){return ((ClientboundBlockUpdatePacket)packet).getPos();}
    Object state(Object packet){return ((ClientboundBlockUpdatePacket)packet).getBlockState();}
    int spawnId(Object packet){return ((ClientboundAddEntityPacket)packet).getId();}
    boolean removes(Object packet,int id){return ((ClientboundRemoveEntitiesPacket)packet).entityIds().contains(id);}
    boolean sameChunk(Object packet,BlockPos point){
        if(packet instanceof ClientboundLevelChunkWithLightPacket chunkPacket)return chunkPacket.x()==point.x()>>4&&chunkPacket.z()==point.z()>>4;
        if(packet instanceof ClientboundForgetLevelChunkPacket forgetPacket){ChunkPos at=forgetPacket.pos();return at.x()==point.x()>>4&&at.z()==point.z()>>4;}
        return false;
    }
    void emit(Object packet,Consumer<Object> sink){if(packet instanceof BundlePacket<?>){sink.accept(delimiter);flat(packet,sink);sink.accept(delimiter);}else sink.accept(packet);}
    private void flat(Object packet,Consumer<Object> sink){if(packet instanceof BundlePacket<?> bundled)for(Object part:bundled.subPackets())flat(part,sink);else sink.accept(packet);}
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
            SectionPos section=(SectionPos)sectionPos.invokeExact(packet);if(section.asLong()!=expected)return null;
            short[] at=(short[])(Object)positions.invokeExact(packet);BlockState[] values=(BlockState[])(Object)states.invokeExact(packet);int local=localAt(point);
            for(int i=0;i<at.length;i++)if((at[i]&0xfff)==local)return values[i];return null;
        }catch(Throwable error){throw failure(error);}
    }
    private static RuntimeException failure(Throwable error){return error instanceof RuntimeException value?value:new IllegalStateException("Cannot inspect lamp mining packet",error);}
}
