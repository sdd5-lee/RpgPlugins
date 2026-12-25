package org.rpg.rpgSkill.mythic;

import org.bukkit.plugin.java.JavaPlugin;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

/** 기본 스킬 효과를 MythicMobs의 팩 폴더에 넣는다. */
public final class SkillPack {

    private SkillPack() {
    }

    /** 이미 있는 파일은 고친 내용이 사라지지 않게 그대로 둔다. 새로 넣은 파일이 있으면 true. */
    public static boolean install(JavaPlugin plugin, Path mythicFolder, List<String> files) throws IOException {
        Path pack = packsFolder(mythicFolder).resolve("RpgSkill");
        boolean installed = copy(plugin, "mythic/packinfo.yml", pack.resolve("packinfo.yml"));
        for (String file : files) {
            installed |= copy(plugin, "mythic/" + file, pack.resolve("files").resolve(file));
        }
        return installed;
    }

    /** 대소문자를 구분하는 서버에서도 이미 있는 폴더를 쓴다. */
    private static Path packsFolder(Path mythicFolder) throws IOException {
        if (Files.isDirectory(mythicFolder)) {
            try (Stream<Path> children = Files.list(mythicFolder)) {
                Path found = children.filter(path -> Files.isDirectory(path) && path.getFileName().toString().equalsIgnoreCase("packs"))
                        .findFirst().orElse(null);
                if (found != null) return found;
            }
        }
        return mythicFolder.resolve("packs");
    }

    public static boolean copy(JavaPlugin plugin, String resource, Path target) throws IOException {
        if (Files.exists(target)) return false;
        try (InputStream in = plugin.getResource(resource)) {
            if (in == null) throw new IOException("jar에 파일이 없습니다: " + resource);
            Files.createDirectories(target.getParent());
            Files.copy(in, target);
        }
        return true;
    }
}
