package ict.minesunshineone.tavern.compat;

import ict.minesunshineone.tavern.plugin.KaleidoscopeTavernPlugin;
import ict.minesunshineone.tavern.recipe.StringLightRules;
import io.papermc.paper.event.player.PlayerInventorySlotChangeEvent;
import net.momirealms.craftengine.bukkit.api.CraftEngineItems;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.player.PlayerJoinEvent;
import ict.minesunshineone.tavern.item.TavernDataComponents;
import net.momirealms.craftengine.core.item.component.DataComponentKeys;
import org.bukkit.inventory.ItemStack;
import org.yaml.snakeyaml.*;
import org.yaml.snakeyaml.nodes.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.*;
import java.util.*;
import java.util.zip.ZipInputStream;

/** Missing labels/use components are repaired without replacing quality, contents or renamed items. */
public final class ItemLabels implements Listener {
    private static final Set<String> JUICE = Set.of("grape_bucket","ice_grape_bucket","gold_grape_bucket","green_grape_bucket","sweet_berries_bucket","glow_berries_bucket");
    private static final Map<Object,ItemStack> TEMPLATES = new java.util.concurrent.ConcurrentHashMap<>();
    private final KaleidoscopeTavernPlugin plugin;
    private final long activation;
    public ItemLabels(KaleidoscopeTavernPlugin plugin){this.plugin=plugin;activation=plugin.activation();}
    private boolean active(){return plugin.isEnabled()&&plugin.activation()==activation;}
    private static boolean owned(String id){return id.startsWith("kaleidoscope_tavern:")||id.startsWith("show:kaleidoscope_tavern/");}
    private static boolean juice(String id){return id.startsWith("kaleidoscope_tavern:")&&JUICE.contains(id.substring(id.indexOf(':')+1));}
    private static boolean candidate(ItemStack item){return item!=null&&!item.isEmpty()&&(item.getType()==Material.PAPER||item.getType()==Material.APPLE);}
    static ItemStack prepare(ItemStack original){
        if(!candidate(original))return null;
        var definition=CraftEngineItems.byItemStack(original);if(definition==null||!owned(definition.id().asString()))return null;
        if(original.getType()!=Material.PAPER)return null;
        var template=TEMPLATES.computeIfAbsent(definition,unused->definition.buildBukkitItem());
        ItemStack result=original.clone();var meta=result.getItemMeta();boolean changed=false;
        if(!meta.hasItemName()&&!meta.hasDisplayName()&&template.getItemMeta().hasItemName()){meta.itemName(template.getItemMeta().itemName());changed=true;}
        if(juice(definition.id().asString())&&!meta.hasLore()&&template.getItemMeta().hasLore()){meta.lore(template.getItemMeta().lore());changed=true;}
        if(changed)result.setItemMeta(meta);
        if(StringLightRules.light(definition.id().asString())&&!TavernDataComponents.hasEquippable(original)){
            if(TavernDataComponents.copyExactComponent(template,result,DataComponentKeys.EQUIPPABLE))changed=true;
        }
        Map<String,Object> expected=TavernDataComponents.consumableMap(template);
        Map<String,Object> current=TavernDataComponents.consumableMap(original);
        boolean bucket=juice(definition.id().asString());
        if(expected!=null&&"drink".equals(TavernDataComponents.consumableAnimation(expected))&&TavernDataComponents.consumableSeconds(expected)==1.6f){
            if(current==null&&bucket){if(TavernDataComponents.copyExactComponent(template,result,DataComponentKeys.CONSUMABLE))changed=true;}
            else if(current!=null&&"drink".equals(TavernDataComponents.consumableAnimation(current))&&TavernDataComponents.consumableSeconds(current)==1.6f){
                boolean update=false;
                String currentSound=TavernDataComponents.consumableSound(current);
                String expectedSound=TavernDataComponents.consumableSound(expected);
                if("minecraft:entity.generic.eat".equals(currentSound)&&!Objects.equals(currentSound,expectedSound)){current.put("sound",expected.get("sound"));update=true;}
                if(TavernDataComponents.consumableHasParticles(current)&&!TavernDataComponents.consumableHasParticles(expected)){current.put("has_consume_particles",false);update=true;}
                if(update){TavernDataComponents.setConsumableMap(result,current);changed=true;}
            }
            if(bucket){
                if(!TavernDataComponents.hasUseRemainder(original)&&TavernDataComponents.copyExactComponent(template,result,DataComponentKeys.USE_REMAINDER))changed=true;
                if(original.getMaxStackSize()==64&&original.getAmount()<=16&&template.getMaxStackSize()==16){TavernDataComponents.setMaxStackSize(result,16);changed=true;}
            }
        }
        return changed?result:null;
    }
    private void slot(Player player,int slot){
        if(!active()||!Bukkit.isOwnedByCurrentRegion(player)||slot<0||slot>=player.getInventory().getSize())return;
        ItemStack current=player.getInventory().getItem(slot);if(!candidate(current))return;
        ItemStack original=current.clone(),fixed=prepare(original);if(fixed==null)return;
        if(active()&&Objects.equals(player.getInventory().getItem(slot),original))player.getInventory().setItem(slot,fixed);
    }
    private void scan(Player player){if(!active()||!Bukkit.isOwnedByCurrentRegion(player))return;for(int i=0;i<player.getInventory().getSize();i++)slot(player,i);}
    public static void clearTemplates(){TEMPLATES.clear();}
    public void start(){TEMPLATES.clear();Bukkit.getPluginManager().registerEvents(this,plugin);for(Player player:Bukkit.getOnlinePlayers())player.getScheduler().run(plugin,task->scan(player),null);}
    @EventHandler public void join(PlayerJoinEvent event){event.getPlayer().getScheduler().run(plugin,task->scan(event.getPlayer()),null);}
    @EventHandler public void reload(net.momirealms.craftengine.bukkit.api.event.CraftEngineReloadEvent event){TEMPLATES.clear();for(Player player:Bukkit.getOnlinePlayers())player.getScheduler().run(plugin,task->scan(player),null);}
    @EventHandler(priority=EventPriority.MONITOR) public void changed(PlayerInventorySlotChangeEvent event){
        if(!active())return;var item=event.getNewItemStack();if(!candidate(item))return;var definition=CraftEngineItems.byItemStack(item);if(definition==null||!owned(definition.id().asString()))return;
        int slot=event.getSlot();event.getPlayer().getScheduler().run(plugin,task->slot(event.getPlayer(),slot),null);
    }
    public static int migrate(Path pack,InputStream source)throws IOException{
        if(source==null)throw new IOException("Missing item label templates");Path root=pack.toRealPath();int count=0;var cocktailTemplates=new HashMap<String,byte[]>();var legacyCocktailItems=legacyCocktailItems(root);
        try(var zip=new ZipInputStream(source)){java.util.zip.ZipEntry entry;while((entry=zip.getNextEntry())!=null){
            String name=entry.getName();
            if(name.equals("migrations/cocktail-ingredients.json")){byte[] bytes=zip.readNBytes(8_388_609);if(bytes.length>8_388_608)throw new IOException("Oversized cocktail migration");cocktailTemplates.put(name,bytes);continue;}
            if(entry.isDirectory()||!name.startsWith("configuration/")||!name.endsWith(".yml"))continue;
            Path file=root.resolve(name).normalize();if(!file.startsWith(root))throw new IOException("Item label path escapes pack");if(!Files.isRegularFile(file))continue;file=file.toRealPath();if(!file.startsWith(root))throw new IOException("Item label file points outside pack");
            byte[] template=zip.readNBytes(8_388_609);if(template.length>8_388_608)throw new IOException("Oversized label template");
            if(name.equals("configuration/recipe/cocktail_ingredients.yml")){cocktailTemplates.put(name,template);continue;}
            if(name.equals("configuration/recipe/pressing_tub.yml")){
                var yaml=yaml();Node defaults=load(yaml,new String(template,StandardCharsets.UTF_8));String section="kaleidoscope_tavern:pressing_recipes",recipe="kaleidoscope_tavern:pressing_tub/grape_bucket";
                Node replacement=child(child(child(defaults,section),recipe),"ingredients");
                if(replacement instanceof SequenceNode list&&list.getValue().size()==1&&list.getValue().getFirst() instanceof ScalarNode value&&value.getValue().equals("#forge:fruits/grapes")){
                    byte[] before=Files.readAllBytes(file);Node current=load(yaml,new String(before,StandardCharsets.UTF_8)),recipes=child(current,section),installed=child(recipes,recipe),ingredients=child(installed,"ingredients");
                    if(installed instanceof MappingNode original&&ingredients instanceof SequenceNode old&&old.getValue().size()==1&&old.getValue().getFirst() instanceof ScalarNode id&&id.getValue().equals("kaleidoscope_tavern:grape")){
                        var next=copy(original);put(next,"ingredients",replacement);put((MappingNode)recipes,recipe,next);var output=new StringWriter();yaml.serialize(current,output);save(file,before,output.toString());count++;
                    }
                }
                continue;
            }
            String text=new String(template,StandardCharsets.UTF_8);if(!text.startsWith("items:")&&!text.contains("\nitems:"))continue;var yaml=yaml();Node defaults=load(yaml,text),fresh=child(defaults,"items");if(!(fresh instanceof MappingNode items))continue;
            byte[] before=Files.readAllBytes(file);Node current=load(yaml,new String(before,StandardCharsets.UTF_8)),installed=child(current,"items");boolean changed=false;
            for(NodeTuple entryNode:items.getValue()){
                if(!(entryNode.getKeyNode() instanceof ScalarNode key))continue;String id=key.getValue();if(!owned(id))continue;
                Node section=child(installed,id),data=child(section,"data"),label=child(child(entryNode.getValueNode(),"data"),"item_name");if(!(section instanceof MappingNode item)||data!=null&&!(data instanceof MappingNode)||!(label instanceof ScalarNode expected))continue;
                Node old=child(data,"item_name");boolean placeholder=id.endsWith("_sandwich_board")&&old instanceof ScalarNode value&&Objects.equals(value.getValue(),"<!i><white>"+id.substring(id.indexOf(':')+1));
                if(old==null||placeholder){var nextData=data==null?new MappingNode(Tag.MAP,new ArrayList<>(),DumperOptions.FlowStyle.BLOCK):copy((MappingNode)data);var nextItem=copy(item);put(nextData,"item_name",new ScalarNode(Tag.STR,expected.getValue(),null,null,DumperOptions.ScalarStyle.PLAIN));put(nextItem,"data",nextData);put((MappingNode)installed,id,nextItem);changed=true;count++;}
                if(child(child(entryNode.getValueNode(),"settings"),"tags") instanceof SequenceNode sourceTags){
                    var required=sourceTags.getValue().stream().filter(node->node instanceof ScalarNode tag&&(legacyCocktailItems.contains(id)&&tag.getValue().startsWith("kaleidoscope_tavern:cocktail_ingredient")||id.equals("kaleidoscope_tavern:grape")&&tag.getValue().equals("forge:fruits/grapes"))).toList();if(!required.isEmpty()){
                    var currentItem=(MappingNode)child(installed,id);Node oldSettings=child(currentItem,"settings");if(oldSettings!=null&&!(oldSettings instanceof MappingNode))throw new IOException("Invalid ingredient settings; original retained");
                    var settings=oldSettings==null?new MappingNode(Tag.MAP,new ArrayList<>(),DumperOptions.FlowStyle.BLOCK):copy((MappingNode)oldSettings);Node oldTags=child(settings,"tags");if(oldTags!=null&&!(oldTags instanceof SequenceNode))throw new IOException("Invalid ingredient tags; original retained");
                    var values=new ArrayList<Node>();if(oldTags instanceof SequenceNode tags)values.addAll(tags.getValue());
                    boolean append=false;for(Node requiredTag:required)if(values.stream().noneMatch(node->node instanceof ScalarNode tag&&tag.getValue().equals(((ScalarNode)requiredTag).getValue()))){values.add(requiredTag);append=true;}
                    if(append){put(settings,"tags",new SequenceNode(Tag.SEQ,values,DumperOptions.FlowStyle.BLOCK));var next=copy(currentItem);put(next,"settings",settings);put((MappingNode)installed,id,next);changed=true;count++;}
                    }
                }
                var upgraded=useComponents(id,(MappingNode)child(installed,id),entryNode.getValueNode());
                if(upgraded!=null){put((MappingNode)installed,id,upgraded);changed=true;count++;}
            }
            if(changed){var writer=new StringWriter();yaml.serialize(current,writer);save(file,before,writer.toString());}
        }}return count+migrateCocktailTraits(root,cocktailTemplates);
    }
    private static Set<String> legacyCocktailItems(Path root)throws IOException{
        var legacy=new HashSet<String>();
        for(String relative:List.of("configuration/recipe/cocktail_ingredients.yml")){
            Path file=root.resolve(relative);if(!Files.isRegularFile(file))continue;file=file.toRealPath();if(!file.startsWith(root))throw new IOException("Cocktail configuration escaped pack");
            Node section=child(load(yaml(),Files.readString(file,StandardCharsets.UTF_8)),"kaleidoscope_tavern:cocktail_ingredients");if(!(section instanceof MappingNode entries))continue;
            for(NodeTuple pair:entries.getValue())if(pair.getKeyNode() instanceof ScalarNode id&&child(pair.getValueNode(),"metadata_only")==null&&child(pair.getValueNode(),"color") instanceof ScalarNode){
                Node enabled=child(pair.getValueNode(),"enable");if(!(enabled instanceof ScalarNode value)||!value.getValue().equalsIgnoreCase("false"))legacy.add(id.getValue());
            }
        }
        return Set.copyOf(legacy);
    }
    private static int migrateCocktailTraits(Path root,Map<String,byte[]> templates)throws IOException{
        byte[] fingerprint=templates.get("migrations/cocktail-ingredients.json");if(fingerprint==null)return 0;
        var yaml=yaml();Node baseline=load(yaml,new String(fingerprint,StandardCharsets.UTF_8));int changed=0;
        for(var entry:templates.entrySet()){
            if(!entry.getKey().startsWith("configuration/"))continue;Path file=root.resolve(entry.getKey()).toRealPath();if(!file.startsWith(root))throw new IOException("Cocktail migration escaped pack");
            byte[] before=Files.readAllBytes(file);Node document=load(yaml,new String(before,StandardCharsets.UTF_8)),fresh=load(yaml,new String(entry.getValue(),StandardCharsets.UTF_8));String section="kaleidoscope_tavern:cocktail_ingredients";
            Node installed=child(document,section),defaults=child(fresh,section);boolean update=false;
            if(!(installed instanceof MappingNode current)||!(defaults instanceof MappingNode next))continue;
            for(NodeTuple pair:next.getValue()){
                if(!(pair.getKeyNode() instanceof ScalarNode key)||!(child(pair.getValueNode(),"metadata_only") instanceof ScalarNode flag)||!flag.getValue().equals("true"))continue;
                String id=key.getValue();Node old=child(current,id),expected=child(child(baseline,entry.getKey()),id);if(!(old instanceof MappingNode original)||!(expected instanceof MappingNode known)||child(old,"metadata_only")!=null)continue;
                boolean same=true;for(NodeTuple field:known.getValue())if(!(field.getKeyNode() instanceof ScalarNode name)||!(field.getValueNode() instanceof ScalarNode value)||!(child(old,name.getValue()) instanceof ScalarNode actual)||!actual.getValue().equals(value.getValue())){same=false;break;}
                if(!same)continue;var replacement=copy(original);replacement.getValue().removeIf(field->field.getKeyNode() instanceof ScalarNode name&&name.getValue().equals("color"));put(replacement,"metadata_only",flag);put(current,id,replacement);update=true;changed++;
            }
            if(update){var output=new StringWriter();yaml.serialize(document,output);save(file,before,output.toString());}
        }
        return changed;
    }
    private static MappingNode useComponents(String id,MappingNode installed,Node fresh)throws IOException{
        Node defaults=child(fresh,"data"),components=child(defaults,"components"),consume=child(components,"minecraft:consumable");
        Node equipment=child(components,"minecraft:equippable");
        boolean wearable=StringLightRules.light(id)&&equipment instanceof MappingNode;
        boolean drink=child(consume,"animation") instanceof ScalarNode animation&&animation.getValue().equals("drink")&&child(consume,"consume_seconds") instanceof ScalarNode duration&&duration.getValue().equals("1.6");
        if(!drink&&!wearable)return null;
        Node oldData=child(installed,"data");if(oldData!=null&&!(oldData instanceof MappingNode))return null;
        var data=oldData==null?new MappingNode(Tag.MAP,new ArrayList<>(),DumperOptions.FlowStyle.BLOCK):copy((MappingNode)oldData);
        Node oldComponents=child(data,"components");if(oldComponents!=null&&!(oldComponents instanceof MappingNode))return null;
        var next=oldComponents==null?new MappingNode(Tag.MAP,new ArrayList<>(),DumperOptions.FlowStyle.BLOCK):copy((MappingNode)oldComponents);
        Node previous=child(next,"minecraft:consumable");boolean changed=false;
        if(wearable&&child(next,"minecraft:equippable")==null){put(next,"minecraft:equippable",equipment);changed=true;}
        if(drink&&previous==null&&juice(id)){put(next,"minecraft:consumable",consume);changed=true;}
        else if(drink&&previous instanceof MappingNode value){
            var repaired=copy(value);boolean update=false;
            for(String key:List.of("sound","has_consume_particles"))if(child(value,key)==null&&child(consume,key)!=null){put(repaired,key,child(consume,key));update=true;}
            if(update){put(next,"minecraft:consumable",repaired);changed=true;}
        }
        if(juice(id)){
            if(child(next,"minecraft:max_stack_size")==null){put(next,"minecraft:max_stack_size",child(components,"minecraft:max_stack_size"));changed=true;}
            if(child(data,"use_remainder")==null){put(data,"use_remainder",child(defaults,"use_remainder"));changed=true;}
            if(child(data,"lore")==null&&child(defaults,"lore")!=null){put(data,"lore",child(defaults,"lore"));changed=true;}
        }
        var item=copy(installed);
        if(juice(id)){
            Node oldSettings=child(installed,"settings");
            if(oldSettings==null||oldSettings instanceof MappingNode){var settings=oldSettings==null?new MappingNode(Tag.MAP,new ArrayList<>(),DumperOptions.FlowStyle.BLOCK):copy((MappingNode)oldSettings);
                if(child(settings,"craft_remainder")==null){put(settings,"craft_remainder",child(child(fresh,"settings"),"craft_remainder"));put(item,"settings",settings);changed=true;}}
        }
        if(!changed)return null;put(data,"components",next);put(item,"data",data);return item;
    }
    // CE permits an empty block-state key; Bukkit's path-based configuration cannot preserve it.
    static Yaml yaml(){var loader=new LoaderOptions();loader.setProcessComments(true);var dumper=new DumperOptions();dumper.setProcessComments(true);return new Yaml(new org.yaml.snakeyaml.constructor.SafeConstructor(loader),new org.yaml.snakeyaml.representer.Representer(dumper),dumper,loader);}
    static Node load(Yaml yaml,String value)throws IOException{try{return yaml.compose(new StringReader(value));}catch(org.yaml.snakeyaml.error.YAMLException error){throw new IOException("Invalid item configuration; original retained",error);}}
    static Node child(Node parent,String name)throws IOException{if(!(parent instanceof MappingNode map))return null;Node found=null;for(NodeTuple pair:map.getValue())if(pair.getKeyNode() instanceof ScalarNode key&&key.getValue().equals(name)){if(found!=null)throw new IOException("Duplicate item configuration key: "+name);found=pair.getValueNode();}return found;}
    static MappingNode copy(MappingNode node){var copy=new MappingNode(node.getTag(),new ArrayList<>(node.getValue()),node.getFlowStyle());copy.setBlockComments(node.getBlockComments());copy.setInLineComments(node.getInLineComments());copy.setEndComments(node.getEndComments());return copy;}
    static void put(MappingNode map,String name,Node value){var entries=map.getValue();for(int i=0;i<entries.size();i++)if(entries.get(i).getKeyNode() instanceof ScalarNode key&&key.getValue().equals(name)){entries.set(i,new NodeTuple(key,value));return;}entries.add(new NodeTuple(new ScalarNode(Tag.STR,name,null,null,DumperOptions.ScalarStyle.PLAIN),value));}
    private static void save(Path file,byte[] before,String value)throws IOException{
        String hash;try{hash=HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(before)).substring(0,16);}catch(NoSuchAlgorithmException error){throw new IllegalStateException(error);}
        Path backup=file.resolveSibling(file.getFileName()+".pre-item-labels-"+hash+".bak");if(Files.exists(backup)){if(!Arrays.equals(Files.readAllBytes(backup),before))throw new IOException("Conflicting item-label backup");}else Files.write(backup,before,StandardOpenOption.CREATE_NEW);
        Path temp=Files.createTempFile(file.getParent(),"item-labels-",".tmp");try{Files.writeString(temp,value,StandardCharsets.UTF_8);if(!Arrays.equals(Files.readAllBytes(file),before))throw new IOException("Item configuration changed during migration");try{Files.move(temp,file,StandardCopyOption.REPLACE_EXISTING,StandardCopyOption.ATOMIC_MOVE);}catch(AtomicMoveNotSupportedException unsupported){Files.move(temp,file,StandardCopyOption.REPLACE_EXISTING);}}finally{Files.deleteIfExists(temp);}
    }
}
