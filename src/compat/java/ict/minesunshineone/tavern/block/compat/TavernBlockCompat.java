package ict.minesunshineone.tavern.block.compat;

import ict.minesunshineone.tavern.block.BlockCompatBridge;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.reflect.Method;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.momirealms.craftengine.core.util.VersionHelper;
import net.momirealms.craftengine.proxy.bukkit.craftbukkit.entity.CraftEntityProxy;
import net.momirealms.craftengine.proxy.minecraft.core.HolderProxy;
import net.momirealms.craftengine.proxy.minecraft.world.entity.EntityTypesProxy;
import net.momirealms.craftengine.proxy.minecraft.world.level.LevelReaderProxy;
import org.bukkit.Bukkit;
import org.bukkit.craftbukkit.entity.CraftEntity;
import org.bukkit.craftbukkit.entity.CraftPlayer;
import org.bukkit.craftbukkit.event.CraftEventFactory;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.CreatureSpawnEvent;

/**
 * Multi-version (1.21.1-26.3) NMS/CraftBukkit bridge for tavern blocks and custom seats.
 */
public final class TavernBlockCompat implements BlockCompatBridge {
    private static volatile MethodHandle projectileMayInteractHandle;

    public TavernBlockCompat() { }

    @Override
    public boolean projectileMayInteract(Object nmsLevel, Object nmsProjectile, int x, int y, int z) {
        BlockPos pos = new BlockPos(x, y, z);
        if (VersionHelper.isOrAbove1_21_4) {
            return ((Projectile) nmsProjectile).mayInteract((ServerLevel) nmsLevel, pos);
        }
        try {
            MethodHandle handle = projectileMayInteractHandle;
            if (handle == null) {
                Method method = Projectile.class.getMethod("mayInteract", Level.class, BlockPos.class);
                handle = MethodHandles.publicLookup().unreflect(method);
                projectileMayInteractHandle = handle;
            }
            return (boolean) handle.invoke((Projectile) nmsProjectile, (Level) nmsLevel, pos);
        } catch (Throwable error) {
            if (error instanceof Error err) {
                throw err;
            }
            throw new IllegalStateException("Cannot invoke Projectile.mayInteract", error);
        }
    }

    @Override
    public boolean shouldDestroyRemovalReason(Entity entity) {
        net.minecraft.world.entity.Entity.RemovalReason reason =
                ((net.minecraft.world.entity.Entity) CraftEntityProxy.INSTANCE.getEntity(entity)).getRemovalReason();
        return reason != null && reason.shouldDestroy();
    }

    @Override
    public int[] dyeTextColors() {
        int[] result = new int[16];
        for (DyeColor value : DyeColor.values()) {
            result[value.ordinal()] = value.getTextColor();
        }
        return result;
    }

    @Override
    public Class<?> livingEntityClass() {
        return LivingEntity.class;
    }

    @Override
    public float biomeBaseTemperature(Object level, Object blockPos) {
        Biome biome = (Biome) HolderProxy.INSTANCE.value(LevelReaderProxy.INSTANCE.getBiome(level, blockPos));
        return biome.getBaseTemperature();
    }

    @Override
    public boolean handleBlockSpreadEvent(Object level, Object sourcePos, Object targetPos, Object nmsBlockState, int flags) {
        return CraftEventFactory.handleBlockSpreadEvent(
                (LevelAccessor) level, (BlockPos) sourcePos, (BlockPos) targetPos, (BlockState) nmsBlockState, flags);
    }

    @Override
    public Entity mountWetSofaSeat(Player player, double x, int y, double z, float yaw, double seatedFeetY) {
        var rider = ((CraftPlayer) player).getHandle();
        if (!(((net.minecraft.world.entity.Entity) rider).level() instanceof ServerLevel level) || rider.isPassenger()) {
            return null;
        }
        WetSofaSeatEntity seat = new WetSofaSeatEntity(level, y);
        seat.setPos(x, y + seatedFeetY + .6, z);
        seat.setYRot(yaw);
        seat.setXRot(0);
        Entity entity = seat.getBukkitEntity();
        entity.setPersistent(false);
        if (!level.addFreshEntity(seat, CreatureSpawnEvent.SpawnReason.CUSTOM)) {
            return null;
        }
        if (entity.addPassenger(player)) {
            return entity;
        }
        seat.discard();
        return null;
    }

    @Override
    public void beforeRemoveWetSofaSeat(Entity entity) {
        if (entity instanceof CraftEntity craft && craft.getHandle() instanceof WetSofaSeatEntity) {
            entity.eject();
        }
    }

    @Override
    public void openBoardEditor(Player player, boolean sandwich, String initialText,
                                ict.minesunshineone.tavern.block.entity.BoardTextData.Alignment initialAlignment,
                                int limit,
                                java.util.function.BiConsumer<String, ict.minesunshineone.tavern.block.entity.BoardTextData.Alignment> onSave) {
        if (!VersionHelper.isOrAbove1_21_6) {
            player.sendActionBar(net.kyori.adventure.text.Component.text("该服务器版本不支持对话框编辑 (需 MC 1.21.6+)"));
            return;
        }
        DialogSupport.open(player, sandwich, initialText, initialAlignment, limit, onSave);
    }

