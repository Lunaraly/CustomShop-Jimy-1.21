package com.killercraft.jimy.Manager;

import org.bukkit.Bukkit;
import org.bukkit.plugin.Plugin;

import java.lang.reflect.Method;
import java.util.UUID;

/**
 * Reflection based PlayerPoints hook so the plugin keeps working with both the old
 * PlayerPoints 2.x API and the newer 3.x API without a compile-time dependency.
 */
public final class PlayerPointsHook {

    private static Object api;
    private static Method lookMethod;
    private static Method takeMethod;
    private static Method giveMethod;
    private static boolean available;

    private PlayerPointsHook() {
    }

    public static boolean setup() {
        available = false;
        api = null;
        lookMethod = takeMethod = giveMethod = null;
        Plugin points = Bukkit.getPluginManager().getPlugin("PlayerPoints");
        if (points == null) return false;
        try {
            Method getApi = points.getClass().getMethod("getAPI");
            Object instance = getApi.invoke(points);
            if (instance == null) return false;
            Method look = findMethod(instance.getClass(), "look", UUID.class);
            Method take = findMethod(instance.getClass(), "take", UUID.class, int.class);
            Method give = findMethod(instance.getClass(), "give", UUID.class, int.class);
            if (look == null || take == null || give == null) {
                Bukkit.getLogger().warning("[CustomShop] PlayerPoints API methods were not found; points support disabled.");
                return false;
            }
            api = instance;
            lookMethod = look;
            takeMethod = take;
            giveMethod = give;
            available = true;
            return true;
        } catch (Throwable t) {
            Bukkit.getLogger().warning("[CustomShop] Failed to hook PlayerPoints: " + t);
            return false;
        }
    }

    private static Method findMethod(Class<?> type, String name, Class<?>... params) {
        try {
            return type.getMethod(name, params);
        } catch (NoSuchMethodException e) {
            for (Class<?> iface : type.getInterfaces()) {
                Method m = findMethod(iface, name, params);
                if (m != null) return m;
            }
            return null;
        }
    }

    public static boolean isAvailable() {
        return available;
    }

    public static int look(UUID playerId) {
        if (!available) return 0;
        try {
            Object result = lookMethod.invoke(api, playerId);
            return result instanceof Number ? ((Number) result).intValue() : 0;
        } catch (Throwable t) {
            return 0;
        }
    }

    public static boolean take(UUID playerId, int amount) {
        if (!available) return false;
        try {
            Object result = takeMethod.invoke(api, playerId, amount);
            return !(result instanceof Boolean) || (Boolean) result;
        } catch (Throwable t) {
            return false;
        }
    }

    public static boolean give(UUID playerId, int amount) {
        if (!available) return false;
        try {
            Object result = giveMethod.invoke(api, playerId, amount);
            return !(result instanceof Boolean) || (Boolean) result;
        } catch (Throwable t) {
            return false;
        }
    }
}
