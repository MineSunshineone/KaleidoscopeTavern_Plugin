package ict.minesunshineone.tavern.item;

import ict.minesunshineone.kaleidoscope.util.PreparedPlayerOutput;
import ict.minesunshineone.kaleidoscope.util.ItemReturnLedger;
import ict.minesunshineone.tavern.plugin.KaleidoscopeTavernPlugin;
import java.io.IOException;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.player.*;
import org.bukkit.inventory.ItemStack;

public final class DrinkReturns implements Listener {
    private final KaleidoscopeTavernPlugin plugin;
    private final ItemReturnLedger ledger;
    private final long activation;
    private final Set<UUID> scheduled=ConcurrentHashMap.newKeySet();
    public DrinkReturns(KaleidoscopeTavernPlugin plugin){
        this.plugin=plugin;activation=plugin.activation();
        try{ledger=new ItemReturnLedger(plugin.getDataFolder().toPath().resolve("pending-glassware-v1.tsv"));}
        catch(IOException failure){throw new IllegalStateException("Cannot load pending glassware; original data retained",failure);}
        Bukkit.getPluginManager().registerEvents(this,plugin);for(var player:Bukkit.getOnlinePlayers())retry(player);
    }
    public void remember(UUID ticket,UUID player,byte[] item){
        try{ledger.remember(ticket,player,item);}catch(IOException failure){plugin.getLogger().log(Level.SEVERE,"Glassware return remains in memory but could not be saved for "+player,failure);}
    }
    public void retry(Player player){
        UUID id=player.getUniqueId();if(!active()||ledger.first(id)==null||!scheduled.add(id))return;
        try{if(player.getScheduler().run(plugin,task->{try{claim(player);}finally{scheduled.remove(id);}},()->scheduled.remove(id))==null)scheduled.remove(id);}
        catch(RuntimeException failure){scheduled.remove(id);throw failure;}
    }
    private boolean active(){return plugin.isEnabled()&&plugin.activation()==activation;}
    private void claim(Player player){
        var entry=ledger.first(player.getUniqueId());if(entry==null||!active()||!Bukkit.isOwnedByCurrentRegion(player))return;
        try{
            var item=ItemStack.deserializeBytes(entry.item());if(item.isEmpty())throw new IllegalArgumentException("Empty saved glassware");
            PreparedPlayerOutput.claim(player,List.of(item),plugin,()->active()&&ledger.contains(entry),()->{
                try{return active()&&ledger.acknowledge(entry);}catch(IOException failure){throw new IllegalStateException("Cannot acknowledge glassware return; delivery rolled back",failure);}
            });
        }catch(RuntimeException failure){plugin.getLogger().log(Level.WARNING,"Glassware return retained for "+player.getUniqueId(),failure);}
    }
    @EventHandler public void join(PlayerJoinEvent event){retry(event.getPlayer());}
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true) public void interact(PlayerInteractEvent event){retry(event.getPlayer());}
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true) public void held(PlayerItemHeldEvent event){retry(event.getPlayer());}
}