    private static final class DialogSupport {
        static void open(Player player, boolean sandwich, String initialText,
                         ict.minesunshineone.tavern.block.entity.BoardTextData.Alignment initialAlignment,
                         int limit,
                         java.util.function.BiConsumer<String, ict.minesunshineone.tavern.block.entity.BoardTextData.Alignment> onSave) {
            var choices = java.util.Arrays.stream(ict.minesunshineone.tavern.block.entity.BoardTextData.Alignment.values())
                    .map(align -> io.papermc.paper.registry.data.dialog.input.SingleOptionDialogInput.OptionEntry.create(
                            align.name(),
                            net.kyori.adventure.text.Component.text(switch (align) {
                                case LEFT -> "左对齐";
                                case CENTER -> "居中";
                                case RIGHT -> "右对齐";
                            }),
                            align == initialAlignment))
                    .toList();
            var textInput = io.papermc.paper.registry.data.dialog.input.DialogInput.text("text",
                            net.kyori.adventure.text.Component.text("文字"))
                    .width(300)
                    .initial(initialText.substring(0, Math.min(initialText.length(), limit)))
                    .maxLength(limit)
                    .multiline(io.papermc.paper.registry.data.dialog.input.TextDialogInput.MultilineOptions.create(null, 120))
                    .build();
            var alignInput = io.papermc.paper.registry.data.dialog.input.DialogInput.singleOption("align",
                    net.kyori.adventure.text.Component.text("对齐"), choices).build();
            var action = io.papermc.paper.registry.data.dialog.action.DialogAction.customClick((response, audience) -> {
                if (audience != player) {
                    return;
                }
                String value = response.getText("text");
                String align = response.getText("align");
                if (value == null || align == null || value.length() > limit) {
                    return;
                }
                ict.minesunshineone.tavern.block.entity.BoardTextData.Alignment alignment;
                try {
                    alignment = ict.minesunshineone.tavern.block.entity.BoardTextData.Alignment.valueOf(align);
                } catch (IllegalArgumentException bad) {
                    return;
                }
                onSave.accept(value, alignment);
            }, net.kyori.adventure.text.event.ClickCallback.Options.builder()
                    .uses(1).lifetime(java.time.Duration.ofMinutes(2)).build());
            var base = io.papermc.paper.registry.data.dialog.DialogBase.builder(
                            net.kyori.adventure.text.Component.text(sandwich ? "编辑花卉立牌" : "编辑黑板"))
                    .canCloseWithEscape(true)
                    .pause(false)
                    .inputs(java.util.List.of(textInput, alignInput))
                    .build();
            var type = io.papermc.paper.registry.data.dialog.type.DialogType.confirmation(
                    io.papermc.paper.registry.data.dialog.ActionButton.builder(net.kyori.adventure.text.Component.text("保存")).action(action).build(),
                    io.papermc.paper.registry.data.dialog.ActionButton.builder(net.kyori.adventure.text.Component.text("取消")).build());
            player.showDialog(io.papermc.paper.dialog.Dialog.create(factory -> factory.empty().base(base).type(type)));
        }
    }

    private static final class WetSofaSeatEntity extends Display.ItemDisplay {
        private static final double NATIVE_EXIT = .5125 + .1;
        private static final int[][] OFFSETS = {{0, 0}, {1, 0}, {-1, 0}, {0, 1}, {0, -1}};
        private final double floorY;

        @SuppressWarnings("unchecked")
        private WetSofaSeatEntity(ServerLevel level, double floorY) {
            super((EntityType<Display.ItemDisplay>) EntityTypesProxy.ITEM_DISPLAY, level);
            this.floorY = floorY;
        }

        @Override
        public Vec3 getDismountLocationForPassenger(LivingEntity rider) {
            Vec3 preferred = new Vec3(getX(), this.floorY + NATIVE_EXIT, getZ());
            for (double rise : new double[]{0, .5, 1}) {
                for (int[] offset : OFFSETS) {
                    Vec3 target = preferred.add(offset[0], rise, offset[1]);
                    var box = rider.getDimensions(Pose.STANDING).makeBoundingBox(target);
                    if (!ownedAndLoaded(box.minX, box.minZ, target.y)
                            || !ownedAndLoaded(box.minX, box.maxZ, target.y)
                            || !ownedAndLoaded(box.maxX, box.minZ, target.y)
                            || !ownedAndLoaded(box.maxX, box.maxZ, target.y)) {
                        continue;
                    }
                    if (level().noCollision(rider, box)) {
                        return target;
                    }
                }
            }
            return preferred;
        }

        private boolean ownedAndLoaded(double x, double z, double y) {
            BlockPos at = BlockPos.containing(x, y, z);
            return Bukkit.isOwnedByCurrentRegion(getBukkitEntity().getWorld(), at.getX() >> 4, at.getZ() >> 4)
                    && level().hasChunkAt(at);
        }

        @Override
        public void tick() {
            super.tick();
            if (this.tickCount > 1 && getPassengers().isEmpty()) {
                discard();
            }
        }
    }
}
