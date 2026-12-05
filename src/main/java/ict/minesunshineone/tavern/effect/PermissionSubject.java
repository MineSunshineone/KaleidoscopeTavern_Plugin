package ict.minesunshineone.tavern.effect;

import org.bukkit.*;
import org.bukkit.entity.Player;
import org.bukkit.inventory.*;
import org.bukkit.permissions.*;
import java.lang.reflect.Proxy;
import java.util.*;
import java.util.function.Consumer;

/** Read-only permission subject captured on the player owner; never used as a damage entity. */
final class PermissionSubject {
    private PermissionSubject(){ }
    static Player capture(Player player,Location origin,Consumer<RuntimeException> errors){
        if(!Bukkit.isOwnedByCurrentRegion(player))throw new IllegalStateException("Permission snapshot requires the player owner");
        var values=new HashMap<String,Boolean>();for(var entry:player.getEffectivePermissions())values.put(entry.getPermission().toLowerCase(Locale.ROOT),entry.getValue());
        var defaults=new HashMap<String,PermissionDefault>();for(var entry:Bukkit.getPluginManager().getPermissions())defaults.put(entry.getName().toLowerCase(Locale.ROOT),entry.getDefault());
        String name=player.getName();UUID id=player.getUniqueId();int entityId=player.getEntityId();boolean op=player.isOp(),sneaking=player.isSneaking();GameMode mode=player.getGameMode();Location point=origin.clone();
        var inventory=player.getInventory();ItemStack[] contents=copy(inventory.getContents()),storage=copy(inventory.getStorageContents()),armor=copy(inventory.getArmorContents()),extra=copy(inventory.getExtraContents());int selected=inventory.getHeldItemSlot(),maximum=inventory.getMaxStackSize();ItemStack main=inventory.getItemInMainHand().clone(),off=inventory.getItemInOffHand().clone();
        var snapshot=new Player[1];var items=(PlayerInventory)Proxy.newProxyInstance(PermissionSubject.class.getClassLoader(),new Class<?>[]{PlayerInventory.class},(proxy,method,args)->switch(method.getName()){
            case "getItemInMainHand","getItemInHand"->main.clone();case "getItemInOffHand"->off.clone();case "getHeldItemSlot"->selected;
            case "getContents"->copy(contents);case "getStorageContents"->copy(storage);case "getArmorContents"->copy(armor);case "getExtraContents"->copy(extra);case "getSize"->contents.length;case "getMaxStackSize"->maximum;case "getHolder"->snapshot[0];case "getType"->org.bukkit.event.inventory.InventoryType.PLAYER;
            case "getHelmet"->item(armor,3);case "getChestplate"->item(armor,2);case "getLeggings"->item(armor,1);case "getBoots"->item(armor,0);
            case "getItem"->{if(args[0] instanceof Integer slot)yield item(contents,slot);yield switch((EquipmentSlot)args[0]){case HAND->main.clone();case OFF_HAND->off.clone();case HEAD->item(armor,3);case CHEST->item(armor,2);case LEGS->item(armor,1);case FEET->item(armor,0);default->throw unsupported(errors,"Permission snapshot has no "+args[0]+" equipment slot");};}
            case "toString"->"Permission inventory snapshot";case "hashCode"->System.identityHashCode(proxy);case "equals"->proxy==args[0];
            default->throw unsupported(errors,"Permission provider requested mutable/unsupported inventory operation: "+method.getName());
        });
        snapshot[0]=(Player)Proxy.newProxyInstance(PermissionSubject.class.getClassLoader(),new Class<?>[]{Player.class},(proxy,method,args)->switch(method.getName()){
            case "getUniqueId"->id;case "getName"->name;case "getEntityId"->entityId;case "getType"->org.bukkit.entity.EntityType.PLAYER;case "getWorld"->point.getWorld();case "getServer"->Bukkit.getServer();case "getInventory"->items;case "getGameMode"->mode;
            case "getLocation"->{if(args!=null&&args.length==1){if(args[0]==null)yield null;Location into=(Location)args[0];into.setWorld(point.getWorld());into.setX(point.getX());into.setY(point.getY());into.setZ(point.getZ());into.setYaw(point.getYaw());into.setPitch(point.getPitch());yield into;}yield point.clone();}
            case "isOp"->op;case "isSneaking"->sneaking;case "isOnline","isValid"->true;case "isDead"->false;case "getPlayer"->proxy;
            case "hasPermission"->{String key=(args[0] instanceof Permission permission?permission.getName():(String)args[0]).toLowerCase(Locale.ROOT);PermissionDefault fallback=args[0] instanceof Permission permission?permission.getDefault():defaults.getOrDefault(key,Permission.DEFAULT_PERMISSION);yield values.getOrDefault(key,fallback.getValue(op));}
            case "isPermissionSet"->values.containsKey((args[0] instanceof Permission permission?permission.getName():(String)args[0]).toLowerCase(Locale.ROOT));
            case "getEffectivePermissions"->{var result=new HashSet<PermissionAttachmentInfo>();values.forEach((key,value)->result.add(new PermissionAttachmentInfo((Permissible)proxy,key,null,value)));yield Set.copyOf(result);}
            case "toString"->"Permission subject "+id;case "hashCode"->id.hashCode();case "equals"->proxy==args[0];
            default->throw unsupported(errors,"Permission provider requested mutable/unsupported player operation: "+method.getName());
        });return snapshot[0];
    }
    private static ItemStack[] copy(ItemStack[] items){var result=items.clone();for(int i=0;i<result.length;i++)if(result[i]!=null)result[i]=result[i].clone();return result;}
    private static ItemStack item(ItemStack[] items,int index){if(index<0||index>=items.length)throw new IndexOutOfBoundsException(index);return items[index]==null?null:items[index].clone();}
    private static UnsupportedOperationException unsupported(Consumer<RuntimeException> errors,String message){var error=new UnsupportedOperationException(message);errors.accept(error);return error;}
}
