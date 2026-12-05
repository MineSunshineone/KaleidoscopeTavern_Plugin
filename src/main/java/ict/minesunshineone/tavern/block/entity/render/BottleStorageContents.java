package ict.minesunshineone.tavern.block.entity.render;

import ict.minesunshineone.kaleidoscope.block.entity.render.ItemDisplaySlots;
import ict.minesunshineone.tavern.block.entity.BottleStorageKind;
import ict.minesunshineone.tavern.plugin.KaleidoscopeTavernPlugin;
import net.momirealms.craftengine.core.util.*;
import net.momirealms.craftengine.core.world.BlockPos;
import org.bukkit.inventory.ItemStack;
import org.joml.*;
import java.util.*;

public final class BottleStorageContents {
    public final ItemDisplaySlots display;
    private final CabinetDisplayModels models;
    private final BottleStorageKind kind;
    public BottleStorageContents(KaleidoscopeTavernPlugin plugin,BlockPos pos,Key profile,BottleStorageKind kind){this.kind=kind;display=new ItemDisplaySlots(plugin,pos,kind.slots);models=new CabinetDisplayModels(plugin,profile);}
    public void invalidate(){models.clear();}
    public void rebuild(ItemStack[] items,Direction facing) {
        var frame=new ArrayList<ItemDisplaySlots.Draw>();
        for(int slot=0;slot<kind.slots;slot++) {
            var item=items[slot].isEmpty()?null:models.get(items[slot]);if(item==null){frame.add(null);continue;}
            var layout=kind.layout(facing,slot);
            frame.add(new ItemDisplaySlots.Draw(new ItemDisplaySlots.Appearance(item,new Vector3f(layout.scale()),new Quaternionf().rotateY(layout.yaw()).rotateX(layout.pitch()),(byte)0,-1),new Vector3f(layout.x(),layout.y(),layout.z())));
        }
        display.publish(frame);
    }
}
