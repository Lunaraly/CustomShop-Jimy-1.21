package com.killercraft.jimy.Utils;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Color code helpers without depending on the deprecated ChatColor enum.
 * Supports classic '&amp;' codes as well as hex colors written as
 * &amp;#RRGGBB or §x§R§R§G§G§B§B.
 */
public final class CSColor {
    private static final Pattern HEX_AMP = Pattern.compile("&#([0-9a-fA-F]{6})");
    private static final Pattern HEX_SECTION = Pattern.compile("(?i)§x(§[0-9a-f]){6}");
    private static final Pattern CODE = Pattern.compile("&(?=[0-9a-fA-Fk-oK-OrRxX])");
    private static final Pattern STRIP = Pattern.compile("(?i)§[0-9a-fk-orx]");

    private CSColor() {
    }

    public static String color(String text) {
        if (text == null) return "";
        String converted = text;
        if (converted.indexOf("&#") >= 0) {
            Matcher matcher = HEX_AMP.matcher(converted);
            StringBuffer buffer = new StringBuffer();
            while (matcher.find()) {
                String hex = matcher.group(1);
                StringBuilder replacement = new StringBuilder("§x");
                for (int i = 0; i < hex.length(); i++) {
                    replacement.append('§').append(hex.charAt(i));
                }
                matcher.appendReplacement(buffer, Matcher.quoteReplacement(replacement.toString()));
            }
            matcher.appendTail(buffer);
            converted = buffer.toString();
        }
        return CODE.matcher(converted).replaceAll("§");
    }

    public static String stripColor(String text) {
        if (text == null) return "";
        String stripped = HEX_SECTION.matcher(text).replaceAll("");
        stripped = HEX_AMP.matcher(stripped).replaceAll("");
        return STRIP.matcher(stripped).replaceAll("");
    }
}
