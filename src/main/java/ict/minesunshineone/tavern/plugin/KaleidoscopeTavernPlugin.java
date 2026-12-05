package ict.minesunshineone.tavern.plugin;

import ict.minesunshineone.tavern.item.DrinkTooltips;

import ict.minesunshineone.kaleidoscope.plugin.AddonPlugin;
import ict.minesunshineone.kaleidoscope.block.entity.WorkstationController;
import ict.minesunshineone.tavern.block.entity.PressingTubController;
import ict.minesunshineone.tavern.block.entity.BarrelController;
import ict.minesunshineone.tavern.block.entity.ShakerController;
import ict.minesunshineone.tavern.block.entity.TapController;
import ict.minesunshineone.tavern.item.TavernListener;
import ict.minesunshineone.tavern.item.ShakerListener;
import ict.minesunshineone.tavern.item.ShakerItemBehavior;
import ict.minesunshineone.tavern.item.VanillaBottleListener;
import ict.minesunshineone.tavern.item.MolotovManager;
import ict.minesunshineone.tavern.item.MolotovListener;
import ict.minesunshineone.tavern.effect.TavernEffects;
import ict.minesunshineone.tavern.recipe.BarrelRecipes;
import ict.minesunshineone.tavern.recipe.BarrelFluids;
import ict.minesunshineone.tavern.recipe.CocktailIngredients;
import ict.minesunshineone.tavern.recipe.PressingRecipes;
import ict.minesunshineone.tavern.block.behavior.PressingTubBehavior;
import ict.minesunshineone.tavern.block.behavior.PressingTubEvents;
import ict.minesunshineone.tavern.block.dispenser.PressingTubDispenser;
import ict.minesunshineone.tavern.block.behavior.TapBehavior;
import ict.minesunshineone.tavern.recipe.TapSources;
import net.momirealms.craftengine.core.plugin.CraftEngine;
import ict.minesunshineone.tavern.block.behavior.BarrelBehavior;
import ict.minesunshineone.tavern.block.behavior.BarrelEvents;
import net.momirealms.craftengine.core.block.behavior.BlockBehaviors;
import net.momirealms.craftengine.core.util.Key;
import ict.minesunshineone.tavern.block.behavior.DrinkBehavior;
import ict.minesunshineone.tavern.block.behavior.DrinkEvents;
import ict.minesunshineone.tavern.item.DrinkItemBehavior;
import net.momirealms.craftengine.core.item.behavior.ItemBehaviors;
import net.momirealms.craftengine.core.block.entity.BlockEntity;

