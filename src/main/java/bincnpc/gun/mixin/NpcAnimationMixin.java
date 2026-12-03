package bincnpc.gun.mixin;

import bincnpc.gun.client.animation.NpcAnimations;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.*;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.world.entity.LivingEntity;
import noppes.npcs.client.renderer.RenderCustomNpc;
import noppes.npcs.entity.EntityNPCInterface;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LivingEntityRenderer.class)
public abstract class NpcAnimationMixin {
    @Shadow protected EntityModel<?> model;
    @Unique private Model cnpcgun$visibleModel() {
        // CNPC's stand-in humanoid forwards rendering to otherModel.
        return (Object)this instanceof RenderCustomNpc<?, ?> renderer && model != renderer.npcmodel ? renderer.otherModel : model;
    }
    @Inject(method = "render(Lnet/minecraft/world/entity/LivingEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V", at = @At("HEAD"))
    private void cnpcgun$restoreBefore(LivingEntity living, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, CallbackInfo ci) {
        NpcAnimations.restore(cnpcgun$visibleModel());
    }
    @Inject(method = "render(Lnet/minecraft/world/entity/LivingEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/client/model/EntityModel;setupAnim(Lnet/minecraft/world/entity/Entity;FFFFF)V", shift = At.Shift.AFTER))
    private void cnpcgun$pose(LivingEntity living, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, CallbackInfo ci) {
        if (living instanceof EntityNPCInterface npc && cnpcgun$visibleModel() instanceof HumanoidModel<?> humanoid) {
            NpcAnimations.apply(npc, humanoid, partialTick);
            // setupAnim runs inside the renderer's push/pop scope, including its model and layers.
            if (NpcAnimations.nativeRoot(npc)) NpcAnimations.root(npc, pose, partialTick);
        }
    }
    @Inject(method = "render(Lnet/minecraft/world/entity/LivingEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
        at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;popPose()V", ordinal = 0))
    private void cnpcgun$beforePop(LivingEntity living, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, CallbackInfo ci) {
        if (living instanceof EntityNPCInterface npc && net.minecraftforge.fml.ModList.get().isLoaded("slashblade"))
            bincnpc.gun.client.animation.BladePreviewEffects.render(npc, pose, buffers, light, partialTick);
    }
    @Inject(method = "render(Lnet/minecraft/world/entity/LivingEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V", at = @At("RETURN"))
    private void cnpcgun$restoreAfter(LivingEntity living, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, CallbackInfo ci) { NpcAnimations.restore(cnpcgun$visibleModel()); }
}
