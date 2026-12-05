package ict.minesunshineone.tavern.compat;

import ict.minesunshineone.tavern.item.LightMiningFunction;
import ict.minesunshineone.tavern.recipe.StringLightRules;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.*;
import java.util.*;
import org.yaml.snakeyaml.*;
import org.yaml.snakeyaml.nodes.*;
import static ict.minesunshineone.tavern.compat.ItemLabels.*;

/** Append the native handoff after operator hooks, without reconstructing empty state keys or aliases. */
public final class LightMiningMigration {
    private LightMiningMigration(){ }
    public static int apply(Path pack)throws IOException{
        Path root=pack.toRealPath(),logical=root.resolve("configuration/appliance/string_lights.yml");if(!Files.exists(logical))return 0;
        Path file=logical.toRealPath();if(!file.startsWith(root))throw new IOException("Lamp configuration points outside content pack");
        byte[] before=Files.readAllBytes(file);var yaml=yaml();Node tree=load(yaml,new String(before,StandardCharsets.UTF_8));
        if(!(tree instanceof MappingNode document)||!(child(document,"items") instanceof MappingNode original))throw new IOException("Missing lamp item mapping");
        var items=copy(original);int count=0;
        for(var entry:original.getValue()){
            if(!(entry.getKeyNode() instanceof ScalarNode key)||!StringLightRules.light(key.getValue())||!(entry.getValueNode() instanceof MappingNode item))continue;
            if(!(child(item,"behavior") instanceof MappingNode behavior)||!"kaleidoscope_tavern:string_lights".equals(text(child(behavior,"type")))||!(child(behavior,"furniture") instanceof MappingNode furniture))continue;
            Node old=child(furniture,"events");if(old!=null&&!(old instanceof SequenceNode))throw new IOException("Lamp furniture events must be a list: "+key.getValue());
            var events=old==null?new SequenceNode(Tag.SEQ,new ArrayList<>(),DumperOptions.FlowStyle.BLOCK):sequence((SequenceNode)old);boolean changed=false;
            for(String trigger:List.of("left_click","furniture_break")){
                boolean present=false;
                for(Node event:events.getValue())if(trigger.equals(text(child(event,"on")))||("craftengine:"+trigger).equals(text(child(event,"on")))){
                    if(child(event,"functions") instanceof SequenceNode functions)for(Node function:functions.getValue())if(LightMiningFunction.ID.equals(text(child(function,"type"))))present=true;
                }
                if(!present){events.getValue().add(load(yaml,"on: "+trigger+"\nfunctions:\n- type: "+LightMiningFunction.ID+"\n"));changed=true;}
            }
            if(changed){var nextFurniture=copy(furniture);put(nextFurniture,"events",events);var nextBehavior=copy(behavior);put(nextBehavior,"furniture",nextFurniture);var nextItem=copy(item);put(nextItem,"behavior",nextBehavior);put(items,key.getValue(),nextItem);count++;}
        }
        if(child(document,"blocks") instanceof MappingNode originalBlocks){
            var blocks=copy(originalBlocks);boolean blocksChanged=false;
            for(var entry:originalBlocks.getValue()){
                if(!(entry.getKeyNode() instanceof ScalarNode key)||!StringLightRules.light(key.getValue())||!(entry.getValueNode() instanceof MappingNode block)
                        ||!"kaleidoscope_tavern:string_lights".equals(text(child(child(block,"behavior"),"type")))||child(child(block,"settings"),"destroy_stages")!=null
                        ||!(child(block,"states") instanceof MappingNode states)||!(child(states,"variants") instanceof MappingNode originalVariants))continue;
                var variants=copy(originalVariants);boolean changed=false;
                for(var variant:originalVariants.getValue()){
                    if(!(variant.getKeyNode() instanceof ScalarNode state)||!(variant.getValueNode() instanceof MappingNode value))continue;
                    String facing=null;for(String part:state.getValue().split(","))if(part.startsWith("facing="))facing=part.substring(7);
                    if(!Set.of("north","east","south","west").contains(Objects.requireNonNullElse(facing,"")))continue;
                    Node old=child(value,"settings");if(old!=null&&!(old instanceof MappingNode))throw new IOException("Lamp variant settings must be a mapping: "+key.getValue());
                    var settings=old==null?new MappingNode(Tag.MAP,new ArrayList<>(),DumperOptions.FlowStyle.BLOCK):copy((MappingNode)old);if(child(settings,"destroy_stages")!=null)continue;
                    put(settings,"destroy_stages",load(yaml,"template: kaleidoscope_tavern:light_break/"+facing));var next=copy(value);put(next,"settings",settings);put(variants,state.getValue(),next);changed=true;
                }
                if(changed){var nextStates=copy(states);put(nextStates,"variants",variants);var nextBlock=copy(block);put(nextBlock,"states",nextStates);put(blocks,key.getValue(),nextBlock);blocksChanged=true;count++;}
            }
            if(blocksChanged)put(document,"blocks",blocks);
        }
        if(count==0)return 0;put(document,"items",items);var output=new StringWriter();yaml.serialize(document,output);save(file,before,output.toString());return count;
    }
    private static String text(Node node){return node instanceof ScalarNode scalar?scalar.getValue():null;}
    private static SequenceNode sequence(SequenceNode node){var copy=new SequenceNode(node.getTag(),new ArrayList<>(node.getValue()),node.getFlowStyle());copy.setBlockComments(node.getBlockComments());copy.setInLineComments(node.getInLineComments());copy.setEndComments(node.getEndComments());return copy;}
    private static void save(Path file,byte[] before,String value)throws IOException{
        String hash;try{hash=HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(before)).substring(0,16);}catch(NoSuchAlgorithmException error){throw new IllegalStateException(error);}
        Path backup=file.resolveSibling(file.getFileName()+".pre-light-mining-"+hash+".bak");if(Files.exists(backup)){if(!Arrays.equals(Files.readAllBytes(backup),before))throw new IOException("Conflicting lamp mining backup");}else Files.write(backup,before,StandardOpenOption.CREATE_NEW);
        Path temp=Files.createTempFile(file.getParent(),"light-mining-",".tmp");try{Files.writeString(temp,value,StandardCharsets.UTF_8);if(!Arrays.equals(Files.readAllBytes(file),before))throw new IOException("Lamp configuration changed during upgrade");try{Files.move(temp,file,StandardCopyOption.REPLACE_EXISTING,StandardCopyOption.ATOMIC_MOVE);}catch(AtomicMoveNotSupportedException unsupported){Files.move(temp,file,StandardCopyOption.REPLACE_EXISTING);}}finally{Files.deleteIfExists(temp);}
    }
}
