package bincnpc.gun.client.animation;

import com.zigythebird.playeranimcore.animation.AnimationData;
import com.zigythebird.playeranimcore.animation.layered.IAnimation;
import com.zigythebird.playeranimcore.bones.PlayerAnimBone;
import dev.kosmx.playerAnim.api.TransformType;
import dev.kosmx.playerAnim.core.util.Vec3f;
import dev.kosmx.playerAnim.impl.IAnimatedPlayer;
import dev.kosmx.playerAnim.impl.animation.IBendHelper;
import net.minecraft.client.model.HumanoidModel;
import noppes.npcs.entity.EntityNPCInterface;

/** Links the optional legacy native clips to the required Player Animation Library. */
public final class LegacyAnimationBridge {
    private LegacyAnimationBridge() {}
    static IAnimation wrap(dev.kosmx.playerAnim.api.layered.IAnimation clip) {
        return new IAnimation() {
            @Override public void tick(AnimationData state) { clip.tick(); }
            @Override public void setupAnim(AnimationData state) { partialTick = state.getPartialTick(); clip.setupAnim(partialTick); }
            @Override public boolean isActive() { return clip.isActive(); }
            private float partialTick;
            @Override public PlayerAnimBone get3DTransform(PlayerAnimBone bone) {
                Vec3f rotation = clip.get3DTransform(bone.getName(), TransformType.ROTATION, partialTick,
                    new Vec3f(bone.rotX, bone.rotY, bone.rotZ));
                Vec3f position = clip.get3DTransform(bone.getName(), TransformType.POSITION, partialTick,
                    new Vec3f(bone.positionX, bone.positionY, bone.positionZ));
                bone.updateRotation(rotation.getX(), rotation.getY(), rotation.getZ());
                bone.updatePosition(position.getX(), position.getY(), position.getZ());
                return bone;
            }
        };
    }
    public static boolean combatActive(EntityNPCInterface npc) {
        if (!(npc instanceof IAnimatedPlayer animated)) return false;
        var animation = animated.playerAnimator_getAnimation();
        return animation != null && animation.isActive();
    }
    public static void clearBends(HumanoidModel<?> model) {
        IBendHelper.INSTANCE.bend(model.rightArm, null);
        IBendHelper.INSTANCE.bend(model.leftArm, null);
        IBendHelper.INSTANCE.bend(model.body, null);
    }
}
