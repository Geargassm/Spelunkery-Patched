package com.ordana.spelunkery.items;

import com.mojang.blaze3d.platform.InputConstants;
import com.ordana.spelunkery.configs.ClientConfigs;
import com.ordana.spelunkery.configs.CommonConfigs;
import com.ordana.spelunkery.utils.TranslationUtils;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;

public class MagnetItem extends Item {

    public MagnetItem(Properties properties) {
        super(properties);
    }

    @Override
    public void appendHoverText(@NotNull ItemStack stack, @Nullable Level level, @NotNull List<Component> tooltip, @NotNull TooltipFlag context) {
        if (ClientConfigs.ENABLE_TOOLTIPS.get()) {
            boolean active = isActive(stack);
            if (active) tooltip.add(Component.translatable("tooltip.spelunkery.active").setStyle(Style.EMPTY.applyFormats(ChatFormatting.DARK_GREEN, ChatFormatting.ITALIC)));
            if (!active) tooltip.add(Component.translatable("tooltip.spelunkery.inactive").setStyle(Style.EMPTY.applyFormats(ChatFormatting.DARK_RED, ChatFormatting.ITALIC)));
            if (InputConstants.isKeyDown(Minecraft.getInstance().getWindow().getWindow(), Minecraft.getInstance().options.keyShift.key.getValue())) {
                tooltip.add(Component.translatable("tooltip.spelunkery.item_magnet_1", getMagnetRange()).setStyle(Style.EMPTY.applyFormat(ChatFormatting.GRAY)));
                tooltip.add(Component.translatable("tooltip.spelunkery.item_magnet_2").setStyle(Style.EMPTY.applyFormat(ChatFormatting.GRAY)));
            } else {
                tooltip.add(TranslationUtils.CROUCH.component());
            }
        }
    }

    @Override
    @NotNull
    public InteractionResultHolder<ItemStack> use(@NotNull Level level, @NotNull Player player, @NotNull InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        toggleMagnet(player, stack, level);
        return new InteractionResultHolder<>(InteractionResult.SUCCESS, stack);
    }

    public static void toggleMagnet(Player player, ItemStack stack, Level level) {
        if(!player.level.isClientSide && stack.getItem() instanceof MagnetItem){
            CompoundTag tag = stack.getOrCreateTag();
            boolean active = tag.contains("active") && tag.getBoolean("active");
            var beaconSound = active ? SoundEvents.BEACON_DEACTIVATE : SoundEvents.BEACON_ACTIVATE;
            level.playSound(null, player.blockPosition(), beaconSound, SoundSource.BLOCKS, 1.0f, 2.0f);
            tag.putBoolean("active", !active);
        }
    }

    @Override
    public boolean isFoil(ItemStack stack){
        return isActive(stack);
    }

    /** Reads the toggle without attaching NBT; called every tick and every frame the magnet is drawn. */
    public static boolean isActive(ItemStack stack) {
        CompoundTag tag = stack.getTag();
        return tag != null && tag.contains("active") && tag.getBoolean("active");
    }

    public int getMagnetRange() {
        return CommonConfigs.MAGNET_RANGE.get();
    }

    @Override
    public void inventoryTick(@NotNull ItemStack stack, @NotNull Level level, Entity entity, int slotId, boolean isSelected) {
        if(entity.isSpectator()) {
            return;
        }

        if (isActive(stack)) {
            int r = getMagnetRange();
            double x = entity.getX();
            double y = entity.getY();
            double z = entity.getZ();
            AABB area = new AABB(x - r, y - r, z - r, x + r, y + r, z + r);

            List<ItemEntity> items = level.getEntities(EntityType.ITEM, area,
                    item -> item.isAlive() && (!level.isClientSide || item.tickCount > 1) &&
                            (item.getOwner() == null || !item.hasPickUpDelay()) &&
                            !item.getItem().isEmpty() /*&& !item.getPersistentData().contains("PreventRemoteMovement") && this.canPickupStack(tag, item.getItem())*/
            );

            for (ItemEntity item : items) {
                pullTowards(item, x, y, z);
            }
        }
    }

    /**
     * Nudges an item entity towards the given point. Works in doubles so the pull costs no
     * intermediate vectors; item frames and inventory magnets both run this every tick.
     */
    public static void pullTowards(ItemEntity item, double x, double y, double z) {
        double dx = x - item.getX();
        double dy = y - item.getY();
        double dz = z - item.getZ();
        double d = dx * dx + dy * dy + dz * dz;
        if (d >= 64.0) return;

        double length = Math.sqrt(d);
        double e = 1.0 - length / 8.0;
        //Vec3.normalize() collapses to zero below this threshold, so match it rather than dividing
        double scale = length < 1.0E-4 ? 0.0 : (e * e * 0.1) / length;
        Vec3 movement = item.getDeltaMovement();
        item.setDeltaMovement(movement.x + dx * scale, movement.y + dy * scale, movement.z + dz * scale);
    }

}
