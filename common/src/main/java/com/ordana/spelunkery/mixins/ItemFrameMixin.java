package com.ordana.spelunkery.mixins;

import com.ordana.spelunkery.configs.CommonConfigs;
import com.ordana.spelunkery.items.MagnetItem;
import com.ordana.spelunkery.reg.ModItems;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.decoration.HangingEntity;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

import java.util.List;

@Mixin(ItemFrame.class)
public abstract class ItemFrameMixin extends HangingEntity {

    @Shadow
    public abstract ItemStack getItem();

    protected ItemFrameMixin(EntityType<? extends HangingEntity> entityType, Level level) {
        super(entityType, level);
    }

    @Override
    public void tick() {
        //if (!this.level.isClientSide) {

            //the item check is the cheap one and rules out nearly every frame, so it goes first
            ItemStack stack = this.getItem();
            CompoundTag tag = stack.is(ModItems.ITEM_MAGNET.get()) ? stack.getTag() : null;

            if (tag != null && tag.contains("active") && tag.getBoolean("active")) {
                int r = CommonConfigs.MAGNET_RANGE.get();
                double x = this.getX();
                double y = this.getY();
                double z = this.getZ();
                AABB area = new AABB(x - r, y - r, z - r, x + r, y + r, z + r);


                List<ItemEntity> items = level.getEntities(EntityType.ITEM, area,
                        item -> item.isAlive() && (/*!level.isClientSide || */item.tickCount > 1) &&
                                (item.getOwner() == null || !item.hasPickUpDelay()) &&
                                !item.getItem().isEmpty() /*&& !item.getPersistentData().contains("PreventRemoteMovement") && this.canPickupStack(tag, item.getItem())*/
                );



                for (ItemEntity item : items) {
                    MagnetItem.pullTowards(item, x, y, z);
                }
            }

        //}
        super.tick();
    }
}
