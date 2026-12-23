package com.killercraft.jimy.Utils;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.util.HashMap;

import static com.killercraft.jimy.CustomShop.costMap;
import static com.killercraft.jimy.CustomShop.csb;
import static com.killercraft.jimy.CustomShop.langMap;
import static com.killercraft.jimy.CustomShop.playerData;
import static com.killercraft.jimy.CustomShop.plugin;
import static com.killercraft.jimy.MySQL.CustomShopDatabase.enableMySQL;

public class CSCostUtil {

    public static String giveCost(String name, String costId, int i) {
        if (enableMySQL) {
            Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
                HashMap<String, Integer> costs = csb.selectPlayerData(name);
                HashMap<String, String> nowCosts = csb.getCosts();
                String msg;
                if (nowCosts.containsKey(costId)) {
                    int old = costs.getOrDefault(costId, 0);
                    csb.updatePlayerCost(name, costId, old + i);
                    msg = langMap.getOrDefault("AddCost", "")
                            .replace("<cost>", nowCosts.get(costId))
                            .replace("<value>", String.valueOf(old + i));
                } else {
                    msg = langMap.getOrDefault("CostLose", "");
                }
                sendToPlayer(name, msg);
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
        return langMap.getOrDefault("AddCost", "")
                .replace("<cost>", costMap.get(costId))
                .replace("<value>", String.valueOf(newBalance));
    }

    public static boolean takeCost(String name, String costId, int i) {
        if (i < 0) return false;
        if (enableMySQL) {
            HashMap<String, Integer> costs = csb.selectPlayerData(name);
            int balance = costs.getOrDefault(costId, 0);
            if (balance < i) return false;
            csb.updatePlayerCost(name, costId, balance - i);
            return true;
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
        return true;
    }

    public static String delCost(String name, String costId, int i) {
        if (enableMySQL) {
            Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
                HashMap<String, Integer> costs = csb.selectPlayerData(name);
                HashMap<String, String> nowCosts = csb.getCosts();
                String msg;
                if (nowCosts.containsKey(costId)) {
                    int old = costs.getOrDefault(costId, 0);
                    int left = Math.max(0, old - i);
                    csb.updatePlayerCost(name, costId, left);
                    msg = langMap.getOrDefault("DelCost", "")
                            .replace("<cost>", nowCosts.get(costId))
                            .replace("<value>", String.valueOf(left));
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
        }
        return langMap.getOrDefault("DelCost", "")
                .replace("<cost>", costMap.get(costId))
                .replace("<value>", String.valueOf(left));
    }

    public static int checkCost(String name, String costId) {
        if (enableMySQL) {
            return csb.selectPlayerData(name).getOrDefault(costId, 0);
        }
        HashMap<String, Integer> pCosts = playerData.get(name);
        return pCosts == null ? 0 : pCosts.getOrDefault(costId, 0);
    }

    private static void sendToPlayer(String name, String msg) {
        if (msg == null) return;
        Bukkit.getScheduler().runTask(plugin, () -> {
            Player player = Bukkit.getPlayer(name);
            if (player != null) player.sendMessage(msg);
        });
    }
}
