package com.killercraft.jimy.Utils;

import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;

import java.lang.reflect.Method;

/**
 * Reflection based ItemsAdder hook.
 *
 * <p>Custom items are identified through the {@code itemsadder:item} persistent data key that
 * ItemsAdder writes on every custom item, with {@code CustomStack.byItemStack} as a fallback.
 * Creating items uses {@code CustomStack.getInstance(id).getItemStack()} when ItemsAdder is
 * installed. Everything is optional: without ItemsAdder the hook reports unavailable and the
 * plugin keeps working with vanilla items.</p>
 */
public final class CSItemsAdderHook {

    private static boolean available;
    private static Method getInstanceMethod;
    private static Method getItemStackMethod;
    private static Method getNamespacedIdMethod;
    private static Method byItemStackMethod;
    private static NamespacedKey itemKey;
    private static NamespacedKey legacyIdKey;
    private static NamespacedKey legacyNamespaceKey;

    private CSItemsAdderHook() {
    }

    public static boolean setup() {
        available = false;
        getInstanceMethod = null;
        getItemStackMethod = null;
        getNamespacedIdMethod = null;
        byItemStackMethod = null;
        itemKey = null;
        legacyIdKey = null;
        legacyNamespaceKey = null;
        Plugin plugin = Bukkit.getPluginManager().getPlugin("ItemsAdder");
        if (plugin == null || !plugin.isEnabled()) {
            return false;
        }
        try {
            ClassLoader loader = plugin.getClass().getClassLoader();
            Class<?> customStack = Class.forName("dev.lone.itemsadder.api.CustomStack", true, loader);
            getInstanceMethod = customStack.getMethod("getInstance", String.class);
            getItemStackMethod = customStack.getMethod("getItemStack");
            try {
                getNamespacedIdMethod = customStack.getMethod("getNamespacedID");
            } catch (NoSuchMethodException e) {
                getNamespacedIdMethod = customStack.getMethod("getNamespacedId");
            }
            try {
                byItemStackMethod = customStack.getMethod("byItemStack", ItemStack.class);
            } catch (NoSuchMethodException ignored) {
                // Older ItemsAdder builds do not expose byItemStack; PDC detection still works.
            }
            itemKey = NamespacedKey.fromString("itemsadder:item");
            legacyIdKey = NamespacedKey.fromString("itemsadder:id");
            legacyNamespaceKey = NamespacedKey.fromString("itemsadder:namespace");
            available = true;
            return true;
        } catch (Throwable t) {
            available = false;
            getInstanceMethod = null;
            getItemStackMethod = null;
            getNamespacedIdMethod = null;
            byItemStackMethod = null;
            return false;
        }
    }

    public static boolean isAvailable() {
        return available;
    }

    /**
     * Returns the ItemsAdder namespaced id of a custom item (for example {@code namespace:item}),
     * or null when the stack is not an ItemsAdder custom item.
     */
    public static String getCustomId(ItemStack stack) {
        if (!available || stack == null || stack.getType().isAir()) return null;
        String pdcId = readPdcId(stack);
        if (pdcId != null) return pdcId;
        if (byItemStackMethod != null && getNamespacedIdMethod != null) {
            try {
                Object customStack = byItemStackMethod.invoke(null, stack);
                if (customStack != null) {
                    Object id = getNamespacedIdMethod.invoke(customStack);
                    if (id instanceof String s && !s.isEmpty()) return s;
                }
            } catch (Throwable ignored) {
            }
        }
        return null;
    }

    public static boolean isCustomItem(ItemStack stack) {
        return getCustomId(stack) != null;
    }

    /**
     * Checks whether the stack is the ItemsAdder item with the given namespaced id.
     */
    public static boolean matches(ItemStack stack, String id) {
        if (id == null || id.isEmpty()) return false;
        String customId = getCustomId(stack);
        return customId != null && customId.equalsIgnoreCase(id);
    }

    /**
     * True when the spec looks like an ItemsAdder namespaced id rather than a Bukkit material
     * name or a legacy numeric id. Material names never contain a colon.
     */
    public static boolean looksLikeId(String spec) {
        return spec != null && spec.indexOf(':') > 0 && spec.indexOf(':') < spec.length() - 1;
    }

    /**
     * Builds an ItemStack from an ItemsAdder namespaced id. Returns null when ItemsAdder is not
     * installed or the id is unknown.
     */
    public static ItemStack getItemStack(String id) {
        if (!available || id == null || id.isEmpty()) return null;
        if (getInstanceMethod == null || getItemStackMethod == null) return null;
        try {
            Object customStack = getInstanceMethod.invoke(null, id);
            if (customStack == null) return null;
            Object result = getItemStackMethod.invoke(customStack);
            return result instanceof ItemStack ? ((ItemStack) result) : null;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static String readPdcId(ItemStack stack) {
        ItemMeta meta = stack.getItemMeta();
        if (meta == null) return null;
        PersistentDataContainer pdc = meta.getPersistentDataContainer();
        if (itemKey != null) {
            String id = pdc.get(itemKey, PersistentDataType.STRING);
            if (id != null && !id.isEmpty()) return id;
        }
        // Older ItemsAdder versions stored namespace and id in two separate keys.
        if (legacyIdKey != null && legacyNamespaceKey != null) {
            String id = pdc.get(legacyIdKey, PersistentDataType.STRING);
            String namespace = pdc.get(legacyNamespaceKey, PersistentDataType.STRING);
            if (id != null && !id.isEmpty()) {
                if (id.indexOf(':') > 0) return id;
                if (namespace != null && !namespace.isEmpty()) return namespace + ":" + id;
                return id;
            }
        }
        return null;
    }
}
