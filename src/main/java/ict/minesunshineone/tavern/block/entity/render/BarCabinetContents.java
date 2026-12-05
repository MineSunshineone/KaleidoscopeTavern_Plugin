package ict.minesunshineone.tavern.block.entity.render;

import ict.minesunshineone.kaleidoscope.block.entity.render.ItemDisplaySlots;
import ict.minesunshineone.tavern.plugin.KaleidoscopeTavernPlugin;
import ict.minesunshineone.tavern.block.entity.BarCabinetRules;
import net.momirealms.craftengine.core.util.*;
import net.momirealms.craftengine.core.world.BlockPos;
import org.bukkit.inventory.ItemStack;
import java.util.*;

public final class BarCabinetContents {
    public final ItemDisplaySlots display;
    private final CabinetDisplayModels models;
    public BarCabinetContents(KaleidoscopeTavernPlugin plugin,BlockPos pos,Key profile){models=new CabinetDisplayModels(plugin,profile);display=new ItemDisplaySlots(plugin,pos,2);}
    public void invalidate(){models.clear();}
    public void rebuild(ItemStack[] items,boolean wide,Direction facing) {
        var draws=new ArrayList<ItemDisplaySlots.Draw>();
        for(int slot=0;slot<2;slot++) {
            var parts=items[slot].isEmpty()||wide&&slot==1?List.<CabinetDisplayModels.Part>of():models.parts(items[slot]);
            var layout=BarCabinetRules.layout(facing,slot,wide);
            for(var part:parts) {
                var pose=part.pose().in(layout);
                draws.add(new ItemDisplaySlots.Draw(new ItemDisplaySlots.Appearance(part.item(),pose.scale(),pose.rotation(),pose.context(),pose.brightness()),pose.offset()));
            }
        }
        display.publish(draws);
    }
}
