package com.killercraft.jimy.Utils;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.IllegalPluginAccessException;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import static com.killercraft.jimy.ConfigManager.CSDataUtil.markPlayerDataDirty;
import static com.killercraft.jimy.CustomShop.costMap;
import static com.killercraft.jimy.CustomShop.csb;
import static com.killercraft.jimy.CustomShop.langMap;
import static com.killercraft.jimy.CustomShop.playerData;
import static com.killercraft.jimy.CustomShop.plugin;
import static com.killercraft.jimy.MySQL.CustomShopDatabase.enableMySQL;

public class CSCostUtil {

    /**
     * Balance cache for MySQL mode. PlaceholderAPI requests and purchase pre-checks read this
     * cache instead of issuing a synchronous JDBC query on the main thread. It is filled on
     * first access, updated on every write and refreshed periodically for online players.
     */
    private static final ConcurrentHashMap<String, ConcurrentHashMap<String, Integer>> mysqlCache =
            new ConcurrentHashMap<>();
    /** Players whose cache load is already scheduled, to avoid duplicate async queries. */
    private static final Set<String> loadingPlayers = ConcurrentHashMap.newKeySet();

    public static String giveCost(String name, String costId, int i) {
        return giveCost(name, costId, i, null);
    }

    public static String giveCost(String name, String costId, int i, Runnable onSuccess) {
        if (i <= 0) return langMap.getOrDefault("CostLose", "");
        if (enableMySQL) {
            Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
                HashMap<String, String> nowCosts = csb.getCosts();
                if (nowCosts.containsKey(costId)) {
                    Integer newBalance = csb.addCostAtomic(name, costId, i);
                    if (newBalance == null) {
                        sendToPlayer(name, langMap.getOrDefault("CostLose", ""));
                        return;
                    }
                    putCache(name, costId, newBalance);
                    sendToPlayer(name, langMap.getOrDefault("AddCost", "")
                            .replace("<cost>", nowCosts.get(costId))
                            .replace("<value>", String.valueOf(newBalance)));
                    if (onSuccess != null) {
                        Bukkit.getScheduler().runTask(plugin, onSuccess);
                    }
                } else {
                    sendToPlayer(name, langMap.getOrDefault("CostLose", ""));
                }
            });
            return null;
        }
        if (!costMap.containsKey(costId)) return langMap.getOrDefault("CostLose", "");
        HashMap<String, Integer> pCosts = playerData.computeIfAbsent(name, k -> new HashMap<>());
        int newBalance = pCosts.getOrDefault(costId, 0) + i;
        if (newBalance <= 0) {
            pCosts.remove(costId);
            if (pCosts.isEmpty()) playerData.remove(name);
            newBalance = 0;
        } else {
            pCosts.put(costId, newBalance);
        }
        markPlayerDataDirty();
        if (onSuccess != null) onSuccess.run();
        return langMap.getOrDefault("AddCost", "")
                .replace("<cost>", costMap.get(costId))
                .replace("<value>", String.valueOf(newBalance));
    }

    public static boolean takeCost(String name, String costId, int i) {
        if (i <= 0) return false;
        if (enableMySQL) {
            Integer left = csb.takeCostAtomic(name, costId, i);
            if (left != null) {
                putCache(name, costId, left);
                return true;
            }
            return false;
        }
        HashMap<String, Integer> pCosts = playerData.get(name);
        if (pCosts == null) return false;
        int balance = pCosts.getOrDefault(costId, 0);
        if (balance < i) return false;
        int left = balance - i;
        if (left <= 0) {
            pCosts.remove(costId);
            if (pCosts.isEmpty()) playerData.remove(name);
        } else {
            pCosts.put(costId, left);
        }
        markPlayerDataDirty();
        return true;
    }

    public static String delCost(String name, String costId, int i) {
        if (i <= 0) return langMap.getOrDefault("CostLose", "");
        if (enableMySQL) {
            Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
                HashMap<String, String> nowCosts = csb.getCosts();
                String msg;
                if (nowCosts.containsKey(costId)) {
                    Integer left = csb.addCostAtomic(name, costId, -i);
                    if (left == null) {
                        msg = langMap.getOrDefault("CostLose", "");
                    } else {
                        putCache(name, costId, left);
                        msg = langMap.getOrDefault("DelCost", "")
                                .replace("<cost>", nowCosts.get(costId))
                                .replace("<value>", String.valueOf(left));
                    }
                } else {
                    msg = langMap.getOrDefault("CostLose", "");
                }
                sendToPlayer(name, msg);
            });
            return null;
        }
        if (!costMap.containsKey(costId)) return langMap.getOrDefault("CostLose", "");
        int left = 0;
        HashMap<String, Integer> pCosts = playerData.get(name);
        if (pCosts != null && pCosts.containsKey(costId)) {
            left = Math.max(0, pCosts.get(costId) - i);
            if (left <= 0) {
                pCosts.remove(costId);
                if (pCosts.isEmpty()) playerData.remove(name);
            } else {
                pCosts.put(costId, left);
            }
            markPlayerDataDirty();
        }
        return langMap.getOrDefault("DelCost", "")
                .replace("<cost>", costMap.get(costId))
                .replace("<value>", String.valueOf(left));
    }

    public static int checkCost(String name, String costId) {
        if (enableMySQL) {
            ConcurrentHashMap<String, Integer> cached = mysqlCache.get(name);
            if (cached == null) {
                // Never block the main thread on JDBC: return 0 for now and load in the
                // background, so placeholders catch up as soon as the query completes.
                if (Bukkit.isPrimaryThread()) {
                    scheduleCacheLoad(name);
                    return 0;
                }
                cached = loadIntoCache(name);
            }
            return cached == null ? 0 : cached.getOrDefault(costId, 0);
        }
        HashMap<String, Integer> pCosts = playerData.get(name);
        return pCosts == null ? 0 : pCosts.getOrDefault(costId, 0);
    }

    private static void scheduleCacheLoad(String name) {
        if (!enableMySQL || csb == null || plugin == null || !plugin.isEnabled()) return;
        if (!loadingPlayers.add(name)) return;
        try {
            Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
                try {
                    loadIntoCache(name);
                } finally {
                    loadingPlayers.remove(name);
                }
            });
        } catch (IllegalPluginAccessException e) {
            loadingPlayers.remove(name);
        }
    }

    /**
     * Loads a single player's balances into the cache (used by first access and by the
     * periodic online-player refresh). May be called from async threads.
     */
    public static void refreshCache(String name) {
        if (!enableMySQL || csb == null) return;
        loadIntoCache(name);
    }

    /**
     * Refreshes the cached balances of the given players. Called from the async SQL update task.
     */
    public static void refreshCache(List<String> names) {
        if (!enableMySQL || csb == null || names == null) return;
        for (String name : names) {
            if (name != null) loadIntoCache(name);
        }
    }

    private static ConcurrentHashMap<String, Integer> loadIntoCache(String name) {
        HashMap<String, Integer> loaded = csb.loadPlayerData(name);
        if (loaded == null) {
            // Query failed: keep whatever we had instead of reporting a zero balance.
            return mysqlCache.get(name);
        }
        ConcurrentHashMap<String, Integer> fresh = new ConcurrentHashMap<>(loaded);
        mysqlCache.put(name, fresh);
        return fresh;
    }

    private static void putCache(String name, String costId, int balance) {
        ConcurrentHashMap<String, Integer> map = mysqlCache.computeIfAbsent(name, k -> new ConcurrentHashMap<>());
        if (balance <= 0) {
            map.remove(costId);
        } else {
            map.put(costId, balance);
        }
    }

    private static void decrementCache(String name, String costId, int amount) {
        ConcurrentHashMap<String, Integer> map = mysqlCache.get(name);
        if (map == null) return;
        map.computeIfPresent(costId, (k, value) -> {
            int left = value - amount;
            return left > 0 ? left : null;
        });
    }

    /**
     * Applies a successful multi-cost deduction to the cache. Called from async threads.
     */
    public static void decrementCaches(String name, Map<String, Integer> costs) {
        if (costs == null || costs.isEmpty()) return;
        for (Map.Entry<String, Integer> entry : costs.entrySet()) {
            if (entry.getKey() != null && entry.getValue() != null) {
                decrementCache(name, entry.getKey(), entry.getValue());
            }
        }
    }

    /**
     * Refunds a multi-cost deduction that was taken before a later requirement failed.
     * Runs off the main thread and updates the cache with the new balances.
     */
    public static void refundCosts(String name, Map<String, Integer> costs) {
        refundCosts(name, costs, null);
    }

    /**
     * Same as {@link #refundCosts(String, Map)} but runs {@code onComplete} after the refund
     * was written (used to release a serialized shop purchase queue).
     */
    public static void refundCosts(String name, Map<String, Integer> costs, Runnable onComplete) {
        if (!enableMySQL || csb == null || costs == null || costs.isEmpty()) {
            if (onComplete != null) onComplete.run();
            return;
        }
        HashMap<String, Integer> copy = new HashMap<>(costs);
        try {
            Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
                try {
                    HashMap<String, Integer> updated = csb.addCostsAtomic(name, copy);
                    if (updated == null) {
                        clearPlayerCache(name);
                        return;
                    }
                    for (Map.Entry<String, Integer> entry : updated.entrySet()) {
                        putCache(name, entry.getKey(), entry.getValue() == null ? 0 : entry.getValue());
                    }
                } catch (Throwable t) {
                    clearPlayerCache(name);
                } finally {
                    if (onComplete != null) onComplete.run();
                }
            });
        } catch (Throwable t) {
            if (onComplete != null) onComplete.run();
        }
    }

    /**
     * Drops every cached balance of a cost (used after cost delete/clear).
     */
    public static void clearCostCache(String costId) {
        for (ConcurrentHashMap<String, Integer> map : mysqlCache.values()) {
            map.remove(costId);
        }
    }

    public static void clearPlayerCache(String name) {
        mysqlCache.remove(name);
    }

    public static void clearAllCache() {
        mysqlCache.clear();
    }

    private static void sendToPlayer(String name, String msg) {
        if (msg == null) return;
        Bukkit.getScheduler().runTask(plugin, () -> {
            Player player = Bukkit.getPlayer(name);
            if (player != null) player.sendMessage(msg);
        });
    }
}
