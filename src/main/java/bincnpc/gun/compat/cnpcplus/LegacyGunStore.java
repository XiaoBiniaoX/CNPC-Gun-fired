package bincnpc.gun.compat.cnpcplus;

import bincnpc.gun.CNPCGun;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.Tag;

/** Read-only import of the pre-public-API CNPCplus gun store. Old files are never changed. */
public final class LegacyGunStore {
    private LegacyGunStore() {}
    public static boolean materialize(CompoundTag tag, File worldDirectory) {
        if (!tag.contains("CNPCGunStoreId")) return true;
        if (!tag.contains("CNPCGunData", Tag.TAG_COMPOUND)) {
            try {
                String raw = tag.getString("CNPCGunStoreId");
                UUID id = UUID.fromString(raw);
                if (!id.toString().equalsIgnoreCase(raw)) throw new IOException("invalid legacy store ID");
                try (var input = Files.newInputStream(new File(worldDirectory, "data/cnpcplus/cnpcgun/" + id + ".dat").toPath())) {
                    CompoundTag root = NbtIo.readCompressed(input, NbtAccounter.create(8 * 1024 * 1024));
                    if (!root.getCompound("Data").contains("CNPCGunData", Tag.TAG_COMPOUND)) throw new IOException("missing gun data");
                    tag.put("CNPCGunData", root.getCompound("Data").getCompound("CNPCGunData").copy());
                }
            } catch (IOException | IllegalArgumentException e) {
                CNPCGun.LOGGER.error("CNPC Gun legacy store {} could not be imported; reference retained", tag.getString("CNPCGunStoreId"), e);
                return false;
            }
        }
        tag.remove("CNPCGunStoreId"); tag.remove("CNPCGunStoreState");
        return true;
    }
}
