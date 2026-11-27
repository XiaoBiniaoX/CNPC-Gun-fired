package bincnpc.gun;

import bincnpc.gun.compat.cnpcplus.LegacyGunStore;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;

/** Uses isolated fixtures only; never opens an installed world. */
final class PersistenceChecks {
    static void run() throws Exception {
        Path world = Files.createTempDirectory(Path.of("build"), "legacy-store-check-");
        Path file = null;
        try {
            UUID id = UUID.randomUUID();
            CompoundTag tag = new CompoundTag();
            tag.putString("CNPCGunStoreId", id.toString()); tag.putInt("CNPCGunStoreState", 5);
            CompoundTag original = tag.copy();
            check(!LegacyGunStore.materialize(tag, world.toFile()) && tag.equals(original), "missing store keeps its reference");

            Path directory = Files.createDirectories(world.resolve("data/cnpcplus/cnpcgun"));
            file = directory.resolve(id + ".dat");
            CompoundTag gun = new CompoundTag(); gun.putString("Config", "{\"future\":42}");
            CompoundTag data = new CompoundTag(); data.put("CNPCGunData", gun);
            CompoundTag root = new CompoundTag(); root.put("Data", data);
            try (var output = Files.newOutputStream(file)) { NbtIo.writeCompressed(root, output); }
            byte[] before = Files.readAllBytes(file);
            check(LegacyGunStore.materialize(tag, world.toFile()) && tag.getCompound("CNPCGunData").equals(gun)
                && !tag.contains("CNPCGunStoreId") && !tag.contains("CNPCGunStoreState"), "old data becomes portable inline data");
            check(Arrays.equals(before, Files.readAllBytes(file)), "legacy import never changes the source blob");

            tag = original.copy();
            tag.putString("CNPCPlusAddon:cnpcgun:combat:Id", UUID.randomUUID().toString());
            check(LegacyGunStore.materialize(tag, world.toFile()) && tag.getCompound("CNPCGunData").equals(gun),
                "an unresolved current reference cannot discard the legacy recovery path");
            tag = original.copy();
            CompoundTag inline = new CompoundTag(); inline.putString("Config", "{\"future\":99}");
            tag.put("CNPCGunData", inline);
            check(LegacyGunStore.materialize(tag, world.toFile()) && tag.getCompound("CNPCGunData").equals(inline), "inline or already restored current data wins");

            try (var output = Files.newOutputStream(file)) { NbtIo.writeCompressed(new CompoundTag(), output); }
            tag = original.copy();
            check(!LegacyGunStore.materialize(tag, world.toFile()) && tag.equals(original), "incomplete blobs retain references");
            tag.putString("CNPCGunStoreId", "../outside"); original = tag.copy();
            check(!LegacyGunStore.materialize(tag, world.toFile()) && tag.equals(original), "invalid IDs retain references");
            System.out.println("CNPCGUN_PERSISTENCE_CHECKS=7 PASSED");
        } finally {
            if (file != null) Files.deleteIfExists(file);
            try (var paths = Files.walk(world)) {
                for (Path path : paths.sorted(java.util.Comparator.reverseOrder()).toList()) Files.deleteIfExists(path);
            }
        }
    }
    private static void check(boolean condition, String message) { if (!condition) throw new AssertionError(message); }
}
