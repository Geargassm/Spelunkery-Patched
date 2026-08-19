package com.ordana.spelunkery.mixins;

import com.ordana.spelunkery.utils.SiphonAttraction;
import net.minecraft.world.entity.ExperienceOrb;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ExperienceOrb.class)
public class ExperienceOrbMixin {
    @Inject(method = "tick", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/ExperienceOrb;move(Lnet/minecraft/world/entity/MoverType;Lnet/minecraft/world/phys/Vec3;)V", shift = At.Shift.BEFORE))
    private void siphonAttraction(CallbackInfo ci) {
        ExperienceOrb orb = (ExperienceOrb) (Object) this;
        SiphonAttraction.apply(orb, orb.level);
    }
}
