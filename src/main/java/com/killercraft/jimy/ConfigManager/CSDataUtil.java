package com.killercraft.jimy.ConfigManager;

import com.killercraft.jimy.CustomShop;
import com.killercraft.jimy.Manager.GuiShop;
import com.killercraft.jimy.Utils.CSColor;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.inventory.ItemStack;

import java.io.File;
import java.io.IOException;
import java.util.HashMap;
import java.util.Map;

import static com.killercraft.jimy.CustomShop.*;
import static com.killercraft.jimy.MySQL.CustomShopDatabase.enableMySQL;
import static com.killercraft.jimy.Utils.CSItemSaveUtil.getItemStack;
import static com.killercraft.jimy.Utils.CSItemSaveUtil.toData;

public class CSDataUtil {
    public static void saveData() {
        if (enableMySQL) return;
        File file = new File(CustomShop.root, "playerdata.yml");
        FileConfiguration data = load(file);
        for (String temp : data.getKeys(false)) {
            data.set(temp, null);
        }
        for (Map.Entry<String, HashMap<String, Integer>> playerEntry : playerData.entrySet()) {
            String name = playerEntry.getKey();
            HashMap<String, Integer> dat = playerEntry.getValue();
            if (dat == null) continue;
            for (Map.Entry<String, Integer> costEntry : dat.entrySet()) {
                if (costMap.containsKey(costEntry.getKey())) {
                    data.set(name + "." + costEntry.getKey(), costEntry.getValue());
                }
            }
        }
        try {
            data.save(file);
        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    public static void saveRefresh() {
        File file = new File(CustomShop.root, "refresh.yml");
        FileConfiguration ref = load(file);
        for (String name : ref.getKeys(false)) {
            ref.set(name, null);
        }
        for (Map.Entry<String, Integer> entry : refreshShops.entrySet()) {
            ref.set(entry.getKey(), entry.getValue());
        }
        try {
            ref.save(file);
        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    public static void loadData() {
        File file = new File(CustomShop.root, "playerdata.yml");
        FileConfiguration data = load(file);
        playerData.clear();
        for (String temp : data.getKeys(false)) {
            HashMap<String, Integer> playerCost = new HashMap<>();
            ConfigurationSection sec = data.getConfigurationSection(temp);
            if (sec == null) continue;
            for (String temp2 : sec.getKeys(false)) {
                if (costMap.containsKey(temp2)) {
                    playerCost.put(temp2, sec.getInt(temp2));
                }
            }
            playerData.put(temp, playerCost);
        }
    }

    public static void saveShops() {
        if (enableMySQL) return;
        File file = new File(CustomShop.root, "shops.yml");
        FileConfiguration shops = load(file);
        for (String temp : shops.getKeys(false)) {
            shops.set(temp, null);
        }
        for (Map.Entry<String, GuiShop> shopEntry : customShops.entrySet()) {
            String shopName = shopEntry.getKey();
            GuiShop gs = shopEntry.getValue();
            if (gs == null) continue;
            shops.set(shopName + ".Line", gs.getLine());
            HashMap<Integer, ItemStack> items = gs.getItems();
            if (items == null) continue;
            for (Map.Entry<Integer, ItemStack> itemEntry : items.entrySet()) {
                ItemStack stack = itemEntry.getValue();
                if (stack == null || stack.getType().isAir()) continue;
                String data = toData(stack);
                if (data != null) {
                    shops.set(shopName + ".Items." + itemEntry.getKey(), data);
                }
            }
        }
        try {
            shops.save(file);
        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    public static void loadShops() {
        File file = new File(CustomShop.root, "shops.yml");
        FileConfiguration shops = load(file);
        customShops.clear();
        for (String temp : shops.getKeys(false)) {
            int line = shops.getInt(temp + ".Line");
            if (line < 1 || line > 6) continue;
            String shopName = CSColor.color(temp);
            GuiShop gs = new GuiShop(line, shopName);
            HashMap<Integer, ItemStack> items = new HashMap<>();
            ConfigurationSection sec = shops.getConfigurationSection(temp + ".Items");
            if (sec != null) {
                for (String temp2 : sec.getKeys(false)) {
                    try {
                        int slot = Integer.parseInt(temp2);
                        if (slot < 0 || slot >= line * 9) continue;
                        ItemStack stack = getItemStack(sec.getString(temp2));
                        if (stack != null) {
                            items.put(slot, stack);
                        }
                    } catch (NumberFormatException ignored) {
                    }
                }
            }
            gs.setItems(items);
            customShops.put(shopName, gs);
        }
    }

    public static void loadRefresh() {
        File file = new File(CustomShop.root, "refresh.yml");
        FileConfiguration ref = load(file);
        refreshShops.clear();
        for (String temp : ref.getKeys(false)) {
            refreshShops.put(temp, ref.getInt(temp));
        }
    }

    public static FileConfiguration load(File file) {
        if (!file.exists()) {
            File parent = file.getParentFile();
            if (parent != null && !parent.exists()) parent.mkdirs();
            try {
                file.createNewFile();
            } catch (IOException e) {
                e.printStackTrace();
            }
        }
        return YamlConfiguration.loadConfiguration(file);
    }
}