public final class KaleidoscopeTavernPlugin extends AddonPlugin {
    private final java.util.Set<ict.minesunshineone.tavern.block.behavior.ConnectionLifecycle> connectionUpdates=java.util.concurrent.ConcurrentHashMap.newKeySet();
    private TavernEffects effects;
    private ict.minesunshineone.tavern.block.entity.Chalkboards chalkboards;
    private ict.minesunshineone.tavern.block.entity.TextBoards textBoards;
    public ict.minesunshineone.tavern.block.entity.Chalkboards chalkboards(){return chalkboards;}
    private ict.minesunshineone.tavern.item.WornStringLights wornLights;
    private ict.minesunshineone.tavern.item.StringLightMining lightMining;
    public boolean ictMineStringLight(org.bukkit.entity.Player player,net.momirealms.craftengine.core.entity.furniture.Furniture furniture,boolean afterBreak){return !isEnabled()||lightMining==null||lightMining.function(player,furniture,afterBreak);}
    private ict.minesunshineone.kaleidoscope.block.NativeShapeUnload shapeUnload;
    private BarrelRecipes barrelRecipes;
    private BarrelFluids barrelFluids;
    private CocktailIngredients cocktailIngredients;
    private DrinkTooltips drinkTooltips;
    private ShakerListener shakerListener;
    private ict.minesunshineone.tavern.block.dispenser.BottleDispenser bottleDispenser;
    private PressingTubDispenser pressingTubDispenser;
    private ict.minesunshineone.tavern.item.ShakerOverlay shakerOverlay;
    private ict.minesunshineone.tavern.item.DrinkReturns drinkReturns;
    public ict.minesunshineone.tavern.item.DrinkReturns drinkReturns(){return drinkReturns;}
    private ict.minesunshineone.kaleidoscope.util.DeferredItemReturns foodReturns;
    public ict.minesunshineone.kaleidoscope.util.DeferredItemReturns foodReturns(){return foodReturns;}
    private ict.minesunshineone.tavern.item.NpcDrinkConsumption npcDrinks;
    public java.util.function.BiFunction<org.bukkit.entity.LivingEntity,org.bukkit.inventory.ItemStack,java.util.function.Function<Throwable,org.bukkit.inventory.ItemStack>> ictNpcDrinkScope(){return npcDrinks==null?null:npcDrinks.begin();}
    public java.util.function.BiPredicate<org.bukkit.entity.LivingEntity,org.bukkit.inventory.ItemStack> ictPreserveNpcDrinkPortion(){return npcDrinks==null?null:npcDrinks.preserve();}
    public java.util.function.BiConsumer<org.bukkit.entity.Player,Object> ictShakerUseTick(){return shakerListener==null?null:shakerListener.nativeUseTick();}
    private PressingRecipes pressingRecipes;
    private TapSources tapSources;
    private ict.minesunshineone.tavern.block.behavior.StorageBlockShapes cabinetNative;
    private ict.minesunshineone.tavern.block.PaintingClientShapes paintingClientShapes;
    private ict.minesunshineone.tavern.block.behavior.PaintingShapes paintingShapes;
    public boolean lightShapesReady(){return cabinetNative!=null&&cabinetNative.lightStates()>0;}
    private ict.minesunshineone.tavern.block.entity.CircularRackParticles circularRackParticles;
    private ict.minesunshineone.tavern.block.entity.IncenseParticles incenseParticles;
    public ict.minesunshineone.tavern.block.entity.IncenseParticles incenseParticles(){return incenseParticles;}
    public ict.minesunshineone.tavern.block.entity.CircularRackParticles circularRackParticles(){return circularRackParticles;}
    private ict.minesunshineone.tavern.item.StoolSeats stoolSeats;
    private ict.minesunshineone.tavern.block.behavior.StoolNative stoolNative;
    private ict.minesunshineone.tavern.recipe.CabinetItems cabinetItems;
    public ict.minesunshineone.tavern.recipe.CabinetItems cabinetItems(){return cabinetItems;}
    private volatile MolotovManager molotovs;
    private ict.minesunshineone.tavern.crop.GrapeShapes grapeShapes;
    private ict.minesunshineone.tavern.worldgen.WildVineWorldgen grapeWorldgen;
    public MolotovManager molotovs() { return molotovs; }
    public java.util.function.Consumer<org.bukkit.entity.Projectile> ictMolotovHitHandler() { return isEnabled() && molotovs != null ? molotovs::nativeHit : null; }
    public TapSources tapSources() { return tapSources; }
    public PressingRecipes pressingRecipes() { return pressingRecipes; }
    public CocktailIngredients cocktailIngredients() { return cocktailIngredients; }
    public BarrelRecipes barrelRecipes() { return barrelRecipes; }
    public BarrelFluids barrelFluids() { return barrelFluids; }
    public TavernEffects effects() { return effects; }
    public String namespace() { return "kaleidoscope_tavern"; }
    public String commandName() { return "kt"; }
    private ict.minesunshineone.tavern.compat.SourceDrinkEffectProfiles sourceDrinkEffects;
    @Override protected ict.minesunshineone.kaleidoscope.effect.EffectProfiles.LegacySecondProfile legacySecondProfiles() {
        return sourceDrinkEffects::matches;
    }
    @Override public void onLoad() {
        super.onLoad();
        try {
            sourceDrinkEffects = ict.minesunshineone.tavern.compat.SourceDrinkEffectProfiles.load(
                    getDataFolder().toPath().getParent().resolve("CraftEngine/resources/"+namespace()), getResource("pack.zip"));
        } catch (java.io.IOException error) { throw new IllegalStateException("Cannot read the built-in drink effect schema", error); }
        ict.minesunshineone.kaleidoscope.util.ConsumptionGuards.register(namespace(),getName());
        try{int count=ict.minesunshineone.tavern.compat.GrapeSoilMigration.apply(getDataFolder().toPath().getParent().resolve("CraftEngine/resources/"+namespace()));if(count>0)getLogger().info("Restored source grape soil selectors; original configuration backed up.");}
        catch(java.io.IOException error){throw new IllegalStateException("Cannot migrate grape soils; original configuration retained",error);}
        try{int count=ict.minesunshineone.tavern.compat.ShakerMigration.apply(getDataFolder().toPath().getParent().resolve("CraftEngine/resources/"+namespace()),getResource("pack.zip"));if(count>0)getLogger().info("Migrated "+count+" legacy shaker bindings/recognized consume events; original configurations backed up.");}
        catch(java.io.IOException error){throw new IllegalStateException("Cannot migrate shaker definitions; original configuration preserved",error);}
        try {
            int count=ict.minesunshineone.tavern.compat.BarCabinetMigration.apply(getDataFolder().toPath().getParent().resolve("CraftEngine/resources/"+namespace()),getResource("pack.zip"));
            if(count>0)getLogger().info("Migrated "+count+" base furniture placements/painting definitions; preserved legacy furniture and storage with byte-exact configuration backups.");
        } catch(java.io.IOException error){throw new IllegalStateException("Cannot migrate base furniture placements; original configuration preserved",error);}
        try{int count=ict.minesunshineone.tavern.compat.LightMiningMigration.apply(getDataFolder().toPath().getParent().resolve("CraftEngine/resources/"+namespace()));if(count>0)getLogger().info("Connected native mining for "+count+" lamp definitions; existing events and configuration backups retained.");}
        catch(java.io.IOException error){throw new IllegalStateException("Cannot migrate lamp mining; original configuration retained",error);}
    }
    @Override protected void registerCommands() {
        registerCommand(commandName(),"酒馆配方与管理",java.util.List.of("ktavern"),new io.papermc.paper.command.brigadier.BasicCommand() {
            @Override public void execute(io.papermc.paper.command.brigadier.CommandSourceStack source,String[] args) {executeCommand(source.getSender(),commandName(),args);}
            @Override public java.util.Collection<String> suggest(io.papermc.paper.command.brigadier.CommandSourceStack source,String[] args) {return completeCommand(source.getSender(),args);}
        });
    }
    @Override protected java.util.Set<String> additionalStations() { return java.util.Set.of("barrel", "pressing_tub"); }
    @Override protected void additionalStatus(org.bukkit.command.CommandSender sender) {
        long drinks = net.momirealms.craftengine.bukkit.api.CraftEngineBlocks.loadedBlocks().values().stream()
                .filter(block -> block.defaultState().behavior().getFirst(DrinkBehavior.class) != null).count();
        sender.sendMessage("CE酒桶配方=" + barrelRecipes.all().size() + ", 压汁桶配方=" + pressingRecipes.all().size() + ", 已加载饮品/容器方块=" + drinks);
        if (grapeWorldgen != null) sender.sendMessage("葡萄自然生成配置=" + grapeWorldgen.profileCount() + ", 原生树记录=" + grapeWorldgen.boundTreeCount() + ", 就绪=" + grapeWorldgen.generationReady());
        if (cabinetNative != null) sender.sendMessage("灯串原生轮廓绑定="+cabinetNative.lightStates()+"状态；持续挖掘就绪="+(lightMining!=null&&lightMining.ready()));
    }
    @Override protected java.util.List<String> additionalRecipeDescriptions(String station) {
        var descriptions = new java.util.ArrayList<String>();
        if (pressingRecipes != null && (station.equals("all") || station.equals("pressing_tub"))) descriptions.addAll(pressingRecipes.all().stream()
                .map(recipe -> "pressing_tub: " + String.join("/", recipe.ingredients()) + " ×1 → " + recipe.fluid() + " " + recipe.amount() + " mB；跳踩压汁，满1000 mB后用容器取出").toList());
        if (barrelRecipes != null && (station.equals("all") || station.equals("barrel"))) descriptions.addAll(barrelRecipes.all().stream().map(recipe -> "barrel: " + recipe.fluid() + " 4000 mB + "
                + String.join(" + ", recipe.ingredients().stream().map(group -> String.join("/", group)).toList())
                + " → " + recipe.result() + " ×最少一槽数量（纯液体为16）；出酒容器=" + String.join("/", recipe.carriers())).toList());
        return java.util.List.copyOf(descriptions);
    }
    public WorkstationController createController(BlockEntity entity, String station) {
        return switch (station) {
            case "pressing_tub" -> new PressingTubController(entity, this);
            case "barrel" -> new BarrelController(entity, this);
            case "shaker" -> new ShakerController(entity, this);
            case "tap" -> new TapController(entity, this);
            default -> new WorkstationController(entity, this, station);
        };
    }

