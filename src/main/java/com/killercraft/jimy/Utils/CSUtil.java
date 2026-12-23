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
import java.util.Deque;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedDeque;
import java.util.concurrent.atomic.AtomicBoolean;

import static com.killercraft.jimy.ConfigManager.CSConfig.update;
import static com.killercraft.jimy.ConfigManager.CSDataUtil.*;
import static com.killercraft.jimy.CustomShop.*;
import static com.killercraft.jimy.CustomShopAPI.deleteCost;
import static com.killercraft.jimy.MySQL.CustomShopDatabase.enableMySQL;
import static com.killercraft.jimy.Utils.CSItemUtil.*;
import static com.killercraft.jimy.Utils.CSItemUtil.takeIdNeed;

public class CSUtil {

    /** Players whose purchase is currently being processed (prevents double-spend on slow MySQL queries). */
    public static final Set<UUID> clickingPlayers = ConcurrentHashMap.newKeySet();
    /**
     * Per-shop purchase queues for MySQL mode. Purchases of the same shop are processed one at
     * a time (load shop -> deduct -> persist) so concurrent buyers can neither oversell limited
     * stock nor overwrite each other's stock changes with a stale snapshot.
     */
    private static final ConcurrentHashMap<String, Deque<Runnable>> shopPurchaseQueues = new ConcurrentHashMap<>();
    private static final Set<String> shopPurchaseBusy = ConcurrentHashMap.newKeySet();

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

    private static boolean isAdminSender(CommandSender sender) {
        return !(sender instanceof Player) || sender.hasPermission("customshop.admin");
    }

