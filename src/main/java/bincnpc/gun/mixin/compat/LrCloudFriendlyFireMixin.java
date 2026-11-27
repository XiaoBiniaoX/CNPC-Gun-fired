package bincnpc.gun.mixin.compat;

import bincnpc.gun.common.combat.FriendlyFire;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(targets = "me.xjqsh.lrtactical.entity.sp.SpEffectCloudEntity", remap = false)
public abstract class LrCloudFriendlyFireMixin {
    @Redirect(method = "tick()V",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;igniteForSeconds(F)V"))
    private void cnpcgun$protectFromIgnite(Entity victim, float seconds) {
        if (!FriendlyFire.isProtected((Entity)(Object)this, victim)) victim.igniteForSeconds(seconds);
    }
}