    @Override
    public void onEnable() {
        var content=getDataFolder().toPath().getParent().resolve("CraftEngine/resources/"+namespace());
        try{int labels=ict.minesunshineone.tavern.compat.ItemLabels.migrate(content,getResource("pack.zip"));if(labels>0)getLogger().info("Filled "+labels+" missing item labels/use components; custom names/configuration backups retained.");}
        catch(java.io.IOException error){getLogger().log(java.util.logging.Level.WARNING,"Cannot migrate item labels; original configuration retained",error);}
        try{int count=ict.minesunshineone.kaleidoscope.util.ConsumptionGuards.apply(content,java.util.Set.of(namespace()),namespace());if(count>0)getLogger().info("Protected "+count+" Tavern consumables with CE provider guards; original files backed up.");}
        catch(java.io.IOException error){throw new IllegalStateException("Cannot migrate Tavern consumption guards; original configuration retained",error);}
        super.onEnable();
        getServer().getPluginManager().registerEvents(new ict.minesunshineone.tavern.recipe.TavernRecipeDiscovery(this),this);
        new ict.minesunshineone.tavern.compat.ItemLabels(this).start();
        chalkboards=new ict.minesunshineone.tavern.block.entity.Chalkboards(this);
        textBoards=new ict.minesunshineone.tavern.block.entity.TextBoards(this);
        net.momirealms.craftengine.core.entity.furniture.behavior.FurnitureBehaviors.register(Key.of("kaleidoscope_tavern:text_board"),(definition,section)->textBoards.template(definition));
        net.momirealms.craftengine.core.loot.entry.LootEntryContainers.register(Key.of("kaleidoscope_tavern:text_board"),ict.minesunshineone.tavern.block.entity.TextBoards.Drops::new);
        BlockBehaviors.register(Key.of("kaleidoscope_tavern:board_anchor"),(block,section)->new ict.minesunshineone.tavern.block.behavior.BoardAnchorBehavior(block));
        net.momirealms.craftengine.core.loot.entry.LootEntryContainers.register(Key.of("kaleidoscope_tavern:board_anchor"),ict.minesunshineone.tavern.block.entity.BoardAnchorDrops::new);
        getServer().getPluginManager().registerEvents(new ict.minesunshineone.tavern.block.behavior.BoardAnchorEvents(),this);
        net.momirealms.craftengine.core.entity.furniture.behavior.FurnitureBehaviors.register(Key.of("kaleidoscope_tavern:chalkboard"),(definition,section)->chalkboards.template(definition));
        net.momirealms.craftengine.core.loot.entry.LootEntryContainers.register(Key.of("kaleidoscope_tavern:chalkboard_group"),ict.minesunshineone.tavern.block.entity.Chalkboards.Drops::new);
        getServer().getPluginManager().registerEvents(chalkboards,this);
        cabinetItems=new ict.minesunshineone.tavern.recipe.CabinetItems(this);CraftEngine.instance().packManager().registerConfigSectionParser(cabinetItems);
        BlockBehaviors.register(Key.of("kaleidoscope_tavern:bar_cabinet"),(block,section)->new ict.minesunshineone.tavern.block.behavior.BarCabinetBehavior(block,this,section));
        BlockBehaviors.register(Key.of("kaleidoscope_tavern:cellar_cabinet"),(block,section)->new ict.minesunshineone.tavern.block.behavior.CellarCabinetBehavior(block,this,section));
        circularRackParticles=new ict.minesunshineone.tavern.block.entity.CircularRackParticles(this);getServer().getPluginManager().registerEvents(circularRackParticles,this);
        BlockBehaviors.register(Key.of("kaleidoscope_tavern:bottle_rack"),(block,section)->new ict.minesunshineone.tavern.block.behavior.BottleRackBehavior(block,this,section));
        BlockBehaviors.register(Key.of("kaleidoscope_tavern:glassware_holder"),(block,section)->new ict.minesunshineone.tavern.block.behavior.GlasswareHolderBehavior(block,this));
        cabinetNative=new ict.minesunshineone.tavern.block.behavior.StorageBlockShapes();getServer().getPluginManager().registerEvents(cabinetNative,this);
        stoolSeats=new ict.minesunshineone.tavern.item.StoolSeats(this);getServer().getPluginManager().registerEvents(stoolSeats,this);
        incenseParticles=new ict.minesunshineone.tavern.block.entity.IncenseParticles(this);getServer().getPluginManager().registerEvents(incenseParticles,this);
        ict.minesunshineone.tavern.block.entity.IncenseController.validate();
        BlockBehaviors.register(Key.of("kaleidoscope_tavern:stool"),(block,section)->new ict.minesunshineone.tavern.block.behavior.StoolBehavior(block,stoolSeats,section));
        BlockBehaviors.register(Key.of("kaleidoscope_tavern:sofa"),(block,section)->{var sofa=new ict.minesunshineone.tavern.block.behavior.SofaBehavior(block,stoolSeats,section);connectionUpdates.add(sofa.connectionUpdates());return sofa;});
        BlockBehaviors.register(Key.of("kaleidoscope_tavern:bar_counter"),(block,section)->{var counter=new ict.minesunshineone.tavern.block.behavior.BarCounterBehavior(block,this);connectionUpdates.add(counter);return counter;});
        BlockBehaviors.register(Key.of("kaleidoscope_tavern:stepladder"),ict.minesunshineone.tavern.block.behavior.StepladderBehavior::new);
        BlockBehaviors.register(Key.of("kaleidoscope_tavern:table"),(block,section)->{var table=new ict.minesunshineone.tavern.block.behavior.TableBehavior(block,this);connectionUpdates.add(table);return table;});
        getServer().getPluginManager().registerEvents(new org.bukkit.event.Listener(){
            @org.bukkit.event.EventHandler(priority=org.bukkit.event.EventPriority.MONITOR)
            public void reload(net.momirealms.craftengine.bukkit.api.event.CraftEngineReloadEvent event){connectionUpdates.removeIf(behavior->{behavior.clearPending(true);return !behavior.currentDefinition();});}
        },this);
        BlockBehaviors.register(Key.of("kaleidoscope_tavern:pendant_lamp"),ict.minesunshineone.tavern.block.behavior.PendantLampBehavior::new);
        BlockBehaviors.register(Key.of("kaleidoscope_tavern:incense"),(block,section)->new ict.minesunshineone.tavern.block.behavior.IncenseBehavior(block,this,section));
        stoolNative=new ict.minesunshineone.tavern.block.behavior.StoolNative();getServer().getPluginManager().registerEvents(stoolNative,this);
        BlockBehaviors.register(Key.of("kaleidoscope_tavern:trellis"), ict.minesunshineone.tavern.block.behavior.TrellisBehavior::new);
        BlockBehaviors.register(Key.of("kaleidoscope_tavern:grape_crop"), ict.minesunshineone.tavern.block.behavior.GrapeCropBehavior::new);
        BlockBehaviors.register(Key.of("kaleidoscope_tavern:wild_grapevine"), ict.minesunshineone.tavern.block.behavior.WildGrapevineBehavior::new);
        grapeShapes = new ict.minesunshineone.tavern.crop.GrapeShapes();
        getServer().getPluginManager().registerEvents(grapeShapes, this);
        BlockBehaviors.register(Key.of("kaleidoscope_tavern:source_painting"), ict.minesunshineone.tavern.block.behavior.PaintingBlockBehavior::new);
        paintingShapes = new ict.minesunshineone.tavern.block.behavior.PaintingShapes();
        getServer().getPluginManager().registerEvents(paintingShapes, this);
        paintingClientShapes = new ict.minesunshineone.tavern.block.PaintingClientShapes(this);
        getServer().getPluginManager().registerEvents(paintingClientShapes, this);
        shapeUnload=new ict.minesunshineone.kaleidoscope.block.NativeShapeUnload(()->{if(lightMining!=null)lightMining.suspend();},cabinetNative::close,stoolNative::close,grapeShapes::close,paintingShapes::close);
        grapeWorldgen = new ict.minesunshineone.tavern.worldgen.WildVineWorldgen(this);
        CraftEngine.instance().packManager().registerConfigSectionParser(grapeWorldgen);
        getServer().getPluginManager().registerEvents(grapeWorldgen, this);
        grapeWorldgen.install();
        BlockBehaviors.register(Key.of("kaleidoscope_tavern:string_lights"), (block, section) -> new ict.minesunshineone.tavern.block.behavior.StringLightsBehavior(block));
        net.momirealms.craftengine.core.entity.furniture.behavior.FurnitureBehaviors.register(Key.of("kaleidoscope_tavern:string_lights"),
                (definition, section) -> new ict.minesunshineone.tavern.block.behavior.StringLightsFurniture(definition, this));
        ItemBehaviors.register(Key.of("kaleidoscope_tavern:string_lights"), (pack, path, id, section) -> new ict.minesunshineone.tavern.item.StringLightsItemBehavior(this,
                net.momirealms.craftengine.bukkit.item.behavior.FurnitureItemBehavior.FACTORY.create(pack, path, id, section)));
        ItemBehaviors.register(Key.of("kaleidoscope_tavern:sandwich_board"),(pack,path,id,section)->new ict.minesunshineone.tavern.item.SandwichBoardItemBehavior(this,net.momirealms.craftengine.bukkit.item.behavior.FurnitureItemBehavior.FACTORY.create(pack,path,id,section)));
        getServer().getPluginManager().registerEvents(new ict.minesunshineone.tavern.block.behavior.StringLightsEvents(), this);
        lightMining=new ict.minesunshineone.tavern.item.StringLightMining(this);
        wornLights=new ict.minesunshineone.tavern.item.WornStringLights(this);wornLights.start();
        BlockBehaviors.register(Key.of("kaleidoscope_tavern:barrel"), (block, section) -> new BarrelBehavior(block, this));
        BlockBehaviors.register(Key.of("kaleidoscope_tavern:drink"), (block, section) -> new DrinkBehavior(block, this, section.getInt("max_count", 1), section.getBoolean("bottled", false),
                section.getString("stored_item", ""), section.getBoolean("populate_default", true)));
        BlockBehaviors.register(Key.of("kaleidoscope_tavern:pressing_tub"), (block, section) -> new PressingTubBehavior(block, this));
        BlockBehaviors.register(Key.of("kaleidoscope_tavern:tap"), (block, section) -> new TapBehavior(block, this));
        ItemBehaviors.register(Key.of("kaleidoscope_tavern:drink"), (pack, path, id, section) -> new DrinkItemBehavior(section.getNonNullIdentifier("block"), section.getBoolean("drinkable", true)));
        ItemBehaviors.register(Key.of("kaleidoscope_tavern:shaker"), (pack, path, id, section) -> new ShakerItemBehavior(section.getNonNullIdentifier("block"), this));
        getServer().getPluginManager().registerEvents(new BarrelEvents(), this);
        getServer().getPluginManager().registerEvents(new DrinkEvents(this), this);
        getServer().getPluginManager().registerEvents(new VanillaBottleListener(this), this);
        bottleDispenser=new ict.minesunshineone.tavern.block.dispenser.BottleDispenser(this);
        getServer().getPluginManager().registerEvents(new PressingTubEvents(), this);
        pressingTubDispenser = new PressingTubDispenser(this);
        effects = new TavernEffects(this);
        effects.start();
        barrelRecipes = new BarrelRecipes(this);
        barrelFluids = new BarrelFluids(this);
        cocktailIngredients = new CocktailIngredients(this);
        pressingRecipes = new PressingRecipes(this);
        tapSources = new TapSources(this);
        CraftEngine.instance().packManager().registerConfigSectionParser(barrelRecipes);
        CraftEngine.instance().packManager().registerConfigSectionParser(barrelFluids);
        CraftEngine.instance().packManager().registerConfigSectionParser(cocktailIngredients);
        CraftEngine.instance().packManager().registerConfigSectionParser(pressingRecipes);
        CraftEngine.instance().packManager().registerConfigSectionParser(tapSources);
        drinkTooltips=new DrinkTooltips(this);
        shakerListener = new ShakerListener(this);
        drinkReturns = new ict.minesunshineone.tavern.item.DrinkReturns(this);
        foodReturns = new ict.minesunshineone.kaleidoscope.util.DeferredItemReturns(this,getDataFolder().toPath().resolve("pending-food-containers-v1.tsv"));
        getServer().getPluginManager().registerEvents(shakerListener, this);
        shakerOverlay=new ict.minesunshineone.tavern.item.ShakerOverlay(this);shakerOverlay.start();
        TavernListener listener = new TavernListener(this);
        registerNativeConsumption(listener::consume);
        npcDrinks=new ict.minesunshineone.tavern.item.NpcDrinkConsumption(this);npcDrinks.install();
        molotovs = new MolotovManager(this);
        molotovs.start();
        getServer().getPluginManager().registerEvents(new MolotovListener(this), this);
    }

    @Override public void onDisable() {
        try (var unload=shapeUnload;var nativeCabinets=cabinetNative;var nativeStools=stoolNative;var nativePaintings=paintingShapes;var seats=stoolSeats;var rackParticles=circularRackParticles;
             var clientPaintings=paintingClientShapes;var effectSystems=effects;var npcDrinkBridge=npcDrinks;var shaker=shakerListener;var bottleActions=bottleDispenser;var pressingActions=pressingTubDispenser;var shakerHud=shakerOverlay;var projectiles=molotovs;var vines=grapeShapes;var worldgen=grapeWorldgen;
             var items=cabinetItems;var worn=wornLights;var chalk=chalkboards;var tips=drinkTooltips;var mining=lightMining;var incense=incenseParticles;var text=textBoards) {
            try{connectionUpdates.forEach(behavior->behavior.clearPending(false));}finally{connectionUpdates.clear();}
            // Every scope must close even when an earlier native reset fails.
        } finally {super.onDisable();}
    }
}
