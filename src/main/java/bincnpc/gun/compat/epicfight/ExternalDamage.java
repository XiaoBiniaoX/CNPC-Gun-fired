package bincnpc.gun.compat.epicfight;

import java.util.Set;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.damagesource.DamageSource;

/** Source-based classification survives changing the shooter's weapon after firing. */
public final class ExternalDamage {
    private static final Set<String> WEAPON_MODS = Set.of("tacz", "cgm", "superbwarfare", "irons_artifice", "lrtactical", "slashblade");
    private ExternalDamage() {}

    public static boolean matches(DamageSource source) {
        if (source.typeHolder().unwrapKey().map(key -> WEAPON_MODS.contains(key.location().getNamespace())).orElse(false)) return true;
        var direct = source.getDirectEntity();
        return direct != null && (WEAPON_MODS.contains(BuiltInRegistries.ENTITY_TYPE.getKey(direct.getType()).getNamespace())
            || bincnpc.gun.throwing.ThrowFlights.owned(direct, source.getEntity()));
    }
}
