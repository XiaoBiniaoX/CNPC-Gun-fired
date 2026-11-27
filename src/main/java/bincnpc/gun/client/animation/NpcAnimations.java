package bincnpc.gun.client.animation;

import bincnpc.gun.CNPCGun;
import bincnpc.gun.common.network.GunNetwork;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.zigythebird.playeranimcore.enums.TransformType;
import com.zigythebird.playeranimcore.animation.AnimationData;
import com.zigythebird.playeranimcore.animation.layered.IAnimation;
import com.zigythebird.playeranimcore.animation.layered.ModifierLayer;
import com.zigythebird.playeranimcore.animation.layered.modifier.SpeedModifier;
import com.zigythebird.playeranimcore.bones.PlayerAnimBone;
import com.zigythebird.playeranimcore.math.Vec3f;
import java.lang.ref.WeakReference;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.*;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;
import net.neoforged.api.distmarker.Dist;

import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.ModList;
import noppes.npcs.api.constants.AnimationType;
import noppes.npcs.entity.EntityCustomNpc;
import noppes.npcs.entity.EntityNPCInterface;

/** Client presentation only. All attack execution and resource costs stay on the server. */
@net.neoforged.fml.common.EventBusSubscriber(modid = CNPCGun.MOD_ID, value = Dist.CLIENT)
public final class NpcAnimations {
    private static final Map<EntityNPCInterface, WeaponAnimation> ANIMATIONS = new WeakHashMap<>();
    private static final Map<HumanoidModel<?>, List<PartPose>> SAVED_POSES = new WeakHashMap<>();
    private record PartPose(ModelPart part, float x, float y, float z, float rx, float ry, float rz) {
        PartPose(ModelPart part) { this(part, part.x, part.y, part.z, part.xRot, part.yRot, part.zRot); }
        void restore() { part.x = x; part.y = y; part.z = z; part.xRot = rx; part.yRot = ry; part.zRot = rz; }
    }
    private NpcAnimations() {}
    public static void preview(EntityNPCInterface npc, String domain, String pose, String actionId, int duration, boolean aiming) {
        WeaponAnimation animation = ANIMATIONS.computeIfAbsent(npc, WeaponAnimation::new);
        animation.start(domain, pose, actionId, duration, aiming);
    }
    public static void clearPreview(EntityNPCInterface npc) { ANIMATIONS.remove(npc); }
    public static void receive(GunNetwork.Animation packet) {
        var level = Minecraft.getInstance().level;
        if (level == null || !(level.getEntity(packet.entityId()) instanceof EntityNPCInterface npc) || !npc.getUUID().equals(packet.npcId())) return;
        if (packet.pose().equals("STATE_DISABLED")) { ANIMATIONS.remove(npc); return; }
        WeaponAnimation animation = ANIMATIONS.computeIfAbsent(npc, WeaponAnimation::new);
        if (packet.pose().equals("STATE") || packet.pose().equals("STATE_IDLE")) {
            animation.state(packet.domain(), packet.aiming(), packet.pose().equals("STATE_IDLE"));
        } else {
            animation.start(packet.domain(), packet.pose(), packet.actionId(), packet.duration(), packet.aiming());
            if (packet.domain().equals("SLASHBLADE") && packet.actionId().startsWith("combo:") && ModList.get().isLoaded("slashblade") && ModList.get().isLoaded("playeranimator")) {
                try { BladeNativeAnimations.synchronizeBlade(npc, packet.actionId()); } catch (RuntimeException | LinkageError ignored) { }
            }
        }
    }
    @SubscribeEvent public static void tick(net.neoforged.neoforge.client.event.ClientTickEvent.Post event) {
        
        if (Minecraft.getInstance().level == null) { ANIMATIONS.clear(); SAVED_POSES.values().forEach(poses -> poses.forEach(PartPose::restore)); SAVED_POSES.clear(); return; }
        Iterator<Map.Entry<EntityNPCInterface, WeaponAnimation>> iterator = ANIMATIONS.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<EntityNPCInterface, WeaponAnimation> item = iterator.next();
            if (item.getKey().isRemoved() || !item.getKey().isAlive() || item.getKey().level() != Minecraft.getInstance().level) iterator.remove();
            else item.getValue().tick();
        }
    }
    public static void apply(EntityNPCInterface npc, HumanoidModel<?> model, float partialTick) {
        WeaponAnimation animation = ANIMATIONS.get(npc); if (animation == null || !animation.isActive()) return;
        restore(model);
        List<PartPose> saved = new ArrayList<>();
        for (ModelPart part : List.of(model.head, model.hat, model.body, model.rightArm, model.leftArm, model.rightLeg, model.leftLeg)) saved.add(new PartPose(part));
        if (model instanceof PlayerModel<?> player) for (ModelPart part : List.of(player.rightSleeve, player.leftSleeve, player.jacket, player.rightPants, player.leftPants)) saved.add(new PartPose(part));
        SAVED_POSES.put(model, saved);
        animation.delta = partialTick;
        // Prepare clips once for the model, rather than once for every bone transform.
        animation.renderData.setPartialTick(partialTick);
        if (animation.nativeActive()) animation.nativeBlade.setupAnim(animation.renderData);
        IAnimation gun = animation.gunAnimation();
        if (gun != null) {
            animation.renderData.setPartialTick(partialTick);
            gun.setupAnim(animation.renderData);
        }
        transform(animation, "rightArm", model.rightArm); transform(animation, "leftArm", model.leftArm);
        transform(animation, "rightLeg", model.rightLeg); transform(animation, "leftLeg", model.leftLeg);
        transform(animation, "head", model.head);
        if (!animation.nativeActive()) transform(animation, "body", model.body);
        model.hat.copyFrom(model.head);
        if (model instanceof PlayerModel<?> player) {
            player.rightSleeve.copyFrom(player.rightArm); player.leftSleeve.copyFrom(player.leftArm); player.jacket.copyFrom(player.body);
            player.rightPants.copyFrom(player.rightLeg); player.leftPants.copyFrom(player.leftLeg);
        }
    }
    public static void restore(Model model) { if (model instanceof HumanoidModel<?> humanoid) { List<PartPose> saved = SAVED_POSES.remove(humanoid); if (saved != null) saved.forEach(PartPose::restore); } }
    public static boolean nativeRoot(EntityNPCInterface npc) { WeaponAnimation animation = ANIMATIONS.get(npc); return animation != null && animation.nativeActive(); }
    public static boolean nativeGun(EntityNPCInterface npc) { WeaponAnimation animation = ANIMATIONS.get(npc); return animation != null && animation.gunAnimation() != null; }
    public static boolean idleGun(EntityNPCInterface npc) { WeaponAnimation animation = ANIMATIONS.get(npc); return animation != null && animation.summaryAge < 45 && animation.idleGun(); }
    /** Includes fallback clips and deliberate idle suppression; disabled packets remove ownership. */
    public static boolean gunPose(EntityNPCInterface npc) {
        WeaponAnimation animation = ANIMATIONS.get(npc);
        return animation != null && animation.domain.equals("GUN") && animation.summaryAge < 45;
    }
    /** Match Serious Animations 2.0's render eligibility before deferring TaCZ's early pose. */
    public static boolean seriousGunPose(EntityNPCInterface npc) {
        if (!ModList.get().isLoaded("cnpcseriousanim") || !(npc instanceof EntityCustomNpc) || npc.isSleeping()) return false;
        if (ModList.get().isLoaded("cnpccombat") && ModList.get().isLoaded("playeranimator")
            && LegacyAnimationBridge.combatActive(npc)) return false;
        int pose = npc.currentAnimation;
        return pose == AnimationType.NONE || pose == AnimationType.CROUCH || pose == AnimationType.WALK || pose == AnimationType.IDLE;
    }
    public static void root(EntityNPCInterface npc, PoseStack pose, float partialTick) {
        WeaponAnimation animation = ANIMATIONS.get(npc); if (animation == null || !animation.nativeActive()) return;
        animation.delta = partialTick;
        animation.renderData.setPartialTick(partialTick);
        animation.nativeBlade.setupAnim(animation.renderData);
        Vec3f position = animation.get3DTransform("body", TransformType.POSITION, partialTick, Vec3f.ZERO);
        Vec3f rotation = animation.get3DTransform("body", TransformType.ROTATION, partialTick, Vec3f.ZERO);
        pose.translate(-position.x(), position.y() + 0.7, -position.z());
        pose.mulPose(Axis.ZP.rotation(rotation.z())); pose.mulPose(Axis.YP.rotation(rotation.y())); pose.mulPose(Axis.XP.rotation(rotation.x()));
        pose.translate(0, -0.7, 0);
    }
    private static void transform(WeaponAnimation animation, String name, ModelPart part) {
        Vec3f value = animation.get3DTransform(name, TransformType.ROTATION, animation.delta, new Vec3f(part.xRot, part.yRot, part.zRot));
        part.xRot = value.x(); part.yRot = value.y(); part.zRot = value.z();
        Vec3f position = animation.get3DTransform(name, TransformType.POSITION, animation.delta, new Vec3f(part.x, part.y, part.z));
        part.x = position.x(); part.y = position.y(); part.z = position.z();
    }
    private static Vec3f nativeTransform(IAnimation animation, String name, TransformType type, Vec3f original) {
        PlayerAnimBone bone = new PlayerAnimBone(name);
        if (type == TransformType.ROTATION) bone.updateRotation(original.x(), original.y(), original.z());
        else bone.updatePosition(original.x(), original.y(), original.z());
        bone = animation.get3DTransform(bone);
        return type == TransformType.ROTATION ? bone.getRotationVector() : bone.getPositionVector();
    }
    private static final class WeaponAnimation {
        final WeakReference<EntityNPCInterface> npc;
        final AnimationData renderData = new AnimationData(0, 0);
        String domain = "UNKNOWN", pose = "";
        IAnimation nativeBlade;
        IAnimation nativeGunAction, nativeGunLoop;
        String gunLoopKey = "";
        boolean aiming, idle;
        int age = 1000, duration = 1, summaryAge = 1000, direction = 1;
        int phantomAge = 1000, phantomDuration = 1, guardAge = 1000, guardDuration = 1;
        int throwAge = 1000, throwDuration = 1;
        boolean throwRelease, throwHolding;
        float delta;
        WeaponAnimation(EntityNPCInterface npc) { this.npc = new WeakReference<>(npc); }
        void state(String domain, boolean aiming, boolean idle) {
            if (!this.domain.equals(domain)) {
                nativeBlade = null; nativeGunAction = nativeGunLoop = null; gunLoopKey = "";
                age = phantomAge = guardAge = 1000; pose = "";
            }
            this.domain = domain; this.aiming = aiming; this.idle = idle; summaryAge = 0;
            if (idle) { nativeGunLoop = null; gunLoopKey = ""; }
        }
        void start(String domain, String pose, String id, int duration, boolean aiming) {
            if (!this.domain.equals(domain)) { nativeBlade = null; nativeGunAction = nativeGunLoop = null; gunLoopKey = ""; phantomAge = guardAge = 1000; }
            this.domain = domain; this.aiming = aiming; idle = false; summaryAge = 0;
            if (pose.equals("THROW_END")) { throwAge = 1000; throwHolding = false; return; }
            if (pose.equals("THROW") || pose.equals("THROW_HOLD") || pose.equals("THROW_RELEASE")) {
                throwAge = 0; throwDuration = Mth.clamp(duration, 1, 220); throwRelease = pose.equals("THROW_RELEASE");
                throwHolding = pose.equals("THROW_HOLD"); return;
            }
            if (domain.equals("SLASHBLADE") && pose.equals("PHANTOM_SWORD")) { phantomAge = 0; phantomDuration = Mth.clamp(duration, 4, 100); return; }
            if (domain.equals("SLASHBLADE") && pose.equals("DEFENSE") && !id.startsWith("combo:")) { guardAge = 0; guardDuration = Mth.clamp(duration, 4, 100); return; }
            this.pose = pose; age = 0; this.duration = Mth.clamp(duration, 1, 2400); direction = (id.hashCode() & 1) == 0 ? 1 : -1;
            nativeBlade = null;
            nativeGunAction = null;
            if (domain.equals("GUN") && ModList.get().isLoaded("tacz") && ModList.get().isLoaded("playeranimator") && npc.get() != null) {
                try {
                    var clip = TaczNativeAnimations.action(npc.get(), pose, aiming);
                    if (clip != null) {
                        nativeGunAction = clip.animation();
                        if (pose.equals("RELOAD") && id.equals("reload_override")) {
                            ModifierLayer<IAnimation> layer = new ModifierLayer<>(nativeGunAction);
                            layer.addModifierLast(new SpeedModifier((float)clip.duration() / this.duration));
                            nativeGunAction = layer;
                        }
                        if (!id.equals("reload_override")) this.duration = Math.max(this.duration, clip.duration());
                    }
                } catch (RuntimeException | LinkageError ignored) { }
            }
            if (domain.equals("SLASHBLADE") && ModList.get().isLoaded("slashblade") && ModList.get().isLoaded("playeranimator")) {
                try { nativeBlade = BladeNativeAnimations.create(id); } catch (RuntimeException | LinkageError ignored) { }
            }
        }
        boolean nativeActive() { return throwAge >= throwDuration + 4 && domain.equals("SLASHBLADE") && nativeBlade != null && nativeBlade.isActive() && age < duration + 4; }
        boolean idleGun() {
            boolean action = pose.equals("FIRE") || pose.equals("RELOAD") || pose.equals("MELEE");
            return domain.equals("GUN") && idle && (!action || age >= duration + 4);
        }
        IAnimation gunAnimation() {
            if (!domain.equals("GUN") || summaryAge >= 45 || idleGun()) return null;
            return nativeGunAction != null && nativeGunAction.isActive() ? nativeGunAction : nativeGunLoop != null && nativeGunLoop.isActive() ? nativeGunLoop : null;
        }
        public void tick() {
            age++; summaryAge++; phantomAge++; guardAge++; throwAge++;
            AnimationData frame = new AnimationData(0, 0);
            if (nativeBlade != null) nativeBlade.tick(frame);
            if (idleGun()) nativeGunAction = null;
            if (nativeGunAction != null) nativeGunAction.tick(frame);
            if (domain.equals("GUN") && !idle && summaryAge < 45 && ModList.get().isLoaded("tacz") && ModList.get().isLoaded("playeranimator") && npc.get() != null) {
                try {
                    String key = TaczNativeAnimations.loopKey(npc.get(), aiming);
                    if (!key.equals(gunLoopKey) || nativeGunLoop == null || !nativeGunLoop.isActive()) {
                        gunLoopKey = key; nativeGunLoop = TaczNativeAnimations.loop(npc.get(), aiming);
                    }
                } catch (RuntimeException | LinkageError ignored) { nativeGunLoop = null; }
            }
            if (nativeGunLoop != null) nativeGunLoop.tick(frame);
        }
        public boolean isActive() { return age < duration + 4 && !idleGun() || domain.equals("GUN") && !idleGun() && summaryAge < 45
            || throwAge < throwDuration + 4
            || domain.equals("SLASHBLADE") && (phantomAge < phantomDuration + 4 || guardAge < guardDuration + 4); }
        public Vec3f get3DTransform(String part, TransformType type, float partialTick, Vec3f original) {
            if (type == TransformType.ROTATION && throwAge + partialTick < throwDuration + 4 && (part.equals("leftArm") || part.equals("body"))) {
                float time = throwHolding ? 1 : Mth.clamp((throwAge + partialTick) / Math.max(1, throwDuration), 0, 1);
                float blend = Mth.clamp((throwDuration + 4 - throwAge - partialTick) / 4, 0, 1);
                Vec3f target = part.equals("leftArm") ? new Vec3f(throwRelease ? -1.65F + time * 1.25F : -1.25F - time * 1.15F, 0.25F, -0.18F)
                    : new Vec3f(throwRelease ? -0.06F * (1 - time) : 0.06F * time, -0.08F * (1 - time), 0);
                return new Vec3f(Mth.lerp(blend, original.x(), target.x()), Mth.lerp(blend, original.y(), target.y()), Mth.lerp(blend, original.z(), target.z()));
            }
            IAnimation gun = gunAnimation();
            if (gun != null && (part.equals("rightArm") || part.equals("leftArm") || part.equals("body"))) {
                Vec3f value = nativeTransform(gun, part, type, original);
                return Float.isFinite(value.x()) && Float.isFinite(value.y()) && Float.isFinite(value.z()) ? value : original;
            }
            float elapsed = age + delta, phase = Mth.clamp(elapsed / Math.max(1, duration), 0, 1);
            float fade = Mth.clamp((duration + 4 - elapsed) / 4, 0, 1);
            float pulse = (float)Math.sin(phase * Math.PI), pitch = npc.get() == null ? 0 : npc.get().getXRot() * Mth.DEG_TO_RAD;
            Vec3f target = original; float weight = fade;
            if (nativeActive()) {
                Vec3f value = nativeTransform(nativeBlade, part, type, original);
                if (Float.isFinite(value.x()) && Float.isFinite(value.y()) && Float.isFinite(value.z())) target = value;
                if (type == TransformType.POSITION) target = new Vec3f(Mth.clamp(target.x(), original.x() - 32, original.x() + 32),
                    Mth.clamp(target.y(), original.y() - 32, original.y() + 32), Mth.clamp(target.z(), original.z() - 32, original.z() + 32));
                target = new Vec3f(Mth.lerp(fade, original.x(), target.x()), Mth.lerp(fade, original.y(), target.y()), Mth.lerp(fade, original.z(), target.z()));
                if (type != TransformType.ROTATION) return target;
                original = target; weight = 0;
            } else if (type != TransformType.ROTATION) return original;
            if (domain.equals("GUN") && !idleGun()) {
                weight = summaryAge < 35 ? 1 : Mth.clamp((45 - summaryAge) / 10f, 0, 1);
                if (part.equals("rightArm")) target = new Vec3f((aiming ? -1.55F : -0.85F) + pitch - (pose.equals("FIRE") ? pulse * fade * 0.15F : 0), -0.12F, 0);
                if (part.equals("leftArm")) target = new Vec3f((aiming ? -1.45F : -0.55F) + pitch, 0.55F, -0.12F);
                if (pose.equals("RELOAD") && elapsed < duration + 4) {
                    if (part.equals("rightArm")) target = new Vec3f(-0.7F - 0.25F * pulse, -0.3F, 0.2F);
                    if (part.equals("leftArm")) target = new Vec3f(-0.8F - 0.3F * pulse, 0.6F, -0.25F);
                }
            } else if (domain.equals("SLASHBLADE") && elapsed < duration + 4 && !nativeActive()) {
                if (part.equals("rightArm")) target = new Vec3f(-1.5F + phase * 2.5F, direction * (0.4F - pulse), direction * (0.2F + pulse * 0.5F));
                if (part.equals("body")) target = new Vec3f(0.08F * pulse, direction * 0.3F * pulse, 0);
                if (pose.equals("PHANTOM_SWORD") && part.equals("leftArm")) target = new Vec3f(-1.2F, 0.3F, -0.5F * pulse);
                if (pose.equals("DEFENSE") && part.equals("rightArm")) target = new Vec3f(-1.2F, -0.6F, 0.6F);
            }
            Vec3f result = new Vec3f(Mth.lerp(weight, original.x(), target.x()), Mth.lerp(weight, original.y(), target.y()), Mth.lerp(weight, original.z(), target.z()));
            if (domain.equals("SLASHBLADE") && part.equals("leftArm") && phantomAge < phantomDuration + 4) {
                float overlay = Mth.clamp((phantomDuration + 4 - phantomAge - delta) / 4F, 0, 1);
                result = new Vec3f(Mth.lerp(overlay, result.x(), -1.15F), Mth.lerp(overlay, result.y(), 0.3F), Mth.lerp(overlay, result.z(), -0.3F));
            }
            if (domain.equals("SLASHBLADE") && part.equals("rightArm") && guardAge < guardDuration + 4) {
                float overlay = Mth.clamp((guardDuration + 4 - guardAge - delta) / 4F, 0, 1);
                result = new Vec3f(Mth.lerp(overlay, result.x(), -1.2F), Mth.lerp(overlay, result.y(), -0.6F), Mth.lerp(overlay, result.z(), 0.6F));
            }
            return result;
        }
    }
}
