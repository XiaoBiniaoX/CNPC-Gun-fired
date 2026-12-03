package bincnpc.gun.mixin.compat;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Keep CNPCPlus's scale paired even when another mod cancels the hand call. */
@Mixin(ItemInHandLayer.class)
public abstract class NpcHandScaleMixin {
    @Unique private static ThreadLocal<Boolean> cnpcgun$handScale;
    @Shadow protected abstract void renderArmWithItem(LivingEntity entity, ItemStack stack,
        ItemDisplayContext context, HumanoidArm arm, PoseStack pose, MultiBufferSource buffers, int light);

    @Redirect(method = "render(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/world/entity/LivingEntity;FFFFFF)V",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/entity/layers/ItemInHandLayer;renderArmWithItem(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemDisplayContext;Lnet/minecraft/world/entity/HumanoidArm;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V"))
    @SuppressWarnings("unchecked")
    private void cnpcgun$renderHand(ItemInHandLayer<?, ?> layer, LivingEntity entity, ItemStack stack,
            ItemDisplayContext context, HumanoidArm arm, PoseStack pose, MultiBufferSource buffers, int light) {
        // Mixin validates shadows before merging other mixins' fields; resolve this one once after loading.
        if (cnpcgun$handScale == null) {
            try {
                var field = ItemInHandLayer.class.getDeclaredField("cnpcplus$didPush");
                field.setAccessible(true);
                cnpcgun$handScale = (ThreadLocal<Boolean>)field.get(null);
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException("Cannot resolve CNPCPlus hand-scale state", e);
            }
        }
        try {
            renderArmWithItem(entity, stack, context, arm, pose, buffers, light);
        } finally {
            if (cnpcgun$handScale.get()) {
                pose.popPose();
                cnpcgun$handScale.set(false);
            }
        }
    }
}
