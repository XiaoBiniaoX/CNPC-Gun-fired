package bincnpc.gun.compat.epicfight;

import bincnpc.gun.common.combat.CombatContext;
import bincnpc.gun.common.combat.CombatService;
import bincnpc.gun.common.network.GunNetwork;
import com.goodbird.cnpcefaddon.api.CombatStatus;
import com.goodbird.cnpcefaddon.api.ControlResult;
import com.goodbird.cnpcefaddon.api.NpcCombatApi;
import net.minecraft.resources.ResourceLocation;
import noppes.npcs.entity.EntityNPCInterface;

/** Only this optional bridge links to the addon. Ownership is stored by its public API. */
final class AddonCombatBridge {
    private static final ResourceLocation OWNER = new ResourceLocation("cnpcgun", "combat");
    private AddonCombatBridge() {}

    static void setup() {
        NpcCombatApi.registerExternalDamageClassifier(OWNER, ExternalDamage::matches);
    }

    static boolean owns(EntityNPCInterface npc) {
        return OWNER.equals(NpcCombatApi.getStatus(npc).externalController());
    }

    static boolean suppressAnimation(EntityNPCInterface npc) {
        CombatStatus status = NpcCombatApi.getStatus(npc);
        return !OWNER.equals(status.externalController())
            && (status.configured() || status.externalController() != null);
    }

    static boolean acquire(CombatContext ctx) {
        CombatStatus status = NpcCombatApi.getStatus(ctx.npc);
        if (OWNER.equals(status.externalController())) {
            ctx.runtime.combatDelegated = false;
            return true;
        }
        ControlResult result = NpcCombatApi.acquireExternalControl(ctx.npc, OWNER);
        boolean allowed = result == ControlResult.APPLIED || result == ControlResult.UNCHANGED
            || result == ControlResult.NOT_CONFIGURED;
        if (!allowed) ctx.runtime.lastResult = bincnpc.gun.common.api.Result.fail("BUSY", "EpicFight: " + result);
        ctx.runtime.combatDelegated = !allowed;
        return allowed;
    }

    static void reconcile(CombatContext ctx) {
        boolean external = EpicFightCompat.externalWeapon(ctx.weapon) || ctx.data.throwing.blocksAttack(ctx.now)
            || ctx.runtime.editorPaused || !ctx.config.bool("combat.enabled") || !ctx.runtime.command.equals("AUTO");
        boolean wasDelegated = ctx.runtime.combatDelegated;
        if (external) {
            if (!acquire(ctx) && !wasDelegated) CombatService.stopForHandoff(ctx);
            return;
        }
        CombatStatus status = NpcCombatApi.getStatus(ctx.npc);
        if (OWNER.equals(status.externalController())) {
            ctx.runtime.combatDelegated = true;
            CombatService.stopForHandoff(ctx);
            GunNetwork.animation(ctx, "STATE_DISABLED", 1);
            NpcCombatApi.releaseExternalControl(ctx.npc, OWNER);
            status = NpcCombatApi.getStatus(ctx.npc);
        } else if (!wasDelegated && (status.configured() || status.externalController() != null)) {
            // Also handles adding an EF model to an NPC already using the native melee fallback.
            CombatService.stopForHandoff(ctx);
        }
        ctx.runtime.combatDelegated = status.configured() || status.externalController() != null;
        if (ctx.runtime.combatDelegated) ctx.runtime.movement.meleeFallback = false;
    }
}
