package bincnpc.gun.mixin.compat;

import bincnpc.gun.common.combat.FriendlyFire;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(targets = "me.xjqsh.lrtactical.entity.EffectCloudGrenadeEntity", remap = false)
public abstract class LrSplashFriendlyFireMixin {
    @Redirect(method = "applyAllEffects(Ljava/util/List;Lnet/minecraft/world/entity/LivingEntity;DLnet/minecraft/world/entity/Entity;ZI)V",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;igniteForSeconds(F)V"))
    private void cnpcgun$protectFromIgnite(LivingEntity victim, float seconds) {
        if (!FriendlyFire.isProtected((Entity)(Object)this, victim)) victim.igniteForSeconds(seconds);
    }
}
