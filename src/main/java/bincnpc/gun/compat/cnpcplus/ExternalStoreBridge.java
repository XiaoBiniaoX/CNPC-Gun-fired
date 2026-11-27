package bincnpc.gun.compat.cnpcplus;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import noppes.npcs.entity.EntityNPCInterface;
import top.cnpcplus.api.NbtSeparationApi;
import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;

/** Registered addon store; CNPCplus owns verified IO and portable clone export. */
public final class ExternalStoreBridge {
    private final NbtSeparationApi store = NbtSeparationApi.register(
        ResourceLocation.fromNamespaceAndPath("cnpcgun", "combat"), "CNPCGunData");
    private final Map<EntityNPCInterface, CompoundTag> unresolved = Collections.synchronizedMap(new WeakHashMap<>());
    public void load(EntityNPCInterface npc, CompoundTag tag) {
        unresolved.remove(npc);
        boolean currentReference = tag.contains("CNPCPlusAddon:cnpcgun:combat:Id");
        if (currentReference) store.prepareLoad(npc, tag);
        boolean imported = LegacyGunStore.materialize(tag, noppes.npcs.CustomNpcs.getLevelSaveDirectory());
        if (imported && !currentReference) store.prepareLoad(npc, tag);
        if (!imported || tag.contains("CNPCPlusAddon:cnpcgun:combat:Id") && !tag.contains("CNPCGunData", net.minecraft.nbt.Tag.TAG_COMPOUND)) {
            CompoundTag references = new CompoundTag();
            for (String key : java.util.List.of("CNPCGunStoreId", "CNPCGunStoreState",
                    "CNPCPlusAddon:cnpcgun:combat:Id", "CNPCPlusAddon:cnpcgun:combat:State"))
                if (tag.contains(key)) references.put(key, tag.get(key).copy());
            unresolved.put(npc, references);
        }
    }
    /** Missing store data must never be replaced by a newly constructed default configuration. */
    public boolean retainFailure(EntityNPCInterface npc, CompoundTag tag) {
        CompoundTag references = unresolved.get(npc);
        if (references == null) return false;
        tag.remove("CNPCGunData"); tag.merge(references);
        return true;
    }
    public void save(EntityNPCInterface npc, CompoundTag tag) {
        if (!retainFailure(npc, tag)) store.saveNpc(npc, tag);
    }
    public boolean portable(CompoundTag tag) {
        return store.makePortable(tag) && LegacyGunStore.materialize(tag, noppes.npcs.CustomNpcs.getLevelSaveDirectory());
    }
}
