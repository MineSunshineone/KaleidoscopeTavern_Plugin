package ict.minesunshineone.tavern.item;

import java.util.function.BooleanSupplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerPlayerGameMode;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.momirealms.craftengine.bukkit.api.BukkitAdaptor;
import net.momirealms.craftengine.bukkit.util.*;
import net.momirealms.craftengine.core.entity.player.InteractionResult;
import net.momirealms.craftengine.core.world.context.InteractEntityContext;
import org.bukkit.*;
import org.bukkit.entity.Player;

/** Use the real lamp/board block through native/Paper/CE rules, without a temporary replacement block. */
public final class LightBlockInteraction {
    private LightBlockInteraction(){ }
    private static final class Frame implements AutoCloseable {
        final ServerPlayerGameMode mode;
        final boolean interactResult,firedInteract;
        final BlockPos interactPosition;
        final InteractionHand interactHand;
        final ItemStack interactItemStack;
        Frame(ServerPlayerGameMode mode){
            this.mode=mode;
            interactResult=mode.interactResult;
            firedInteract=mode.firedInteract;
            interactPosition=mode.interactPosition;
            interactHand=mode.interactHand;
            interactItemStack=mode.interactItemStack;
        }
        @Override public void close(){
            mode.interactResult=interactResult;
            mode.firedInteract=firedInteract;
            mode.interactPosition=interactPosition;
            mode.interactHand=interactHand;
            mode.interactItemStack=interactItemStack;
        }
    }
    static InteractionResult forward(ServerPlayer actor,Level level,BlockHitResult hit,InteractionHand hand,BooleanSupplier valid,BooleanSupplier handled){
        if(!valid.getAsBoolean()||handled.getAsBoolean())return InteractionResult.FAIL;
        ServerPlayerGameMode mode=actor.gameMode;
        try(var scope=new Frame(mode)){
            mode.interactResult=false;mode.firedInteract=false;
            ItemStack held=actor.getItemInHand(hand);
            net.minecraft.world.InteractionResult result=mode.useItemOn(actor,level,held,hand,hit);
            if(mode.interactResult||net.minecraft.world.InteractionResult.FAIL.equals(result))return InteractionResult.FAIL;
            if(result.consumesAction()||handled.getAsBoolean())return InteractionResult.SUCCESS_AND_CANCEL;
            if(!valid.getAsBoolean())return InteractionResult.FAIL;
            held=actor.getItemInHand(hand);
            if(!held.isEmpty()){
                result=mode.useItem(actor,level,held,hand);
                if(net.minecraft.world.InteractionResult.FAIL.equals(result))return InteractionResult.FAIL;
                if(result.consumesAction()||handled.getAsBoolean())return InteractionResult.SUCCESS_AND_CANCEL;
            }
            return InteractionResult.PASS;
        }
    }
    public static InteractionResult interact(InteractEntityContext context,Location anchor,BooleanSupplier valid){
        if(context.getPlayer()==null)return InteractionResult.FAIL;var viewer=context.getPlayer();var player=(Player)viewer.platformPlayer();var face=context.getClickedFace();
        if(player.isHandRaised()||BukkitItemUtils.isDebugStick(context.getItem()))return InteractionResult.FAIL;
        var adjacent=anchor.clone().add(face.stepX(),face.stepY(),face.stepZ());var world=anchor.getWorld();
        var center=new net.momirealms.craftengine.core.world.Vec3d(anchor.getBlockX()+.5,anchor.getBlockY()+.5,anchor.getBlockZ()+.5);
        if(player.getWorld()!=world||!LightWaterInteraction.permitted(player,anchor)||adjacent.getBlockY()<world.getMinHeight()||adjacent.getBlockY()>=world.getMaxHeight()
            ||!viewer.canInteractPoint(center,1)||!world.isChunkLoaded(adjacent.getBlockX()>>4,adjacent.getBlockZ()>>4)||!Bukkit.isOwnedByCurrentRegion(adjacent)||!valid.getAsBoolean())return InteractionResult.FAIL;
        var at=context.getClickLocation();
        BlockPos position=new BlockPos(anchor.getBlockX(),anchor.getBlockY(),anchor.getBlockZ());
        BlockHitResult hit=new BlockHitResult(new Vec3(at.x,at.y,at.z),(Direction)DirectionUtils.toNMSDirection(face),position,false);
        return forward((ServerPlayer)BukkitAdaptor.adapt(player).minecraftEntity(),(Level)BukkitAdaptor.adapt(world).minecraftWorld(),hit,
            context.getHand()==net.momirealms.craftengine.core.entity.player.InteractionHand.MAIN_HAND?InteractionHand.MAIN_HAND:InteractionHand.OFF_HAND,
            ()->player.getWorld()==world&&Bukkit.isOwnedByCurrentRegion(player)&&Bukkit.isOwnedByCurrentRegion(anchor)&&viewer.canInteractPoint(center,1)&&!player.isHandRaised()&&valid.getAsBoolean(),viewer::hasInteractionInThisTick);
    }
}
