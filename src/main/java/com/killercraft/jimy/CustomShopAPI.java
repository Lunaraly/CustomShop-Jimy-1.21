package com.killercraft.jimy;

import com.killercraft.jimy.Utils.CSCostUtil;
import com.killercraft.jimy.Utils.CSColor;
import org.bukkit.configuration.file.FileConfiguration;

import java.io.File;
import java.io.IOException;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

import static com.killercraft.jimy.ConfigManager.CSConfig.load;
import static com.killercraft.jimy.ConfigManager.CSDataUtil.markPlayerDataDirty;
import static com.killercraft.jimy.ConfigManager.CSDataUtil.saveAtomic;
import static com.killercraft.jimy.CustomShop.*;
import static com.killercraft.jimy.MySQL.CustomShopDatabase.enableMySQL;

/**
 * Public static API used by other plugins / scripts.
 */
public class CustomShopAPI {

    public static void giveCost(String name, String costId, int i) {
        CSCostUtil.giveCost(name, costId, i);
    }

    public static boolean takeCost(String name, String costId, int i) {
        return CSCostUtil.takeCost(name, costId, i);
    }

    public static void delCost(String name, String costId, int i) {
        CSCostUtil.delCost(name, costId, i);
    }

    public static int checkCost(String name, String costId) {
        return CSCostUtil.checkCost(name, costId);
    }

    public static boolean createCost(String costId, String costName) {
        costName = CSColor.color(costName);
        if (!enableMySQL) {
            if (!costMap.containsKey(costId)) {
                HashMap<String, String> copy = new HashMap<>(costMap);
                copy.put(costId, costName);
                costMap = copy;
                File file = new File(root, "config.yml");
                FileConfiguration config = load(file);
                config.set("Costs." + costId, costName.replace('§', '&'));
                try {
                    saveAtomic(config, file);
                } catch (IOException e) {
                    e.printStackTrace();
                }
                return true;
            }
            return false;
        }
        boolean created = csb.insertNewCost(costId, costName);
        if (created) {
            HashMap<String, String> copy = new HashMap<>(costMap);
            copy.put(costId, costName);
            costMap = copy;
        }
        return created;
    }

    public static boolean renameCost(String costId, String costName) {
        costName = CSColor.color(costName);
        if (!enableMySQL) {
            if (costMap.containsKey(costId)) {
                HashMap<String, String> copy = new HashMap<>(costMap);
                copy.put(costId, costName);
                costMap = copy;
                File file = new File(root, "config.yml");
                FileConfiguration config = load(file);
                config.set("Costs." + costId, costName.replace('§', '&'));
                try {
                    saveAtomic(config, file);
                } catch (IOException e) {
                    e.printStackTrace();
                }
                return true;
            }
            return false;
        }
        boolean updated = csb.updateCost(costId, costName);
        if (updated) {
            HashMap<String, String> copy = new HashMap<>(costMap);
            copy.put(costId, costName);
            costMap = copy;
        }
        return updated;
    }

    public static boolean deleteCost(String costId, boolean clear) {
        if (!enableMySQL) {
            if (costMap.containsKey(costId)) {
                HashMap<String, String> copy = new HashMap<>(costMap);
                copy.remove(costId);
                costMap = copy;
                if (clear) clearCost(costId);
                File file = new File(root, "config.yml");
                FileConfiguration config = load(file);
                config.set("Costs." + costId, null);
                try {
                    saveAtomic(config, file);
                } catch (IOException e) {
                    e.printStackTrace();
                }
                return true;
            }
            return false;
        }
        boolean deleted = csb.deleteCosts(costId);
        if (deleted) {
            if (clear) csb.clearCost(costId);
            HashMap<String, String> copy = new HashMap<>(costMap);
            copy.remove(costId);
            costMap = copy;
            CSCostUtil.clearCostCache(costId);
        }
        return deleted;
    }

    public static void clearCost(String costId) {
        if (!enableMySQL) {
            Iterator<Map.Entry<String, HashMap<String, Integer>>> it1 = playerData.entrySet().iterator();
            while (it1.hasNext()) {
                Map.Entry<String, HashMap<String, Integer>> e1 = it1.next();
                HashMap<String, Integer> map1 = e1.getValue();
                map1.entrySet().removeIf(e2 -> e2.getKey().equalsIgnoreCase(costId));
                if (map1.isEmpty()) {
                    it1.remove();
                }
            }
            markPlayerDataDirty();
        } else {
            csb.clearCost(costId);
            CSCostUtil.clearCostCache(costId);
        }
    }

    public static String getCostName(String costId) {
        return costMap.get(costId);
    }

    public static String getCostId(String costName) {
        costName = CSColor.color(costName);
        for (Map.Entry<String, String> entry : costMap.entrySet()) {
            if (entry.getValue().equalsIgnoreCase(costName)) return entry.getKey();
        }
        return null;
    }
}
