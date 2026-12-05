package ict.minesunshineone.tavern.compat;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.*;
import java.util.*;
import java.util.zip.ZipInputStream;

/** Keep legacy furniture IDs/controllers while moving owned cabinets and stools to block placement. */
public final class BarCabinetMigration {
    private static final String FILE="configuration/furniture/decorations.yml";
    private static final Set<String> LAMP_MODELS=Set.of("bell_pendant_lamp","yellow_pendant_lamp","blue_pendant_lamp").stream().map(name->"resourcepack/assets/kaleidoscope_tavern/models/block/deco/"+name+"/bottom.json").collect(java.util.stream.Collectors.toUnmodifiableSet());
    private static final List<String> IDS=ids();
    private static List<String> ids() {
        var ids=new ArrayList<>(List.of("kaleidoscope_tavern:bar_cabinet","kaleidoscope_tavern:glass_bar_cabinet","kaleidoscope_tavern:cellar_cabinet","kaleidoscope_tavern:glassware_holder","kaleidoscope_tavern:holder","kaleidoscope_tavern:tilted_rack","kaleidoscope_tavern:circular_rack","kaleidoscope_tavern:bar_counter","kaleidoscope_tavern:stepladder","kaleidoscope_tavern:table"));
        for(String name:List.of("bell_pendant_lamp","yellow_pendant_lamp","blue_pendant_lamp"))ids.add("kaleidoscope_tavern:"+name);
        for(String kind:List.of("sakura","pine","ginkgo","spore","catnip","snow","butterfly","firefly"))ids.add("kaleidoscope_tavern:"+kind+"_incense");
        for(String color:List.of("white","orange","magenta","light_blue","yellow","lime","pink","gray","light_gray","cyan","purple","blue","brown","green","red","black"))for(String suffix:List.of("_bar_stool","_sofa"))ids.add("kaleidoscope_tavern:"+color+suffix);
        return List.copyOf(ids);
    }
    private BarCabinetMigration() { }
    public static int apply(Path pack,InputStream bundle) throws IOException {
        if(bundle==null)throw new IOException("Missing bundled cabinet definitions");
        String definitions=null;var models=new LinkedHashMap<String,byte[]>();
        try(var zip=new ZipInputStream(bundle)) {
            java.util.zip.ZipEntry entry;
            while((entry=zip.getNextEntry())!=null)if(entry.getName().equals(FILE)||LAMP_MODELS.contains(entry.getName())) {
                byte[] bytes=zip.readNBytes(8_388_609);if(bytes.length>8_388_608)throw new IOException("Oversized cabinet migration template");
                if(entry.getName().equals(FILE))definitions=new String(bytes,StandardCharsets.UTF_8);else models.put(entry.getName(),bytes);
            }
        }
        if(definitions==null)throw new IOException("Missing cabinet migration template in pack.zip");
        return apply(pack,definitions)+assets(pack,models);
    }
    static int assets(Path pack,Map<String,byte[]> models)throws IOException{
        Path root=pack.toRealPath();int changed=0;
        for(var entry:models.entrySet()){
            if(!LAMP_MODELS.contains(entry.getKey()))throw new IOException("Unexpected pendant asset template");
            Path logical=root.resolve(entry.getKey());if(!Files.exists(logical))continue;Path file=logical.toRealPath();if(!file.startsWith(root))throw new IOException("Pendant asset points outside pack");
            byte[] before=Files.readAllBytes(file),replacement=entry.getValue();String old=new String(before,StandardCharsets.UTF_8).replace("\r\n","\n"),source=new String(replacement,StandardCharsets.UTF_8).replace("\r\n","\n");
            if(old.equals(source)||!source.contains("\"minecraft:block/iron_chain\""))continue;
            if(!old.equals(source.replace("\"minecraft:block/iron_chain\"","\"block/chain\""))&&!old.equals(source.replace("\"minecraft:block/iron_chain\"","\"minecraft:block/chain\"")))continue;
            Path backup=root.resolve(".migration-backups/pendant/"+file.getParent().getFileName()+"-"+digest(before)+".json");Files.createDirectories(backup.getParent());
            if(Files.exists(backup)){if(!Arrays.equals(Files.readAllBytes(backup),before))throw new IOException("Conflicting pendant asset backup");}else Files.write(backup,before,StandardOpenOption.CREATE_NEW);
            Path temporary=Files.createTempFile(file.getParent(),"tavern-pendant-",".tmp");
            try{Files.write(temporary,replacement);if(!Arrays.equals(Files.readAllBytes(file),before))throw new IOException("Pendant asset changed during upgrade");try{Files.move(temporary,file,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);}catch(AtomicMoveNotSupportedException unavailable){Files.move(temporary,file,StandardCopyOption.REPLACE_EXISTING);}}finally{Files.deleteIfExists(temporary);}
            changed++;
        }
        return changed;
    }
    static int apply(Path pack,String template) throws IOException {
        Path root=pack.toRealPath(),logical=root.resolve(FILE).normalize();
        if(!logical.startsWith(root))throw new IOException("Cabinet path escapes content pack");
        if(!Files.exists(logical))return 0;
        Path file=logical.toRealPath();if(!file.startsWith(root))throw new IOException("Cabinet configuration points outside content pack");
        byte[] original=Files.readAllBytes(file);
        var current=load(new String(original,StandardCharsets.UTF_8));var defaults=load(template);
        boolean changed=false;int migrated=0;
        for(String id:IDS) {
            String item="items."+id;var old=current.getConfigurationSection(item+".behavior");if(old==null||current.contains(item+".behaviors"))continue;
            String kind=old.getString("type","");
            boolean legacy=type(kind,"furniture_item")&&old.getConfigurationSection("furniture")!=null;
            boolean nativeItem=type(kind,"block_item")&&id.equals(old.getString("block"));
            if(!legacy&&!nativeItem)continue;
            var defaultBlock=defaults.getConfigurationSection("blocks."+id);
            var defaultItem=defaults.getConfigurationSection(item+".behavior");
            var defaultFurniture=defaults.getConfigurationSection("furniture."+id);
            if(defaultBlock==null||defaultItem==null||defaultFurniture==null)throw new IOException("Incomplete native cabinet template: "+id);
            if(legacy) {
                var furniture=old.getConfigurationSection("furniture");
                boolean plain=id.endsWith("_bar_stool")||id.endsWith("_sofa")||id.endsWith("_pendant_lamp")||id.endsWith("_incense")||id.equals("kaleidoscope_tavern:bar_counter")||id.equals("kaleidoscope_tavern:stepladder")||id.equals("kaleidoscope_tavern:table")||id.equals("kaleidoscope_tavern:holder")||id.equals("kaleidoscope_tavern:circular_rack");
                if(plain?furniture.contains("behavior")||furniture.contains("behaviors"):!type(furniture.getString("behavior.type",""),"simple_storage_furniture"))continue;
                String target="furniture."+id;
                if(current.contains(target)&&!Objects.equals(value(current.get(target)),value(furniture)))throw new IOException("Conflicting legacy furniture definition: "+id);
                current.set(target,value(furniture));current.set(item+".behavior",value(defaultItem));changed=true;migrated++;
            } else if(!current.contains("furniture."+id)) {current.set("furniture."+id,value(defaultFurniture));changed=true;}
            String block="blocks."+id;
            if(!current.contains(block)){current.set(block,value(defaultBlock));changed=true;}
            else if(!defaultBlock.getString("behavior.type").equals(current.getString(block+".behavior.type")))throw new IOException("Conflicting cabinet block definition: "+id);
            if(id.endsWith("_sofa")&&!current.contains(block+".behavior.models")&&canonicalStaticSofa(current.getConfigurationSection(block),id,defaultBlock)){
                current.set(block+".behavior.models",defaultBlock.getString("behavior.models"));
                current.set(block+".states.appearances",value(defaultBlock.get("states.appearances")));
                current.set(block+".states.variants",value(defaultBlock.get("states.variants")));changed=true;migrated++;
            }
            if(id.endsWith("_incense")&&Set.of("none","clear").contains(current.getString(block+".settings.map_color",""))){current.set(block+".settings.map_color",0);changed=true;migrated++;}
            if(id.equals("kaleidoscope_tavern:table")||id.equals("kaleidoscope_tavern:stepladder")){
                var templates=defaultBlock.getConfigurationSection("states.appearances");
                for(String state:templates.getKeys(false)){
                    String target=block+".states.appearances."+state;
                    if(templates.contains(state+".state")&&"waterlogged_tintable_leaves".equals(current.getString(target+".auto_state"))&&Objects.equals(value(current.get(target+".model")),value(templates.get(state+".model")))){
                        current.set(target,value(templates.get(state)));changed=true;migrated++;
                    }
                }
            }
            if(id.endsWith("_pendant_lamp")){
                var templates=defaultBlock.getConfigurationSection("states.variants");
                for(String state:templates.getKeys(false)){
                    String target=block+".states.variants."+state+".settings";int level=templates.getInt(state+".settings.luminance");
                    if(Objects.equals(value(current.get(target)),Map.of("block_light",level))){current.set(target,value(templates.get(state+".settings")));changed=true;migrated++;}
                }
            }
            String profileId=defaultBlock.getString("behavior.item_profile");
            if(profileId!=null) {
                String profilePath="kaleidoscope_tavern:cabinet_items."+profileId;
                if(!current.contains(profilePath)){var profile=defaults.getConfigurationSection(profilePath);if(profile==null)throw new IOException("Missing base cabinet item profile");current.set(profilePath,value(profile));changed=true;}
            }
        }
        int paintings=migratePaintings(current,defaults);if(paintings>0){changed=true;migrated+=paintings;}
        if(migrateChalkboard(current,defaults)){changed=true;migrated++;}
        int textBoards=migrateTextBoards(current,defaults);if(textBoards>0){changed=true;migrated+=textBoards;}
        if(!changed)return 0;
        Path backup=file.resolveSibling(file.getFileName()+".pre-bar-cabinet-"+digest(original)+".bak");
        if(Files.exists(backup)){if(!Arrays.equals(Files.readAllBytes(backup),original))throw new IOException("Conflicting cabinet backup: "+backup);}
        else Files.write(backup,original,StandardOpenOption.CREATE_NEW);
        Path temporary=Files.createTempFile(file.getParent(),"tavern-cabinet-",".tmp");
        try {
            Files.writeString(temporary,current.saveToString(),StandardCharsets.UTF_8);
            if(!Arrays.equals(Files.readAllBytes(file),original))throw new IOException("Cabinet configuration changed during migration; backup preserved");
            try{Files.move(temporary,file,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);}
            catch(AtomicMoveNotSupportedException unsupported){Files.move(temporary,file,StandardCopyOption.REPLACE_EXISTING);}
        } finally {Files.deleteIfExists(temporary);}
        return migrated==0?1:migrated;
    }
    private static boolean canonicalStaticSofa(ConfigurationSection block,String id,ConfigurationSection defaults){
        if(block==null)return false;
        if(!Objects.equals(value(block.get("states.properties")),value(defaults.get("states.properties"))))return false;
        var appearances=block.getConfigurationSection("states.appearances");var variants=block.getConfigurationSection("states.variants");
        if(appearances==null||variants==null||appearances.getKeys(false).size()!=48||!appearances.getKeys(false).equals(variants.getKeys(false)))return false;
        String color=id.substring(id.indexOf(':')+1,id.length()-5);
        for(String state:appearances.getKeys(false)){
            var fields=new HashMap<String,String>();for(String part:state.split(",")){String[] pair=part.split("=",-1);if(pair.length!=2||fields.put(pair[0],pair[1])!=null)return false;}
            if(!fields.keySet().equals(Set.of("connection","facing","waterlogged"))||!Set.of("single","left","right","middle","left_corner","right_corner").contains(fields.get("connection"))||!Set.of("true","false").contains(fields.get("waterlogged")))return false;
            Integer rotation=Map.of("north",0,"east",90,"south",180,"west",270).get(fields.get("facing"));if(rotation==null)return false;
            var model=new LinkedHashMap<String,Object>();model.put("path","kaleidoscope_tavern:block/deco/sofa/"+color+"/"+fields.get("connection"));if(rotation!=0)model.put("y",rotation);
            boolean wet=fields.get("waterlogged").equals("true");
            if(!Objects.equals(value(appearances.get(state)),Map.of("auto_state",wet?"waterlogged_tintable_leaves":"solid","model",model)))return false;
            var variant=new LinkedHashMap<String,Object>();variant.put("appearance",state);if(wet)variant.put("settings",Map.of("fluid_state","water"));
            if(!Objects.equals(value(variants.get(state)),variant))return false;
        }
        return true;
    }
    private static int migrateTextBoards(YamlConfiguration current,YamlConfiguration defaults){
        int changed=0;var items=defaults.getConfigurationSection("items");if(items==null)return 0;
        for(String id:items.getKeys(false)){
            boolean chalk=id.equals("kaleidoscope_tavern:chalkboard");if(!chalk&&!id.endsWith("_sandwich_board"))continue;
            String item="items."+id,path=item+".behavior.furniture";var old=current.getConfigurationSection(path);var template=defaults.getConfigurationSection(path);
            if(old==null||template==null||current.contains(item+".behaviors")||old.contains("behavior"))continue;
            if(!Set.of("furniture_item","craftengine:furniture_item","kaleidoscope_tavern:sandwich_board").contains(current.getString(item+".behavior.type","")))continue;
            Object handlers=value(old.get("behaviors"));
            if(chalk){
                if(!Objects.equals(handlers,List.of(Map.of("type","kaleidoscope_tavern:chalkboard")))||!Objects.equals(value(old.get("variants")),value(template.get("variants"))))continue;
                old.set("behaviors",value(template.get("behaviors")));changed++;continue;
            }
            if(!chalk&&Objects.equals(handlers,value(template.get("behaviors")))&&Objects.equals(value(old.get("variants")),value(template.get("variants")))&&Set.of("furniture_item","craftengine:furniture_item").contains(current.getString(item+".behavior.type",""))){current.set(item+".behavior.type",defaults.getString(item+".behavior.type"));changed++;continue;}
            if(handlers!=null&&!Objects.equals(handlers,List.of()))continue;
            var legacy=Map.of("ground",Map.of("elements",List.of(Map.of("item",id,"display_transform","NONE","translation","0,0.5,0")),"hitboxes",List.of(Map.of("type","interaction","position","0,0,0","width",.9d,"height",1d,"interactive",true,"blocks_building",true))));
            if(!Objects.equals(value(old.get("variants")),legacy))continue;
            for(String key:List.of("behaviors","variants","loot"))old.set(key,value(template.get(key)));
            current.set(item+".behavior.type",defaults.getString(item+".behavior.type"));
            String rules=item+".behavior.rules";if(Objects.equals(value(current.get(rules)),Map.of("ground",Map.of("rotation","any","alignment","center"))))current.set(rules,value(defaults.get(rules)));
            changed++;
        }
        return changed;
    }
    private static boolean migrateChalkboard(YamlConfiguration current,YamlConfiguration defaults){
        String path="items.kaleidoscope_tavern:chalkboard.behavior",target=path+".furniture";
        var old=current.getConfigurationSection(target);if(old==null||old.contains("behavior"))return false;
        if(old.contains("behaviors")){
            var variants=old.getConfigurationSection("variants");
            Object handlers=value(old.get("behaviors"));
            if(!Objects.equals(handlers,List.of(Map.of("type","kaleidoscope_tavern:chalkboard")))&&!Objects.equals(handlers,value(defaults.get(target+".behaviors")))||variants==null||!variants.getKeys(false).equals(Set.of("ground","wall","left","middle","right")))return false;
            for(String variant:List.of("ground","wall","left","middle","right"))if(!Objects.equals(value(variants.get(variant)),value(defaults.get(target+".variants."+(variant.equals("wall")?"ground":variant)))))return false;
            current.set(target+".variants",value(defaults.get(target+".variants")));
            if(Objects.equals(value(old.get("entity_culling.aabb")),List.of(-1.5,.125,-.5,1.5,1.875,.5)))current.set(target+".entity_culling",value(defaults.get(target+".entity_culling")));
            return true;
        }
        var variants=old.getConfigurationSection("variants");if(variants==null||!variants.getKeys(false).equals(Set.of("ground")))return false;
        Object element=List.of(Map.of("item","kaleidoscope_tavern:chalkboard","display_transform","NONE","translation","0,0.5,0"));
        Object hitboxes=List.of(Map.of("type","interaction","position","0,0,0","width",.9d,"height",1d,"interactive",true,"blocks_building",true));
        Object loot=Map.of("pools",List.of(Map.of("rolls",1,"entries",List.of(Map.of("type","item","item","kaleidoscope_tavern:chalkboard")))));
        if(!Objects.equals(value(variants.get("ground.elements")),element)||!Objects.equals(value(variants.get("ground.hitboxes")),hitboxes)||!Objects.equals(value(old.get("loot")),loot))return false;
        for(String key:List.of("variants","behaviors","loot","entity_culling"))current.set(target+"."+key,value(defaults.get(target+"."+key)));
        if(Objects.equals(value(current.get(path+".rules")),Map.of("ground",Map.of("rotation","any","alignment","center"))))current.set(path+".rules",value(defaults.get(path+".rules")));
        return true;
    }
    private static int migratePaintings(YamlConfiguration current,YamlConfiguration defaults) throws IOException {
        var items=defaults.getConfigurationSection("items");if(items==null)return 0;int changed=0;
        for(String id:items.getKeys(false)) {
            if(!id.endsWith("_painting"))continue;
            String item="items."+id;var old=current.getConfigurationSection(item+".behavior");
            if(old==null||!type(old.getString("type",""),"furniture_item")||current.contains(item+".behaviors"))continue;
            var furniture=old.getConfigurationSection("furniture");
            if(furniture==null||furniture.contains("behavior")||furniture.contains("behaviors")||furniture.contains("events"))continue;
            var legacy=Map.of("ground",Map.of("elements",List.of(Map.of("item",id,"display_transform","NONE","translation","0,0.5,0")),
                    "hitboxes",List.of(Map.of("type","interaction","position","0,0,0","width",.9d,"height",1d,"interactive",true,"blocks_building",true))));
            if(!Objects.equals(value(furniture.get("variants")),legacy))continue;
            var variants=defaults.getConfigurationSection(item+".behavior.furniture.variants");var defaultRules=defaults.getConfigurationSection(item+".behavior.rules");
            if(variants==null||defaultRules==null||!variants.getKeys(false).equals(Set.of("ground","wall","ceiling"))||!defaultRules.getKeys(false).equals(Set.of("ground","wall","ceiling"))
                    ||defaults.getString(item+".data.item_name")==null||!defaults.isList(item+".data.lore"))throw new IOException("Incomplete CE painting template: "+id);
            furniture.set("variants",value(defaults.get(item+".behavior.furniture.variants")));
            var rules=old.getConfigurationSection("rules");
            if(Objects.equals(value(rules),Map.of("ground",Map.of("rotation","any","alignment","center"))))old.set("rules",value(defaults.get(item+".behavior.rules")));
            else for(String anchor:List.of("wall","ceiling"))if(!old.contains("rules."+anchor))old.set("rules."+anchor,value(defaults.get(item+".behavior.rules."+anchor)));
            String original="<!i><white>"+id.substring(id.indexOf(':')+1);
            if(original.equals(current.getString(item+".data.item_name")))current.set(item+".data.item_name",defaults.get(item+".data.item_name"));
            if(!current.contains(item+".data.lore"))current.set(item+".data.lore",defaults.get(item+".data.lore"));
            changed++;
        }
        return changed;
    }
    private static YamlConfiguration load(String source) throws IOException {
        return ict.minesunshineone.kaleidoscope.util.CeYaml.load(source);
    }
    private static boolean type(String actual,String expected){return actual.equals(expected)||actual.equals("craftengine:"+expected);}
    private static Object value(Object object) {
        if(object instanceof ConfigurationSection section)return value(section.getValues(false));
        if(object instanceof Map<?,?> source){var result=new LinkedHashMap<String,Object>();source.forEach((key,item)->result.put(key.toString(),value(item)));return result;}
        if(object instanceof List<?> source)return source.stream().map(BarCabinetMigration::value).collect(java.util.stream.Collectors.toCollection(ArrayList::new));
        return object;
    }
    private static String digest(byte[] bytes){try{return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes)).substring(0,16);}catch(NoSuchAlgorithmException error){throw new IllegalStateException(error);}}
}
