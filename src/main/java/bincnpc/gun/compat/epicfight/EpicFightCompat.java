package bincnpc.gun.compat.epicfight;

import bincnpc.gun.common.adapter.AdapterRegistry;
import bincnpc.gun.common.combat.CombatContext;
import bincnpc.gun.common.combat.CombatService;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.fml.ModList;
import noppes.npcs.entity.EntityNPCInterface;

/** The public entry never loads the addon API unless the optional mod is installed. */
public final class EpicFightCompat {
    private static boolean enabled;
    private EpicFightCompat() {}

    public static void setup() {
        enabled = ModList.get().isLoaded("cnpcefaddon");
        if (enabled) AddonCombatBridge.setup();
    }

    public static boolean externalWeapon(ItemStack stack) {
        return AdapterRegistry.find(stack) != null || ModList.get().isLoaded("slashblade")
            && bincnpc.gun.compat.slashblade.SlashBladeAdapter.isBlade(stack);
    }

    /** Called before a managed main-hand write, after the caller's slot/permission checks. */
    public static boolean beforeEquip(CombatContext ctx, ItemStack next) {
        if (!enabled || !CombatService.validNpc(ctx.npc)) return true;
        if (externalWeapon(next) && !AddonCombatBridge.acquire(ctx)) return false;
        if (ctx.runtime.adapterEquipped || owns(ctx.npc)) CombatService.stopForHandoff(ctx);
        return true;
    }

    public static void reconcile(CombatContext ctx) {
        if (enabled) AddonCombatBridge.reconcile(ctx);
    }

    public static boolean acquire(CombatContext ctx) {
        return !enabled || AddonCombatBridge.acquire(ctx);
    }

    public static boolean owns(EntityNPCInterface npc) {
        return enabled && AddonCombatBridge.owns(npc);
    }

    /** Read the client snapshot as well as server state, including another external owner. */
    public static boolean suppressAnimation(EntityNPCInterface npc) {
        return enabled && AddonCombatBridge.suppressAnimation(npc);
    }

    public static void afterEquip(EntityNPCInterface npc) {
        if (enabled && CombatService.validNpc(npc)) CombatService.refresh(new CombatContext(npc));
    }
}
