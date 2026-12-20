import net.minecraft.nbt.*;
import net.minecraft.world.level.chunk.storage.RegionFile;
import net.minecraft.world.level.ChunkPos;
import java.io.*;
import java.nio.file.*;

public class CleanCactus {
    public static void main(String[] args) throws Exception {
        Path dir = Paths.get(args[0]);
        int chunks = 0, palettes = 0;
        try (DirectoryStream<Path> ds = Files.newDirectoryStream(dir, "*.mca")) {
            for (Path p : ds) {
                String fn = p.getFileName().toString();
                String[] sp = fn.substring(2, fn.length()-4).split("\\.");
                int rx = Integer.parseInt(sp[0]), rz = Integer.parseInt(sp[1]);
                try (RegionFile rf = new RegionFile(p, p.getParent(), true)) {
                    for (int i = 0; i < 1024; i++) {
                        ChunkPos cp = new ChunkPos(i % 32, i / 32);
                        CompoundTag tag;
                        try (DataInputStream raw = rf.m_63645_(cp)) {
                            if (raw == null) continue;
                            int type = raw.readUnsignedByte();
                            InputStream in = type == 1 ? new java.util.zip.GZIPInputStream(raw)
                                    : type == 2 ? new java.util.zip.InflaterInputStream(raw) : raw;
                            tag = NbtIo.m_128939_(in);
                        }
                        boolean changed = false;
                        ListTag sections = tag.m_128437_("sections", 10);
                        for (int si = 0; si < sections.size(); si++) {
                            CompoundTag sec = sections.m_128728_(si);
                            CompoundTag bs = sec.m_128469_("block_states");
                            ListTag pal = bs.m_128437_("palette", 10);
                            for (int pi = 0; pi < pal.size(); pi++) {
                                CompoundTag e = pal.m_128728_(pi);
                                String name = e.m_128461_("Name");
                                if (name.contains("cactus")) {
                                    e.m_128359_("Name", "minecraft:air");
                                    changed = true; palettes++;
                                }
                            }
                        }
                        if (changed) {
                            try (DataOutputStream out = rf.m_63678_(cp)) {
                                NbtIo.m_128941_(tag, out);
                            }
                            chunks++;
                        }
                    }
                }
            }
        }
        System.out.println("chunks=" + chunks + " cactusEntries=" + palettes);
    }
}
