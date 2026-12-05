package ict.minesunshineone.tavern.block.entity;

import java.util.function.BooleanSupplier;
import org.bukkit.Bukkit;
import org.bukkit.entity.Item;
import org.bukkit.inventory.ItemStack;

/** Leave a consumed empty item for its native tick: removal events run after every source commits. */
final class TapTransfers {
    private TapTransfers(){ }
    static boolean charge(Item item,ItemStack before,BooleanSupplier ready,BooleanSupplier commit){
        if(before.isEmpty()||!matches(item,before))return false;var location=item.getLocation();
        if(!ready.getAsBoolean()||!matches(item,before)||!location.equals(item.getLocation()))return false;
        var after=before.asQuantity(before.getAmount()-1);boolean done=false;
        try{
            item.setItemStack(after);
            if(!matches(item,after)||!location.equals(item.getLocation())||!ready.getAsBoolean()||!matches(item,after)||!location.equals(item.getLocation()))return false;
            done=commit.getAsBoolean();return done;
        }finally{
            if(!done&&Bukkit.isOwnedByCurrentRegion(item)&&item.isValid()&&same(item.getItemStack(),after))item.setItemStack(before);
        }
    }
    private static boolean matches(Item item,ItemStack expected){return Bukkit.isOwnedByCurrentRegion(item)&&item.isValid()&&same(item.getItemStack(),expected);}
    private static boolean same(ItemStack first,ItemStack second){return first.isEmpty()&&second.isEmpty()||first.equals(second);}
}
