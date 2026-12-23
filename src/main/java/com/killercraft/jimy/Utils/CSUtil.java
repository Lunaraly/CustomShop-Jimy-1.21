package com.killercraft.jimy.Utils;

import com.killercraft.jimy.Manager.CSShopHolder;
import com.killercraft.jimy.Manager.GuiShop;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryView;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.io.File;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static com.killercraft.jimy.ConfigManager.CSConfig.update;
import static com.killercraft.jimy.ConfigManager.CSDataUtil.*;
import static com.killercraft.jimy.CustomShop.*;
import static com.killercraft.jimy.CustomShopAPI.deleteCost;
import static com.killercraft.jimy.MySQL.CustomShopDatabase.enableMySQL;
import static com.killercraft.jimy.Utils.CSItemUtil.*;
import static com.killercraft.jimy.Utils.CSItemUtil.takeIdNeed;

public class CSUtil {

    private static String msg(String key) {
        return langMap.getOrDefault(key, "");
    }

    private static String color(String text) {
        return CSColor.color(text);
    }

    public static HashMap<String, GuiShop> getShops() {
        if (enableMySQL) {
            return csb.getShops();
        }
        return customShops;
    }

    public static void sendList(Player player) {
        if (!enableMySQL) {
            if (!player.isOp()) return;
            player.sendMessage(msg("ShopList"));
            String title = CSColor.color("&f") + ">> ";
            for (String name : customShops.keySet()) {
                player.sendMessage(title + name);
            }
        } else {
            Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
                HashMap<String, GuiShop> cshops = getShops();
                Bukkit.getScheduler().runTask(plugin, () -> {
                    player.sendMessage(msg("ShopList"));
                    String title = CSColor.color("&f") + ">> ";
                    for (String name : cshops.keySet()) {
                        player.sendMessage(title + name);
                    }
                });
            });
        }
    }

    public static void sendCostList(Player player) {
        String costTitle = msg("CostTitle");
        String costName = msg("CostName");
        String sep = CSColor.color("&a") + "=============CustomShop=============";
        if (!enableMySQL) {
            player.sendMessage(sep);
            for (String costId : costMap.keySet()) {
                player.sendMessage(costTitle + costId + " " + costName + costMap.get(costId));
            }
            player.sendMessage(sep);
        } else {
            Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
                HashMap<String, String> costs = csb.getCosts();
                Bukkit.getScheduler().runTask(plugin, () -> {
                    player.sendMessage(sep);
                    for (String costId : costs.keySet()) {
                        player.sendMessage(costTitle + costId + " " + costName + costs.get(costId));
                    }
                    player.sendMessage(sep);
                });
            });
        }
    }

    public static void openShop(Player player, String rawShopName) {
        if (!player.hasPermission("customshop.open." + rawShopName)) {
            player.sendMessage(msg("NoPermission").replace("<perm>", "customshop.open." + rawShopName));
            return;
        }
        openShopUnchecked(player, rawShopName);
    }

    public static void openShopUnchecked(Player player, String rawShopName) {
        String shopName = color(rawShopName);
        if (!enableMySQL) {
            if (customShops.containsKey(shopName)) {
                GuiShop gs = customShops.get(shopName);
                boolean refresh = false;
                if (refreshShops.containsKey(shopName)) {
                    int rday = refreshShops.get(shopName);
                    if (day != rday) {
                        refreshShops.put(shopName, day);
                        refresh = true;
                    }
                } else {
                    refreshShops.put(shopName, day);
                    refresh = true;
                }
                if (refresh) {
                    gs.refresh();
                }
                gs.refreshItems();
                gs.openShop(player);
            } else {
                player.sendMessage(msg("NoShop"));
            }
        } else {
            Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
                HashMap<String, GuiShop> cshops = getShops();
                boolean refresh = false;
                int shopDay = csb.selectRefresh(shopName);
                if (day != shopDay) {
                    refresh = true;
                    if (shopDay == -1) csb.deleteRefresh(shopName);
                    csb.insertRefresh(shopName, day);
                }
                boolean finalRefresh = refresh;
                Bukkit.getScheduler().runTask(plugin, () -> {
                    if (cshops.containsKey(shopName)) {
                        GuiShop gs = cshops.get(shopName);
                        if (finalRefresh) {
                            gs.refresh();
                        }
                        gs.refreshItems();
                        gs.openShop(player);
                    } else {
                        player.sendMessage(msg("NoShop"));
                    }
                });
            });
        }
    }

    public static void openEditInv(Player player, String rawShopName) {
        if (!player.isOp()) return;
        String shopName = color(rawShopName);
        if (!enableMySQL) {
            if (customShops.containsKey(shopName)) {
                customShops.get(shopName).openEditInv(player);
            } else {
                player.sendMessage(msg("NoShop"));
            }
        } else {
            Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
                HashMap<String, GuiShop> cshops = getShops();
                Bukkit.getScheduler().runTask(plugin, () -> {
                    if (cshops.containsKey(shopName)) {
                        cshops.get(shopName).openEditInv(player);
                    } else {
                        player.sendMessage(msg("NoShop"));
                    }
                });
            });
        }
    }

    public static void refreshShop(Player player, String rawShopName) {
        if (!player.isOp()) return;
        String shopName = color(rawShopName);
        if (!enableMySQL) {
            if (customShops.containsKey(shopName)) {
                GuiShop gs = customShops.get(shopName);
                boolean refresh = false;
                if (refreshShops.containsKey(shopName)) {
                    int rday = refreshShops.get(shopName);
                    if (day != rday) {
                        refreshShops.put(shopName, day);
                        refresh = true;
                    }
                } else {
                    refreshShops.put(shopName, day);
                    refresh = true;
                }
                if (refresh) {
                    gs.refresh();
                }
                gs.refreshItems();
                player.sendMessage(msg("ShopRefresh"));
            } else {
                player.sendMessage(msg("NoShop"));
            }
        } else {
            Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
                HashMap<String, GuiShop> cshops = getShops();
                boolean refresh = false;
                int shopDay = csb.selectRefresh(shopName);
                if (day != shopDay) {
                    refresh = true;
                    if (shopDay == -1) csb.deleteRefresh(shopName);
                    csb.insertRefresh(shopName, day);
                }
                boolean finalRefresh = refresh;
                Bukkit.getScheduler().runTask(plugin, () -> {
                    if (cshops.containsKey(shopName)) {
                        GuiShop gs = cshops.get(shopName);
                        if (finalRefresh) {
                            gs.refresh();
                        }
                        gs.refreshItems();
                        player.sendMessage(msg("ShopRefresh"));
                    } else {
                        player.sendMessage(msg("NoShop"));
                    }
                });
            });
        }
    }

    public static void createShop(Player player, String[] args) {
        if (!player.isOp()) return;
        int line;
        try {
            line = Integer.parseInt(args[2]);
        } catch (NumberFormatException e) {
            player.sendMessage(msg("LineNull"));
            return;
        }
        String shopName = color(args[1]);
        if (line < 1 || line > 6) {
            player.sendMessage(msg("LineNull"));
            return;
        }
        if (!enableMySQL) {
            if (!customShops.containsKey(shopName)) {
                customShops.put(shopName, new GuiShop(line, shopName));
                saveShops();
                player.sendMessage(msg("ShopCreate"));
            } else {
                player.sendMessage(msg("AlreadyCreate"));
            }
        } else {
            Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
                String message;
                HashMap<String, GuiShop> cshops = getShops();
                if (!cshops.containsKey(shopName)) {
                    GuiShop gs = new GuiShop(line, shopName);
                    csb.insertShop(gs);
                    message = msg("ShopCreate");
                } else {
                    message = msg("AlreadyCreate");
                }
                String finalMessage = message;
                Bukkit.getScheduler().runTask(plugin, () -> player.sendMessage(finalMessage));
            });
        }
    }

    public static void deleteShop(Player player, String rawShopName) {
        if (!player.isOp()) return;
        String shopName = color(rawShopName);
        if (!enableMySQL) {
            if (customShops.containsKey(shopName)) {
                GuiShop gs = customShops.get(shopName);
                gs.closeAllInv(msg("DeleteClose"));
                customShops.remove(shopName);
                refreshShops.remove(shopName);
                saveShops();
                saveRefresh();
                player.sendMessage(msg("ShopDelete"));
            } else {
                player.sendMessage(msg("NoShop"));
            }
        } else {
            Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
                String message;
                HashMap<String, GuiShop> cshops = getShops();
                if (cshops.containsKey(shopName)) {
                    csb.deleteShopData(shopName);
                    csb.deleteRefresh(shopName);
                    message = msg("ShopDelete");
                } else {
                    message = msg("NoShop");
                }
                String finalMessage = message;
                Bukkit.getScheduler().runTask(plugin, () -> {
                    player.sendMessage(finalMessage);
                    closeAllPlayerCustomShop(shopName, "delete");
                });
            });
        }
    }

    public static void sendCosts(Player player) {
        player.sendMessage(msg("LeftCost"));
        if (!enableMySQL) {
            String pName = player.getName();
            HashMap<String, Integer> pCosts = playerData.get(pName);
            if (pCosts == null || pCosts.isEmpty()) {
                player.sendMessage(msg("NoCost"));
                return;
            }
            boolean send = false;
            for (String id : pCosts.keySet()) {
                if (costMap.containsKey(id)) {
                    send = true;
                    player.sendMessage(costMap.get(id) + CSColor.color("&6") + ">>: " + CSColor.color("&9") + pCosts.get(id));
                }
            }
            if (!send) player.sendMessage(msg("NoCost"));
        } else {
            Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
                HashMap<String, Integer> costs = csb.selectPlayerData(player.getName());
                HashMap<String, String> nowCosts = csb.getCosts();
                Bukkit.getScheduler().runTask(plugin, () -> {
                    boolean send = false;
                    for (String id : costs.keySet()) {
                        if (nowCosts.containsKey(id)) {
                            send = true;
                            player.sendMessage(nowCosts.get(id) + CSColor.color("&6") + ">>: " + CSColor.color("&9") + costs.get(id));
                        }
                    }
                    if (!send) player.sendMessage(msg("NoCost"));
                });
            });
        }
    }

    public static void reloadConfig(CommandSender sender) {
        String sep = CSColor.color("&a") + "=============CustomShop=============";
        // Close shop views before reloading so stale inventories cannot be edited.
        for (Player online : Bukkit.getOnlinePlayers()) {
            InventoryView view = online.getOpenInventory();
            if (view == null) continue;
            if (view.getTopInventory().getHolder() instanceof CSShopHolder) {
                online.closeInventory();
                online.sendMessage(msg("ReloadClose"));
            }
        }
        try {
            if (!enableMySQL) {
                saveData();
                saveShops();
                saveRefresh();
            }
            update();
            sender.sendMessage(sep);
            sender.sendMessage(CSColor.color("&a[CustomShop] Reload Config!"));
            sender.sendMessage(sep);
        } catch (Exception e) {
            sender.sendMessage(CSColor.color("&c[CustomShop] Reload failed: " + e.getMessage()));
            e.printStackTrace();
        }
    }

    public static void upLoadShopCostData() {
        if (customShops.size() >= 1) {
            csb.deleteAllShop();
            csb.deleteAllRefresh();
            for (GuiShop gs : customShops.values()) {
                csb.insertShop(gs);
            }
        }
        File file = new File(root, "config.yml");
        FileConfiguration config = load(file);
        ConfigurationSection costs = config.getConfigurationSection("Costs");
        HashMap<String, String> thisCosts = new HashMap<>();
        if (costs != null) {
            for (String temp : costs.getKeys(false)) {
                thisCosts.put(temp, CSColor.color(costs.getString(temp)));
            }
        }
        HashMap<String, String> sqlCosts = csb.getCosts();
        for (String costId : thisCosts.keySet()) {
            if (sqlCosts.containsKey(costId)) deleteCost(costId, false);
            csb.insertNewCost(costId, thisCosts.get(costId));
        }
    }

    public static void upLoadPlayerData() {
        File file = new File(root, "playerdata.yml");
        FileConfiguration data = load(file);
        HashMap<String, HashMap<String, Integer>> playerCostsMap = new HashMap<>();
        for (String temp : data.getKeys(false)) {
            ConfigurationSection sec = data.getConfigurationSection(temp);
            if (sec == null) continue;
            HashMap<String, Integer> playerCost = new HashMap<>();
            for (String temp2 : sec.getKeys(false)) {
                playerCost.put(temp2, sec.getInt(temp2));
            }
            playerCostsMap.put(temp, playerCost);
        }
        if (playerCostsMap.size() >= 1) {
            csb.deleteAllPlayerData();
            for (String name : playerCostsMap.keySet()) {
                HashMap<String, Integer> nowCosts = playerCostsMap.get(name);
                for (String costId : nowCosts.keySet()) {
                    csb.insertCost(name, costId, nowCosts.get(costId));
                }
            }
        }
    }

    public static void closeAllPlayerCustomShop(String shopName, String type) {
        for (Player player : Bukkit.getOnlinePlayers()) {
            InventoryView invv = player.getOpenInventory();
            if (invv == null) continue;
            Inventory inv = invv.getTopInventory();
            if (!(inv.getHolder() instanceof CSShopHolder holder)) continue;
            if (!shopName.equals(holder.getShopName())) continue;
            player.closeInventory();
            if (type.equalsIgnoreCase("delete")) {
                player.sendMessage(msg("DeleteClose"));
            } else if (type.equalsIgnoreCase("reload")) {
                player.sendMessage(msg("ReloadClose"));
            }
        }
    }

    public static void closeShop(String shopName, Inventory inv) {
        HashMap<Integer, ItemStack> items = new HashMap<>();
        for (int i = 0; i < inv.getSize(); i++) {
            ItemStack stack = inv.getItem(i);
            if (stack != null && stack.hasItemMeta()) {
                items.put(i, stack);
            }
        }
        if (!enableMySQL) {
            GuiShop gs = customShops.get(shopName);
            if (gs != null) {
                gs.setItems(items);
                customShops.put(shopName, gs);
                saveShops();
            }
        } else {
            Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
                GuiShop gs = csb.selectShop(shopName);
                if (gs != null) {
                    Bukkit.getScheduler().runTask(plugin, () -> {
                        gs.setItems(items);
                        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> csb.updateShop(gs));
                    });
                }
            });
        }
    }

    public static void clickShop(String shopName, Player player, int slot) {
        if (!enableMySQL) {
            GuiShop gs = customShops.get(shopName);
            if (gs == null) {
                player.sendMessage(msg("NoShop"));
                return;
            }
            handleClick(gs, player, slot, false);
        } else {
            Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
                GuiShop gs = csb.selectShop(shopName);
                if (gs == null) {
                    Bukkit.getScheduler().runTask(plugin, () -> player.sendMessage(msg("NoShop")));
                    return;
                }
                Bukkit.getScheduler().runTask(plugin, () -> handleClick(gs, player, slot, true));
            });
        }
    }

    private static void handleClick(GuiShop gs, Player player, int slot, boolean mysql) {
        HashMap<Integer, ItemStack> items = gs.getItems();
        if (!items.containsKey(slot)) return;
        ItemStack stack = items.get(slot);
        if (stack == null || !stack.hasItemMeta()) return;
        ItemMeta oMeta = stack.getItemMeta();
        if (oMeta == null) return;
        List<String> lores = oMeta.getLore();
        if (lores == null) return;

        boolean isBuy = false;
        List<String> takeList = new ArrayList<>();
        for (String lore : lores) {
            if (lore == null || !lore.startsWith("b")) continue;
            String[] buy = lore.split("~");
            if (buy.length < 2) continue;
            try {
                switch (buy[1].toLowerCase()) {
                    case "eco":
                        isBuy = checkEcoNeed(Integer.parseInt(buy[2]), player);
                        takeList.add(lore);
                        break;
                    case "point":
                        isBuy = checkPointNeed(Integer.parseInt(buy[2]), player);
                        takeList.add(lore);
                        break;
                    case "item":
                        isBuy = checkItemNeed(buy[2], Integer.parseInt(buy[3]), player);
                        takeList.add(lore);
                        break;
                    case "cost":
                        isBuy = checkCostNeed(buy[2], Integer.parseInt(buy[3]), player);
                        takeList.add(lore);
                        break;
                    case "id":
                        isBuy = checkIdNeed(buy[2], Integer.parseInt(buy[4]), player);
                        takeList.add(lore);
                        break;
                    case "perm":
                        isBuy = player.hasPermission(buy[2]);
                        break;
                    case "none":
                        isBuy = true;
                        break;
                    default:
                        isBuy = false;
                        break;
                }
            } catch (RuntimeException e) {
                isBuy = false;
            }
            if (!isBuy) break;
        }
        if (!isBuy) {
            player.sendMessage(msg("NoNeed"));
            return;
        }

        for (String take : takeList) {
            String[] buy = take.split("~");
            if (buy.length < 2) continue;
            boolean ok = true;
            try {
                switch (buy[1].toLowerCase()) {
                    case "eco":
                        ok = takeEcoNeed(Integer.parseInt(buy[2]), player);
                        break;
                    case "point":
                        ok = takePointNeed(Integer.parseInt(buy[2]), player);
                        break;
                    case "item":
                        takeItemNeed(buy[2], Integer.parseInt(buy[3]), player);
                        break;
                    case "cost":
                        ok = takeCostNeed(buy[2], Integer.parseInt(buy[3]), player);
                        break;
                    case "id":
                        takeIdNeed(buy[2], Integer.parseInt(buy[4]), player);
                        break;
                    default:
                        break;
                }
            } catch (RuntimeException e) {
                ok = false;
            }
            if (!ok) {
                player.sendMessage(msg("NoNeed"));
                return;
            }
        }

        ItemStack aStack = stack.clone();
        ItemMeta meta = aStack.getItemMeta();
        if (meta != null) {
            List<String> aLores = meta.getLore();
            if (aLores != null) {
                for (int i = 0; i < aLores.size(); i++) {
                    String aLore = aLores.get(i);
                    if (aLore != null && aLore.contains("<player>")) {
                        aLores.set(i, aLore.replace("<player>", player.getName()));
                    }
                }
                aLores.removeIf(aLore -> aLore != null
                        && (aLore.startsWith("b~") || aLore.startsWith("m~") || aLore.startsWith("s~")));
                meta.setLore(aLores.isEmpty() ? null : aLores);
            }
        }
        if (meta != null) aStack.setItemMeta(meta);

        boolean take = false;
        HashMap<Integer, String> changeMap = new HashMap<>();
        int i = 0;
        for (String lore : new ArrayList<>(lores)) {
            if (lore != null && lore.startsWith("s")) {
                String[] setting = lore.split("~");
                if (setting.length > 1) {
                    try {
                        switch (setting[1].toLowerCase()) {
                            case "close":
                                player.closeInventory();
                                break;
                            case "open":
                                if (setting.length > 2) openShop(player, setting[2]);
                                break;
                            case "limit": {
                                player.closeInventory();
                                int limit = Integer.parseInt(setting[2]);
                                if (limit <= 0) {
                                    player.sendMessage(msg("NoStock"));
                                    take = true;
                                } else {
                                    changeMap.put(i, "s~limit~" + (limit - 1));
                                }
                                break;
                            }
                            case "daylimit": {
                                player.closeInventory();
                                int limit = Integer.parseInt(setting[3]);
                                if (limit <= 0) {
                                    player.sendMessage(msg("NoStock"));
                                    take = true;
                                } else {
                                    changeMap.put(i, "s~daylimit~" + setting[2] + "~" + (limit - 1));
                                }
                                break;
                            }
                            case "cmd":
                                if (setting.length > 3) {
                                    CommandSender cs = "c".equals(setting[2])
                                            ? Bukkit.getConsoleSender() : player;
                                    Bukkit.dispatchCommand(cs, setting[3].replace("<player>", player.getName()));
                                }
                                break;
                            case "take":
                                take = true;
                                break;
                            default:
                                break;
                        }
                    } catch (RuntimeException ignored) {
                    }
                }
            }
            i++;
        }

        if (!changeMap.isEmpty()) {
            for (Map.Entry<Integer, String> change : changeMap.entrySet()) {
                int index = change.getKey();
                if (index >= 0 && index < lores.size()) {
                    lores.set(index, change.getValue());
                }
            }
            oMeta.setLore(lores);
            stack.setItemMeta(oMeta);
            items.put(slot, stack);
            gs.setItems(items);
            if (mysql) {
                Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> csb.updateShop(gs));
            }
        }

        if (!take) {
            HashMap<Integer, ItemStack> loseItems = player.getInventory().addItem(aStack);
            player.sendMessage(msg("BuyOK"));
            if (!loseItems.isEmpty()) {
                for (ItemStack stack1 : loseItems.values()) {
                    player.getWorld().dropItem(player.getLocation(), stack1);
                }
                player.sendMessage(msg("MaxItem"));
            }
        }
    }
}
