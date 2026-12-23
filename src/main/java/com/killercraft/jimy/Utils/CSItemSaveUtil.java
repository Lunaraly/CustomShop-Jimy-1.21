package com.killercraft.jimy.Utils;

import org.bukkit.inventory.ItemStack;
import org.bukkit.util.io.BukkitObjectInputStream;
import org.bukkit.util.io.BukkitObjectOutputStream;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.lang.reflect.Method;
import java.util.Base64;

/**
 * ItemStack serialization for 1.21+.
 *
 * <p>Paper servers expose {@link ItemStack#serializeAsBytes()} / {@link ItemStack#deserializeBytes(byte[])}
 * which preserve data components (enchantments, custom model data, etc.). Spigot servers fall back to
 * Bukkit object streams. Both formats are stored as Base64 with a short format prefix.</p>
 */
public class CSItemSaveUtil {

    private static final String PAPER_PREFIX = "p1:";
    private static final String BUKKIT_PREFIX = "b1:";

    private static final Method PAPER_SERIALIZE;
    private static final Method PAPER_DESERIALIZE;

    static {
        Method ser = null;
        Method deser = null;
        try {
            ser = ItemStack.class.getMethod("serializeAsBytes");
            deser = ItemStack.class.getMethod("deserializeBytes", byte[].class);
        } catch (Throwable ignored) {
            // Spigot or an older server without the Paper item byte API.
        }
        PAPER_SERIALIZE = ser;
        PAPER_DESERIALIZE = deser;
    }

    public static ItemStack getItemStack(String data) {
        if (data == null || data.isEmpty()) return null;
        String trimmed = data.trim();
        try {
            if (trimmed.startsWith(PAPER_PREFIX)) {
                return deserializePaper(trimmed.substring(PAPER_PREFIX.length()));
            }
            if (trimmed.startsWith(BUKKIT_PREFIX)) {
                return deserializeBukkit(trimmed.substring(BUKKIT_PREFIX.length()));
            }
            // Legacy data (saved by older CustomShop versions through ProtocolLib)
            // cannot be converted reliably; try the current formats before giving up.
            try {
                return deserializePaper(trimmed);
            } catch (Throwable ignored) {
            }
            try {
                return deserializeBukkit(trimmed);
            } catch (Throwable ignored) {
            }
            return null;
        } catch (Throwable ignored) {
            return null;
        }
    }

    public static String toData(ItemStack item) {
        if (item == null) return null;
        try {
            if (PAPER_SERIALIZE != null && PAPER_DESERIALIZE != null) {
                byte[] bytes = (byte[]) PAPER_SERIALIZE.invoke(item);
                if (bytes != null) {
                    return PAPER_PREFIX + Base64.getEncoder().encodeToString(bytes);
                }
            }
        } catch (Throwable ignored) {
        }
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            try (BukkitObjectOutputStream oos = new BukkitObjectOutputStream(out)) {
                oos.writeObject(item);
            }
            return BUKKIT_PREFIX + Base64.getEncoder().encodeToString(out.toByteArray());
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static ItemStack deserializePaper(String base64) throws Exception {
        if (PAPER_DESERIALIZE == null) {
            throw new UnsupportedOperationException("Paper item byte API is not available on this server");
        }
        byte[] bytes = Base64.getDecoder().decode(base64);
        return (ItemStack) PAPER_DESERIALIZE.invoke(null, (Object) bytes);
    }

    private static ItemStack deserializeBukkit(String base64) throws Exception {
        byte[] bytes = Base64.getDecoder().decode(base64);
        try (BukkitObjectInputStream ois = new BukkitObjectInputStream(new ByteArrayInputStream(bytes))) {
            Object o = ois.readObject();
            return o instanceof ItemStack ? (ItemStack) o : null;
        }
    }
}
