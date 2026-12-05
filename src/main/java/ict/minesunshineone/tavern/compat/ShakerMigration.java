package ict.minesunshineone.tavern.compat;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.*;
import java.util.*;
import java.util.zip.ZipInputStream;

/** Add missing native-use fields and replace only this port's known old shaker bindings/drop table. */
public final class ShakerMigration {
    private static final String ID="kaleidoscope_tavern:shaker",ITEMS="configuration/item/items.yml",BLOCKS="configuration/appliance/workstations.yml",RECIPES="configuration/recipe/workstations.yml";
    // Exact shipped Tavern-only selectors; intentionally exclude newer cross-addon tag members.
    static final Map<String,String> STOCK_LITERAL_GROUPS=Map.ofEntries(
            Map.entry("#kaleidoscope_tavern:cocktail_ingredient_blue","kaleidoscope_tavern:ice_wine|kaleidoscope_tavern:mother_snow|kaleidoscope_tavern:polaris_sweet_white|kaleidoscope_tavern:sherry"),
            Map.entry("#kaleidoscope_tavern:cocktail_ingredient_gold","kaleidoscope_tavern:honey_wine|kaleidoscope_tavern:madame_shexiang|kaleidoscope_tavern:miners_star|kaleidoscope_tavern:sunset_glow"),
            Map.entry("#kaleidoscope_tavern:cocktail_ingredient_green","kaleidoscope_tavern:riesling_dry_white|kaleidoscope_tavern:sauvignon_blanc_dry_white"),
            Map.entry("#kaleidoscope_tavern:cocktail_ingredient_light_purple","kaleidoscope_tavern:brandy|kaleidoscope_tavern:carignan|kaleidoscope_tavern:champagne|kaleidoscope_tavern:sakura_wine|kaleidoscope_tavern:wine"),
            Map.entry("#kaleidoscope_tavern:cocktail_ingredient_red","kaleidoscope_tavern:plum_wine|kaleidoscope_tavern:red_queen|kaleidoscope_tavern:sweet_berry_wine"),
            Map.entry("#kaleidoscope_tavern:cocktail_ingredient_white","kaleidoscope_tavern:rum|kaleidoscope_tavern:vodka|kaleidoscope_tavern:whiskey|minecraft:potion"),
            Map.entry("#kaleidoscope_tavern:cocktail_ingredient_yellow","kaleidoscope_tavern:glowflower_brew|kaleidoscope_tavern:luminous_bride"));
    private record Change(Path file,byte[] before,YamlConfiguration after,int count){ }
    private ShakerMigration(){ }
    public static int apply(Path pack,InputStream input)throws IOException{
        if(input==null)throw new IOException("Missing shaker templates");var sources=new HashMap<String,String>();var required=Set.of(ITEMS,BLOCKS,RECIPES);
        try(var zip=new ZipInputStream(input)){java.util.zip.ZipEntry entry;while((entry=zip.getNextEntry())!=null)if(required.contains(entry.getName())){byte[] bytes=zip.readNBytes(8_388_609);if(bytes.length>8_388_608)throw new IOException("Oversized shaker template");sources.put(entry.getName(),new String(bytes,StandardCharsets.UTF_8));}}
        if(sources.size()!=3)throw new IOException("Incomplete shaker templates");Path root=pack.toRealPath();var changes=new ArrayList<Change>();
        if(Files.exists(root.resolve(ITEMS))){
            Path file=inside(root,ITEMS);byte[] before=Files.readAllBytes(file);var current=load(new String(before,StandardCharsets.UTF_8));var fresh=load(sources.get(ITEMS));String item="items."+ID;int count=0;
            if(current.getConfigurationSection(item)!=null){
                String behavior=current.getString(item+".behavior.type","");
                if((behavior.equals("block_item")||behavior.equals("craftengine:block_item"))&&ID.equals(current.getString(item+".behavior.block"))&&!current.contains(item+".behaviors")){current.set(item+".behavior.type",ID);count++;}
                for(String component:List.of("minecraft:consumable","minecraft:max_stack_size")){
                    String path=item+".data.components."+component;if(!current.contains(path)){Object value=plain(fresh.get(path));if(value==null)throw new IOException("Missing shaker component "+component);if(value instanceof Map<?,?> map)current.createSection(path,map);else current.set(path,value);count++;}
                }
                String consumable=item+".data.components.minecraft:consumable";Object expected=plain(fresh.get(consumable));
                if(expected instanceof Map<?,?> map){var legacy=new LinkedHashMap<String,Object>();map.forEach((key,value)->legacy.put(key.toString(),value));legacy.put("animation","drink");if(legacy.equals(plain(current.get(consumable)))){current.set(consumable+".animation",fresh.getString(consumable+".animation"));count++;}}
                if((ID.replace(":shaker",":item/shaker")).equals(current.get(item+".model"))){Object model=plain(fresh.get(item+".model"));if(model==null)throw new IOException("Missing held shaker model");current.set(item+".model",model);count++;}
                if(!current.contains(item+".events")){current.set(item+".events",plain(fresh.get(item+".events")));count++;}
                var oldLore=List.of("<!i><gray>放置：三份优质酒和一个空酒杯","<!i><gray>手持：从副手装酒，右键摇酒后倒出");
                if(!current.contains(item+".data.lore")||current.getStringList(item+".data.lore").equals(oldLore)){current.set(item+".data.lore",plain(fresh.get(item+".data.lore")));count++;}
            }
            for(String id:List.of(ID,"kaleidoscope_tavern:molotov")){
                String path="items."+id+".events";var events=current.getList(path);var defaults=fresh.getMapList(path);if(events==null)continue;var repaired=new ArrayList<Object>();boolean changed=false;
                for(Object value:events){Object event=plain(value);if(event instanceof Map<?,?> map&&!map.containsKey("on")&&"consume".equals(map.get("true"))&&defaults.stream().anyMatch(expected->consumeFunctions(plain(expected.get("functions")),map.get("functions")))){
                    var fixed=new LinkedHashMap<String,Object>();map.forEach((key,entry)->fixed.put(key.toString(),entry));fixed.remove("true");fixed.put("on","consume");repaired.add(fixed);changed=true;count++;
                }else repaired.add(event);}if(changed)current.set(path,repaired);
            }
            if(count>0)changes.add(new Change(file,before,current,count));
        }
        if(Files.exists(root.resolve(BLOCKS))){
            Path file=inside(root,BLOCKS);byte[] before=Files.readAllBytes(file);var current=load(new String(before,StandardCharsets.UTF_8));String block="blocks."+ID;int count=0;
            var old=Map.of("pools",List.of(Map.of("rolls",1,"entries",List.of(Map.of("type","item","item",ID)))));
            if(ID.replace(":shaker",":workstation").equals(current.getString(block+".behavior.type"))&&"shaker".equals(current.getString(block+".behavior.station"))&&old.equals(plain(current.get(block+".loot")))){
                current.set(block+".loot",Map.of("pools",List.of()));count++;
            }
            var renderer=Map.of("state","minecraft:barrier","transparent",true,"entity_renderer",Map.of("item",ID));
            if(ID.replace(":shaker",":workstation").equals(current.getString(block+".behavior.type"))&&"shaker".equals(current.getString(block+".behavior.station"))&&renderer.equals(plain(current.get(block+".state")))){current.set(block+".state.entity_renderer",null);count++;}
            if(ID.replace(":shaker",":workstation").equals(current.getString(block+".behavior.type"))&&"shaker".equals(current.getString(block+".behavior.station"))){
                var fresh=load(sources.get(BLOCKS));var previous=Map.<String,Object>of("hardness",1.5,"resistance",6,"push_reaction","immoveable");
                for(String setting:List.of("hardness","resistance","push_reaction","is_suffocating","is_view_blocking","sounds")){
                    String path=block+".settings."+setting;Object oldValue=plain(current.get(path)),known=previous.get(setting);boolean matches=Objects.equals(oldValue,known)||oldValue instanceof Number a&&known instanceof Number b&&a.doubleValue()==b.doubleValue();
                    if(!current.contains(path)||known!=null&&matches){Object value=plain(fresh.get(path));if(value==null)throw new IOException("Missing shaker setting "+setting);current.set(path,value);count++;}
                }
            }
            if(count>0)changes.add(new Change(file,before,current,count));
        }
        if(Files.exists(root.resolve(RECIPES))){
            Path file=inside(root,RECIPES);byte[] before=Files.readAllBytes(file);var current=load(new String(before,StandardCharsets.UTF_8));var fresh=load(sources.get(RECIPES)).getConfigurationSection("kaleidoscope_tavern:recipes");int count=0;
            if(fresh==null)throw new IOException("Missing source shaker recipes");
            for(String id:fresh.getKeys(false)){
                var recipe=fresh.getConfigurationSection(id);if(recipe==null||!"shaker".equals(recipe.getString("station")))continue;
                var defaults=recipe.getStringList("ingredients");
                String path="kaleidoscope_tavern:recipes."+id;
                Object configured=plain(current.get(path));
                // Check the entire old recipe, not just its selector text: retain operator changes.
                var four=new ArrayList<>(defaults);four.add("kaleidoscope_tavern:empty_glassware");
                boolean replace=oldRecipe(recipe,four,configured);
                if(!replace&&defaults.size()==3&&defaults.stream().allMatch(STOCK_LITERAL_GROUPS::containsKey)){
                    var frozen=new ArrayList<>(defaults.stream().map(STOCK_LITERAL_GROUPS::get).toList());
                    replace=oldRecipe(recipe,frozen,configured);
                    if(!replace){frozen.add("kaleidoscope_tavern:empty_glassware");replace=oldRecipe(recipe,frozen,configured);}
                }
                if(replace){current.set(path+".ingredients",defaults);count++;}
            }
            if(count>0)changes.add(new Change(file,before,current,count));
        }
        int count=0;for(var change:changes){save(change);count+=change.count;}return count;
    }
    private static boolean oldRecipe(ConfigurationSection defaults,List<String> choices,Object configured){
        var emission=new LinkedHashMap<String,Object>(defaults.getValues(false));
        emission.put("ingredients",choices);
        return Objects.equals(plain(emission),configured);
    }
    private static Path inside(Path root,String path)throws IOException{Path file=root.resolve(path).toRealPath();if(!file.startsWith(root))throw new IOException("Shaker configuration points outside pack");return file;}
    private static YamlConfiguration load(String text)throws IOException{return ict.minesunshineone.kaleidoscope.util.CeYaml.load(text);}
    private static Object plain(Object value){if(value instanceof ConfigurationSection section)return plain(section.getValues(false));if(value instanceof Map<?,?> map){var result=new LinkedHashMap<String,Object>();map.forEach((key,item)->result.put(key.toString(),plain(item)));return result;}if(value instanceof List<?> list)return list.stream().map(ShakerMigration::plain).collect(java.util.stream.Collectors.toCollection(ArrayList::new));return value;}
    private static boolean consumeFunctions(Object expected,Object actual){
        if(Objects.equals(expected,actual))return true;if(!(expected instanceof List<?> functions)||functions.size()!=2)return false;
        var guard=Map.of("type","cancel_event","conditions",List.of(Map.of("type","!kaleidoscope_tavern:enabled")));
        return guard.equals(functions.getFirst())&&functions.get(1) instanceof Map<?,?> run&&run.keySet().equals(Set.of("type","conditions","functions"))&&"run".equals(run.get("type"))&&List.of(Map.of("type","kaleidoscope_tavern:enabled")).equals(run.get("conditions"))&&Objects.equals(run.get("functions"),actual);
    }
    private static void save(Change change)throws IOException{
        String hash;try{hash=HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(change.before)).substring(0,16);}catch(NoSuchAlgorithmException error){throw new IllegalStateException(error);}
        Path backup=change.file.resolveSibling(change.file.getFileName()+".pre-shaker-"+hash+".bak");if(Files.exists(backup)){if(!Arrays.equals(Files.readAllBytes(backup),change.before))throw new IOException("Conflicting shaker backup");}else Files.write(backup,change.before,StandardOpenOption.CREATE_NEW);
        Path temporary=Files.createTempFile(change.file.getParent(),"shaker-upgrade-",".tmp");try{Files.writeString(temporary,change.after.saveToString(),StandardCharsets.UTF_8);if(!Arrays.equals(Files.readAllBytes(change.file),change.before))throw new IOException("Shaker configuration changed during migration");try{Files.move(temporary,change.file,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);}catch(AtomicMoveNotSupportedException unsupported){Files.move(temporary,change.file,StandardCopyOption.REPLACE_EXISTING);}}finally{Files.deleteIfExists(temporary);}
    }
}
