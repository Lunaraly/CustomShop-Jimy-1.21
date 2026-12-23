package com.killercraft.jimy.Utils;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

/**
 * Maps legacy numeric material ids (1.12.2 era, used by the old "id~<id>~..." shop lore rule)
 * to modern Bukkit materials. Built from the 1.12.2 Spigot API at build time.
 */
public final class CSLegacyMaterial {
    private static volatile Map<Integer, String> legacyNames;

    private CSLegacyMaterial() {
    }

    private static Map<Integer, String> load() {
        Map<Integer, String> map = legacyNames;
        if (map == null) {
            synchronized (CSLegacyMaterial.class) {
                map = legacyNames;
                if (map == null) {
                    map = new HashMap<>();
                    try (InputStream in = CSLegacyMaterial.class.getResourceAsStream("/legacy-material-ids.txt")) {
                        if (in != null) {
                            BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
                            String line;
                            while ((line = reader.readLine()) != null) {
                                if (line.isEmpty() || line.startsWith("#")) continue;
                                int idx = line.indexOf('=');
                                if (idx <= 0) continue;
                                try {
                                    map.put(Integer.parseInt(line.substring(0, idx)), line.substring(idx + 1));
                                } catch (NumberFormatException ignored) {
                                }
                            }
                        }
                    } catch (IOException ignored) {
                    }
                    legacyNames = map;
                }
            }
        }
        return map;
    }

    public static String nameForId(int id) {
        return load().get(id);
    }
}
