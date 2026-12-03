package bincnpc.gun.mixin.compat;

import bincnpc.gun.client.animation.NpcAnimations;
import dev.kosmx.playerAnim.impl.animation.IBendHelper;
import net.minecraft.client.model.HumanoidModel;
import noppes.npcs.entity.EntityNPCInterface;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Leave Serious Animations' locomotion intact, but give weapon bones a single owner. */
@Pseudo
@Mixin(targets = "top.cnpcseriousanim.anim.AnimationCompat", remap = false)
public abstract class SeriousGunPoseMixin {
    @Inject(method = "applyGunPose(Lnoppes/npcs/entity/EntityNPCInterface;Lnet/minecraft/client/model/HumanoidModel;)V",
        at = @At("HEAD"), cancellable = true)
    private static void cnpcgun$weaponPose(EntityNPCInterface npc, HumanoidModel<?> model, CallbackInfo ci) {
        if (NpcAnimations.gunPose(npc)) {
            // Keep Serious' bend cleanup when yielding, without resetting our animated pivots.
            IBendHelper.INSTANCE.bend(model.rightArm, null);
            IBendHelper.INSTANCE.bend(model.leftArm, null);
            IBendHelper.INSTANCE.bend(model.body, null);
            ci.cancel();
        }
    }
}