    public static void sendList(CommandSender sender) {
        if (!isAdminSender(sender)) return;
        if (!enableMySQL) {
            sender.sendMessage(msg("ShopList"));
            String title = CSColor.color("&f") + ">> ";
            for (String name : customShops.keySet()) {
                sender.sendMessage(title + name);
            }
        } else {
            Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
                HashMap<String, GuiShop> cshops = getShops();
                Bukkit.getScheduler().runTask(plugin, () -> {
                    sender.sendMessage(msg("ShopList"));
                    String title = CSColor.color("&f") + ">> ";
                    for (String name : cshops.keySet()) {
                        sender.sendMessage(title + name);
                    }
                });
            });
        }
    }

    public static void sendCostList(CommandSender sender) {
        String costTitle = msg("CostTitle");
        String costName = msg("CostName");
        String sep = CSColor.color("&a") + "=============CustomShop=============";
        if (!enableMySQL) {
            sender.sendMessage(sep);
            for (String costId : costMap.keySet()) {
                sender.sendMessage(costTitle + costId + " " + costName + costMap.get(costId));
            }
            sender.sendMessage(sep);
        } else {
            Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
                HashMap<String, String> costs = csb.getCosts();
                Bukkit.getScheduler().runTask(plugin, () -> {
                    sender.sendMessage(sep);
                    for (String costId : costs.keySet()) {
                        sender.sendMessage(costTitle + costId + " " + costName + costs.get(costId));
                    }
                    sender.sendMessage(sep);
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
                        markRefreshDirty();
                        refresh = true;
                    }
                } else {
                    refreshShops.put(shopName, day);
                    markRefreshDirty();
                    refresh = true;
                }
                if (refresh) {
                    gs.refresh();
                    markShopsDirty();
                }
                gs.refreshItems();
                gs.openShop(player);
            } else {
                player.sendMessage(msg("NoShop"));
            }
        } else {
            enqueueShopPurchase(shopName, () -> processOpenShop(player, shopName));
        }
    }

    /**
     * Loads a shop, applies the daily reset when needed and persists the reset limits before
     * the shop is shown. Runs inside the per-shop queue so it cannot race a purchase.
     */
    private static void processOpenShop(Player player, String shopName) {
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            GuiShop gs;
            try {
                gs = csb.selectShop(shopName);
                if (gs != null) {
                    Integer shopDay = csb.selectRefresh(shopName);
                    // A failed query (null) must not be treated as a new day: that would reset limits.
                    if (shopDay != null && day != shopDay) {
                        if (shopDay == -1) csb.deleteRefresh(shopName);
                        csb.insertRefresh(shopName, day);
                        gs.refresh();
                        csb.updateShop(gs);
                    }
                }
            } catch (Throwable t) {
                plugin.getLogger().warning("Loading shop data failed: " + t);
                gs = null;
            }
            final GuiShop loaded = gs;
            try {
                Bukkit.getScheduler().runTask(plugin, () -> {
                    try {
                        if (loaded == null) {
                            player.sendMessage(msg("NoShop"));
                        } else {
                            loaded.refreshItems();
                            loaded.openShop(player);
                        }
                    } finally {
                        completeShopPurchase(shopName);
                    }
                });
            } catch (Throwable t) {
                completeShopPurchase(shopName);
            }
        });
    }

    public static void openEditInv(Player player, String rawShopName) {
        if (!player.hasPermission("customshop.admin")) return;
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

    public static void refreshShop(CommandSender sender, String rawShopName) {
        if (!isAdminSender(sender)) return;
        String shopName = color(rawShopName);
        if (!enableMySQL) {
            if (customShops.containsKey(shopName)) {
                GuiShop gs = customShops.get(shopName);
                boolean refresh = false;
                if (refreshShops.containsKey(shopName)) {
                    int rday = refreshShops.get(shopName);
                    if (day != rday) {
                        refreshShops.put(shopName, day);
                        markRefreshDirty();
                        refresh = true;
                    }
                } else {
                    refreshShops.put(shopName, day);
                    markRefreshDirty();
                    refresh = true;
                }
                if (refresh) {
                    gs.refresh();
                    markShopsDirty();
                }
                gs.refreshItems();
                sender.sendMessage(msg("ShopRefresh"));
            } else {
                sender.sendMessage(msg("NoShop"));
            }
        } else {
            enqueueShopPurchase(shopName, () -> processRefreshShop(sender, shopName));
        }
    }

    private static void processRefreshShop(CommandSender sender, String shopName) {
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            GuiShop gs;
            try {
                gs = csb.selectShop(shopName);
                if (gs != null) {
                    Integer shopDay = csb.selectRefresh(shopName);
                    if (shopDay != null && day != shopDay) {
                        if (shopDay == -1) csb.deleteRefresh(shopName);
                        csb.insertRefresh(shopName, day);
                        gs.refresh();
                        csb.updateShop(gs);
                    }
                }
            } catch (Throwable t) {
                plugin.getLogger().warning("Refreshing shop data failed: " + t);
                gs = null;
            }
            final GuiShop loaded = gs;
            try {
                Bukkit.getScheduler().runTask(plugin, () -> {
                    try {
                        if (loaded == null) {
                            sender.sendMessage(msg("NoShop"));
                        } else {
                            loaded.refreshItems();
                            sender.sendMessage(msg("ShopRefresh"));
                        }
                    } finally {
                        completeShopPurchase(shopName);
                    }
                });
            } catch (Throwable t) {
                completeShopPurchase(shopName);
            }
        });
    }

    public static void createShop(CommandSender sender, String[] args) {
        if (!isAdminSender(sender)) return;
        int line;
        try {
            line = Integer.parseInt(args[2]);
        } catch (NumberFormatException e) {
            sender.sendMessage(msg("LineNull"));
            return;
        }
        String shopName = color(args[1]);
        if (line < 1 || line > 6) {
            sender.sendMessage(msg("LineNull"));
            return;
        }
        if (shopName.contains(".")) {
            sender.sendMessage(CSColor.color("&c商店名不能包含 \".\""));
            return;
        }
        if (!enableMySQL) {
            if (!customShops.containsKey(shopName)) {
                customShops.put(shopName, new GuiShop(line, shopName));
                saveShops();
                sender.sendMessage(msg("ShopCreate"));
            } else {
                sender.sendMessage(msg("AlreadyCreate"));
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
                Bukkit.getScheduler().runTask(plugin, () -> sender.sendMessage(finalMessage));
            });
        }
    }

    public static void deleteShop(CommandSender sender, String rawShopName) {
        if (!isAdminSender(sender)) return;
        String shopName = color(rawShopName);
        if (!enableMySQL) {
            if (customShops.containsKey(shopName)) {
                GuiShop gs = customShops.get(shopName);
                gs.closeAllInv(msg("DeleteClose"));
                customShops.remove(shopName);
                refreshShops.remove(shopName);
                saveShops();
                saveRefresh();
                sender.sendMessage(msg("ShopDelete"));
            } else {
                sender.sendMessage(msg("NoShop"));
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
                    sender.sendMessage(finalMessage);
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

    public static boolean upLoadShopCostData() {
        return upLoadShopCostData(new HashMap<>(customShops));
    }

    /**
     * Uploads local shops/refresh/costs to MySQL inside a single transaction, so a failure
     * midway can no longer leave the tables emptied by the old TRUNCATE-based approach.
     */
    public static boolean upLoadShopCostData(Map<String, GuiShop> shops) {
        File file = new File(root, "config.yml");
        FileConfiguration config = load(file);
        ConfigurationSection costs = config.getConfigurationSection("Costs");
        HashMap<String, String> thisCosts = new HashMap<>();
        if (costs != null) {
            for (String temp : costs.getKeys(false)) {
                String value = costs.getString(temp);
                if (value != null) thisCosts.put(temp, CSColor.color(value));
            }
        }
        boolean ok = csb.replaceShopData(shops, new HashMap<>(refreshShops), thisCosts);
        if (ok) {
            HashMap<String, String> latest = csb.loadCosts();
            if (latest != null) costMap = latest;
        }
        return ok;
    }

    public static boolean upLoadPlayerData() {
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
        return csb.replacePlayerData(playerCostsMap);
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
            // Keep every non-air item, including plain vanilla items without meta/lore.
            if (stack != null && !stack.getType().isAir()) {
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
            if (!plugin.isEnabled()) {
                // onDisable closes open EDIT views after the plugin was flagged disabled;
                // scheduling an async task there would throw, so persist synchronously.
                GuiShop gs = csb.selectShop(shopName);
                if (gs != null) {
                    gs.setItems(items);
                    csb.updateShop(gs);
                }
                return;
            }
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
            try {
                GuiShop gs = customShops.get(shopName);
                if (gs == null) {
                    player.sendMessage(msg("NoShop"));
                    return;
                }
                handleClick(gs, player, slot, false, null, null);
            } finally {
                clickingPlayers.remove(player.getUniqueId());
            }
        } else {
            enqueueShopPurchase(shopName, () -> processShopPurchase(shopName, player, slot));
        }
    }

    private static void enqueueShopPurchase(String shopName, Runnable task) {
        Deque<Runnable> queue = shopPurchaseQueues.computeIfAbsent(shopName, k -> new ConcurrentLinkedDeque<>());
        queue.add(task);
        if (shopPurchaseBusy.add(shopName)) {
            runNextShopPurchase(shopName);
        }
    }

    private static void runNextShopPurchase(String shopName) {
        Deque<Runnable> queue = shopPurchaseQueues.get(shopName);
        Runnable task = queue == null ? null : queue.poll();
        if (task == null) {
            shopPurchaseBusy.remove(shopName);
            // A task may have been enqueued between poll() and remove(): re-check so it is
            // never left waiting for a queue that is no longer marked busy.
            queue = shopPurchaseQueues.get(shopName);
            if (queue != null && !queue.isEmpty() && shopPurchaseBusy.add(shopName)) {
                runNextShopPurchase(shopName);
            }
            return;
        }
        try {
            task.run();
        } catch (Throwable t) {
            plugin.getLogger().warning("Purchase task failed: " + t);
            completeShopPurchase(shopName);
        }
    }

    private static void completeShopPurchase(String shopName) {
        runNextShopPurchase(shopName);
    }

    private static void processShopPurchase(String shopName, Player player, int slot) {
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            GuiShop loadedShop;
            HashMap<String, Integer> loadedBalances;
            try {
                // Always reload the shop inside the serialized task so the stock check sees
                // the result of the previous purchase instead of a stale snapshot.
                loadedShop = csb.selectShop(shopName);
                loadedBalances = loadedShop == null ? null : csb.loadPlayerData(player.getName());
            } catch (Throwable t) {
                plugin.getLogger().warning("Loading shop data failed: " + t);
                loadedShop = null;
                loadedBalances = null;
            }
            final GuiShop gs = loadedShop;
            final HashMap<String, Integer> balances = loadedBalances;
            try {
                Bukkit.getScheduler().runTask(plugin, () -> {
                    AtomicBoolean finished = new AtomicBoolean(false);
                    Runnable done = () -> {
                        if (finished.compareAndSet(false, true)) {
                            clickingPlayers.remove(player.getUniqueId());
                            completeShopPurchase(shopName);
                        }
                    };
                    if (gs == null) {
                        player.sendMessage(msg("NoShop"));
                        done.run();
                        return;
                    }
                    try {
                        handleClick(gs, player, slot, true, balances, done);
                    } catch (Throwable t) {
                        plugin.getLogger().warning("Handling purchase failed: " + t);
                        done.run();
                    }
                });
            } catch (Throwable t) {
                clickingPlayers.remove(player.getUniqueId());
                completeShopPurchase(shopName);
            }
        });
    }

    private static int parsePositiveInt(String text) {
        try {
            int value = Integer.parseInt(text.trim());
            return value > 0 ? value : -1;
        } catch (RuntimeException e) {
            return -1;
        }
    }

    /**
     * Runs the purchase pre-check on the main thread. In MySQL mode, custom-currency
     * deductions are executed off the main thread; in that case this returns true and the
     * caller must not release {@link #clickingPlayers} until the async callback finishes.
     */
    private static void handleClick(GuiShop gs, Player player, int slot, boolean mysql,
                                    Map<String, Integer> costBalances, Runnable onDone) {
        HashMap<Integer, ItemStack> items = gs.getItems();
        if (!items.containsKey(slot)) { finishDone(onDone); return; }
        ItemStack stack = items.get(slot);
        if (stack == null || !stack.hasItemMeta()) { finishDone(onDone); return; }
        ItemMeta oMeta = stack.getItemMeta();
        if (oMeta == null) { finishDone(onDone); return; }
        List<String> lores = oMeta.getLore();
        if (lores == null) { finishDone(onDone); return; }

        // Reject sold-out items before charging the player.
        for (String lore : lores) {
            if (lore == null || !lore.startsWith("s~")) continue;
            String[] s = lore.split("~");
            try {
                if (s.length > 2 && s[1].equalsIgnoreCase("limit")
                        && Integer.parseInt(s[2].trim()) <= 0) {
                    player.sendMessage(msg("NoStock"));
                    finishDone(onDone);
                    return;
                }
                if (s.length > 3 && s[1].equalsIgnoreCase("daylimit")
                        && Integer.parseInt(s[3].trim()) <= 0) {
                    player.sendMessage(msg("NoStock"));
                    finishDone(onDone);
                    return;
                }
            } catch (NumberFormatException ignored) {
            }
        }

        boolean isBuy = false;
        List<String> takeList = new ArrayList<>();
        for (String lore : lores) {
            if (lore == null || !lore.startsWith("b~")) continue;
            String[] buy = lore.split("~");
            if (buy.length < 2) continue;
            try {
                switch (buy[1].toLowerCase()) {
                    case "eco": {
                        int need = buy.length > 2 ? parsePositiveInt(buy[2]) : -1;
                        isBuy = need > 0 && checkEcoNeed(need, player);
                        takeList.add(lore);
                        break;
                    }
                    case "point": {
                        int need = buy.length > 2 ? parsePositiveInt(buy[2]) : -1;
                        isBuy = need > 0 && checkPointNeed(need, player);
                        takeList.add(lore);
                        break;
                    }
                    case "item": {
                        int need = buy.length > 3 ? parsePositiveInt(buy[3]) : -1;
                        isBuy = need > 0 && checkItemNeed(buy[2], need, player);
                        takeList.add(lore);
                        break;
                    }
                    case "ia": {
                        int need = buy.length > 3 ? parsePositiveInt(buy[3]) : -1;
                        isBuy = need > 0 && checkIaNeed(buy[2], need, player);
                        takeList.add(lore);
                        break;
                    }
                    case "cost": {
                        int need = buy.length > 3 ? parsePositiveInt(buy[3]) : -1;
                        if (need > 0) {
                            int have = costBalances != null
                                    ? costBalances.getOrDefault(buy[2], 0)
                                    : CSCostUtil.checkCost(player.getName(), buy[2]);
                            isBuy = have >= need;
                        } else {
                            isBuy = false;
                        }
                        takeList.add(lore);
                        break;
                    }
                    case "id": {
                        int need = buy.length > 4 ? parsePositiveInt(buy[4]) : -1;
                        String spec = buy[2];
                        isBuy = need > 0 && (CSItemsAdderHook.looksLikeId(spec)
                                ? checkIaNeed(spec, need, player)
                                : checkIdNeed(spec, need, player));
                        takeList.add(lore);
                        break;
                    }
                    case "perm":
                        isBuy = buy.length > 2 && player.hasPermission(buy[2]);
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
            finishDone(onDone);
            return;
        }

        LinkedHashMap<String, Integer> costTakes = new LinkedHashMap<>();
        for (String take : takeList) {
            String[] buy = take.split("~");
            if (buy.length > 3 && buy[1].equalsIgnoreCase("cost")) {
                int need = parsePositiveInt(buy[3]);
                if (need > 0) costTakes.merge(buy[2], need, Integer::sum);
            }
        }

        if (mysql && !costTakes.isEmpty()) {
            // Deduct custom currencies on an async thread in one transaction, then come back
            // to the main thread to charge the remaining requirements and deliver the item.
            Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
                boolean deducted;
                try {
                    deducted = csb.takeCostsAtomic(player.getName(), costTakes);
                    if (deducted) CSCostUtil.decrementCaches(player.getName(), costTakes);
                } catch (Throwable t) {
                    plugin.getLogger().warning("Atomic cost deduction failed: " + t);
                    deducted = false;
                }
                final boolean ok = deducted;
                try {
                    Bukkit.getScheduler().runTask(plugin, () -> {
                        if (!ok) {
                            player.sendMessage(msg("NoNeed"));
                            finishDone(onDone);
                            return;
                        }
                        try {
                            finishPurchase(gs, player, slot, stack, oMeta, lores, items, takeList,
                                    true, true, costTakes, onDone);
                        } catch (Throwable t) {
                            plugin.getLogger().warning("Finishing purchase failed: " + t);
                            finishDone(onDone);
                        }
                    });
                } catch (Throwable t) {
                    finishDone(onDone);
                }
            });
            return;
        }

        finishPurchase(gs, player, slot, stack, oMeta, lores, items, takeList,
                mysql, false, null, onDone);
    }

    private static void finishDone(Runnable onDone) {
        if (onDone != null) onDone.run();
    }

    /**
     * Charges the remaining requirements and delivers the purchased item. In MySQL mode the
     * custom-currency part was already deducted atomically before this method is called.
     */
    private static void finishPurchase(GuiShop gs, Player player, int slot, ItemStack stack,
                                       ItemMeta oMeta, List<String> lores,
                                       HashMap<Integer, ItemStack> items, List<String> takeList,
                                       boolean mysql, boolean costAlreadyTaken,
                                       Map<String, Integer> costTakes, Runnable onDone) {
        for (String take : takeList) {
            String[] buy = take.split("~");
            if (buy.length < 2) continue;
            boolean ok = true;
            try {
                switch (buy[1].toLowerCase()) {
                    case "eco": {
                        int need = buy.length > 2 ? parsePositiveInt(buy[2]) : -1;
                        ok = need > 0 && takeEcoNeed(need, player);
                        break;
                    }
                    case "point": {
                        int need = buy.length > 2 ? parsePositiveInt(buy[2]) : -1;
                        ok = need > 0 && takePointNeed(need, player);
                        break;
                    }
                    case "item": {
                        int need = buy.length > 3 ? parsePositiveInt(buy[3]) : -1;
                        if (need > 0) takeItemNeed(buy[2], need, player); else ok = false;
                        break;
                    }
                    case "ia": {
                        int need = buy.length > 3 ? parsePositiveInt(buy[3]) : -1;
                        ok = need > 0 && takeIaNeed(buy[2], need, player);
                        break;
                    }
                    case "cost": {
                        if (costAlreadyTaken) {
                            ok = true;
                            break;
                        }
                        int need = buy.length > 3 ? parsePositiveInt(buy[3]) : -1;
                        ok = need > 0 && CSCostUtil.takeCost(player.getName(), buy[2], need);
                        break;
                    }
                    case "id": {
                        int need = buy.length > 4 ? parsePositiveInt(buy[4]) : -1;
                        String spec = buy[2];
                        if (need > 0) {
                            if (CSItemsAdderHook.looksLikeId(spec)) {
                                ok = takeIaNeed(spec, need, player);
                            } else {
                                takeIdNeed(spec, need, player);
                            }
                        } else {
                            ok = false;
                        }
                        break;
                    }
                    default:
                        break;
                }
            } catch (RuntimeException e) {
                ok = false;
            }
            if (!ok) {
                player.sendMessage(msg("NoNeed"));
                if (costAlreadyTaken && costTakes != null) {
                    // Refund first, then release the shop queue so the next purchase sees
                    // the restored balance.
                    CSCostUtil.refundCosts(player.getName(), costTakes, onDone);
                } else {
                    finishDone(onDone);
                }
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
            if (lore != null && lore.startsWith("s~")) {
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
                                    // Keep the original maximum as the 5th field so the daily
                                    // reset can restore it instead of the time window.
                                    String max = setting.length > 4 ? setting[4] : setting[3];
                                    changeMap.put(i, "s~daylimit~" + setting[2] + "~" + (limit - 1) + "~" + max);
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

        boolean persistScheduled = false;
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
                persistScheduled = true;
                try {
                    // Persist before releasing the per-shop queue so the next purchase loads
                    // the decremented stock instead of racing this write.
                    Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
                        try {
                            csb.updateShop(gs);
                        } finally {
                            finishDone(onDone);
                        }
                    });
                } catch (Throwable t) {
                    finishDone(onDone);
                }
            } else {
                markShopsDirty();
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

        if (!persistScheduled) {
            finishDone(onDone);
        }
    }
}
