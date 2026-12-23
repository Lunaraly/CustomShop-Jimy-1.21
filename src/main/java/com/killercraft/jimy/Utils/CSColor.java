package com.killercraft.jimy.Utils;

import java.util.regex.Pattern;

/**
 * Legacy '&amp;' color code helpers without depending on the deprecated ChatColor enum.
 */
public final class CSColor {
    private static final Pattern CODE = Pattern.compile("&(?=[0-9a-fA-Fk-oK-OrRxX])");
    private static final Pattern STRIP = Pattern.compile("(?i)§[0-9a-fk-orx]");

    private CSColor() {
    }

    public static String color(String text) {
        if (text == null) return "";
        return CODE.matcher(text).replaceAll("§");
    }

    public static String stripColor(String text) {
        if (text == null) return "";
        return STRIP.matcher(text).replaceAll("");
    }
}
