package ict.minesunshineone.tavern.compat;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.*;
import java.util.*;
import org.yaml.snakeyaml.*;
import org.yaml.snakeyaml.nodes.*;
import static ict.minesunshineone.tavern.compat.ItemLabels.*;

/** 26.3's dirt tag no longer includes all source grape soils. */
public final class GrapeSoilMigration {
    private static final String NS="kaleidoscope_tavern:";
    private GrapeSoilMigration(){ }
    public static int apply(Path pack)throws IOException{
        Path root=pack.toRealPath(),logical=root.resolve("configuration/crop/crops.yml");if(!Files.exists(logical))return 0;
        Path file=logical.toRealPath();if(!file.startsWith(root))throw new IOException("Grape configuration points outside content pack");
        byte[] before=Files.readAllBytes(file);var yaml=yaml();Node tree=load(yaml,new String(before,StandardCharsets.UTF_8));
        if(!(tree instanceof MappingNode document)||!(child(document,"blocks") instanceof MappingNode blocks)
                ||!(child(blocks,NS+"trellis") instanceof MappingNode trellis)||!(child(trellis,"behavior") instanceof MappingNode behavior)
                ||!scalar(child(behavior,"type"),NS+"trellis")||!(child(behavior,"planting") instanceof SequenceNode planting))return 0;
        var rules=new ArrayList<>(planting.getValue());int changed=0;
        for(int i=0;i<rules.size();i++){
            if(!(rules.get(i) instanceof MappingNode rule)||!scalar(child(rule,"trellis"),NS+"grapevine_trellis")
                    ||!(child(rule,"ground_tags") instanceof SequenceNode tags)||tags.getValue().size()!=1||!scalar(tags.getValue().getFirst(),"minecraft:dirt")
                    ||!(child(rule,"ground_blocks") instanceof SequenceNode soils)||!soils.getValue().isEmpty())continue;
            var next=copy(rule);var replacement=new SequenceNode(tags.getTag(),List.of(new ScalarNode(Tag.STR,NS+"can_grow_grape",null,null,DumperOptions.ScalarStyle.PLAIN)),tags.getFlowStyle());
            replacement.setBlockComments(tags.getBlockComments());replacement.setInLineComments(tags.getInLineComments());replacement.setEndComments(tags.getEndComments());
            put(next,"ground_tags",replacement);rules.set(i,next);changed++;
        }
        if(changed==0)return 0;
        var nextPlanting=new SequenceNode(planting.getTag(),rules,planting.getFlowStyle());nextPlanting.setBlockComments(planting.getBlockComments());nextPlanting.setInLineComments(planting.getInLineComments());nextPlanting.setEndComments(planting.getEndComments());
        var nextBehavior=copy(behavior);put(nextBehavior,"planting",nextPlanting);var nextTrellis=copy(trellis);put(nextTrellis,"behavior",nextBehavior);
        var nextBlocks=copy(blocks);put(nextBlocks,NS+"trellis",nextTrellis);put(document,"blocks",nextBlocks);
        var output=new StringWriter();yaml.serialize(document,output);save(file,before,output.toString());return changed;
    }
    private static boolean scalar(Node node,String value){return node instanceof ScalarNode scalar&&scalar.getValue().equals(value);}
    private static void save(Path file,byte[] before,String value)throws IOException{
        String hash;try{hash=HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(before)).substring(0,16);}catch(NoSuchAlgorithmException error){throw new IllegalStateException(error);}
        Path backup=file.resolveSibling(file.getFileName()+".pre-grape-soil-"+hash+".bak");if(Files.exists(backup)){if(!Arrays.equals(Files.readAllBytes(backup),before))throw new IOException("Conflicting grape soil backup");}else Files.write(backup,before,StandardOpenOption.CREATE_NEW);
        Path temp=Files.createTempFile(file.getParent(),"grape-soil-",".tmp");try{Files.writeString(temp,value,StandardCharsets.UTF_8);if(!Arrays.equals(Files.readAllBytes(file),before))throw new IOException("Grape configuration changed during migration");try{Files.move(temp,file,StandardCopyOption.REPLACE_EXISTING,StandardCopyOption.ATOMIC_MOVE);}catch(AtomicMoveNotSupportedException unsupported){Files.move(temp,file,StandardCopyOption.REPLACE_EXISTING);}}finally{Files.deleteIfExists(temp);}
    }
}
