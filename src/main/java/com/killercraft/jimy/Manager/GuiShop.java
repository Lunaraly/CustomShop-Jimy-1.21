package com.killercraft.jimy.Manager;

import com.killercraft.jimy.Utils.CSColor;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.HumanEntity;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static com.killercraft.jimy.CustomShop.langMap;
import static com.killercraft.jimy.CustomShop.costMap;
import static com.killercraft.jimy.MySQL.CSUnicodeUtil.toWord;
import static com.killercraft.jimy.Utils.CSItemSaveUtil.getItemStack;
import static com.killercraft.jimy.Utils.CSItemSaveUtil.toData;

public class GuiShop {
    private int line;
    private HashMap<Integer, ItemStack> items;
    private String shopName;
    private Inventory shopInv;
    private CSShopHolder shopHolder;
    private Inventory editInv;
    private CSShopHolder editHolder;

    public GuiShop(int line, String shopName) {
        this.line = line;
        this.shopName = shopName;
        this.items = new HashMap<>();
    }

    public GuiShop(ResultSet result) throws SQLException {
        this.shopName = toWord(result.getString(1));
        this.line = result.getInt(2);
        String itemStrings = result.getString(3);
        items = new HashMap<>();
        if (itemStrings != null && !itemStrings.isEmpty()) {
            atStringsSetItems(itemStrings);
        }
    }

    /**
     * The inventory is created lazily on the main thread: GuiShop instances are also built
     * from ResultSet on async MySQL threads, and Bukkit.createInventory must not run there.
     */
    private void ensureShopInv() {
        if (shopInv != null) return;
        if (shopHolder == null) shopHolder = new CSShopHolder(shopName, CSShopHolder.Type.SHOP);
        shopInv = Bukkit.createInventory(shopHolder, Math.max(9, line * 9), CSColor.color(toWord(shopName)));
        shopHolder.setInventory(shopInv);
    }

    public void atStringsSetItems(String itemDatas) {
        if (itemDatas == null || itemDatas.isEmpty()) return;
        if (itemDatas.contains("$")) {
            String[] item = itemDatas.split("\\$");
            for (String s : item) {
                if (s.isEmpty()) continue;
                String[] data = s.split("#", 2);
                if (data.length < 2) continue;
                try {
                    int slot = Integer.parseInt(data[0]);
                    ItemStack stack = getItemStack(data[1]);
                    if (stack != null) {
                        items.put(slot, stack);
                    }
                } catch (NumberFormatException ignored) {
                }
            }
        } else {
            String[] data = itemDatas.split("#", 2);
            if (data.length < 2) return;
            try {
                int slot = Integer.parseInt(data[0]);
                ItemStack stack = getItemStack(data[1]);
                if (stack != null) {
                    items.put(slot, stack);
                }
            } catch (NumberFormatException ignored) {
            }
        }
    }

    public String getItemsString() {
        StringBuilder s = new StringBuilder();
        for (Map.Entry<Integer, ItemStack> entry : items.entrySet()) {
            String data = toData(entry.getValue());
            if (data == null) continue;
            if (s.length() > 0) s.append('$');
            s.append(entry.getKey()).append('#').append(data);
        }
        return s.toString();
    }

    public void openShop(Player player) {
        ensureShopInv();
        player.openInventory(shopInv);
    }

    public void openEditInv(Player player) {
        if (editInv == null || editInv.getSize() != line * 9) {
            editHolder = new CSShopHolder(shopName, CSShopHolder.Type.EDIT);
            editInv = Bukkit.createInventory(editHolder, line * 9, CSColor.color("[E]" + toWord(shopName)));
            editHolder.setInventory(editInv);
        }
        editInv.clear();
        for (Map.Entry<Integer, ItemStack> entry : items.entrySet()) {
            editInv.setItem(entry.getKey(), entry.getValue());
        }
        player.openInventory(editInv);
    }

    public void refresh() {
        HashMap<Integer, ItemStack> itemsChange = new HashMap<>();
        for (Map.Entry<Integer, ItemStack> e : items.entrySet()) {
            ItemStack stack = e.getValue();
            if (stack == null) continue;
            if (!stack.hasItemMeta()) continue;
            ItemMeta meta = stack.getItemMeta();
            if (meta == null) continue;
            List<String> loreList = meta.getLore();
            if (loreList == null) continue;
            HashMap<Integer, String> changeMap = new HashMap<>();
            int i = 0;
            for (String lore : loreList) {
                if (lore != null && lore.startsWith("s~")) {
                    String[] loreSplit = lore.split("~");
                    if (loreSplit.length >= 4 && loreSplit[1].equalsIgnoreCase("daylimit")) {
                        // Format: s~daylimit~<HH.mm>~<remaining>~<max>. Older items only have
                        // 4 parts; treat their current remaining value as the maximum.
                        String max = loreSplit.length >= 5 ? loreSplit[4] : loreSplit[3];
                        changeMap.put(i, "s~daylimit~" + loreSplit[2] + "~" + max + "~" + max);
                    } else if (loreSplit.length >= 5 && loreSplit[1].equalsIgnoreCase("randomtime")) {
                        try {
                            String[] time = loreSplit[2].split("\\.");
                            int hour = Integer.parseInt(time[0]);
                            int min = Integer.parseInt(time[1]);
                            int randomHour = (int) (Math.random() * 24);
                            int randomMin = (int) (Math.random() * 60);
                            int nextHour = randomHour + hour;
                            int nextMin = randomMin + min;
                            if (nextMin >= 60) {
                                nextMin -= 60;
                                nextHour += 1;
                            }
                            if (nextHour >= 24) nextHour -= 24;
                            String randomS = randomHour + "." + randomMin;
                            String nextS = nextHour + "." + nextMin;
                            changeMap.put(i, "s~randomtime~" + loreSplit[2] + "~" + randomS + "~" + nextS);
                        } catch (RuntimeException ignored) {
                        }
                    }
                }
                i++;
            }
            if (!changeMap.isEmpty()) {
                for (Map.Entry<Integer, String> change : changeMap.entrySet()) {
                    loreList.set(change.getKey(), change.getValue());
                }
                meta.setLore(loreList);
                stack.setItemMeta(meta);
            }
            itemsChange.put(e.getKey(), stack);
        }
        for (Map.Entry<Integer, ItemStack> change : itemsChange.entrySet()) {
            items.put(change.getKey(), change.getValue());
        }
    }

    public void closeAllInv(String message) {
        if (shopInv == null && editInv == null) return;
        List<HumanEntity> viewers = shopInv == null ? new ArrayList<>() : new ArrayList<>(shopInv.getViewers());
        if (editInv != null) {
            for (HumanEntity he : new ArrayList<>(editInv.getViewers())) {
                if (!viewers.contains(he)) viewers.add(he);
            }
        }
        for (HumanEntity he : viewers) {
            if (he instanceof Player) {
                Player player = (Player) he;
                if (message != null) player.sendMessage(message);
                player.closeInventory();
            }
        }
    }

    public Inventory getShopInventory() {
        ensureShopInv();
        return shopInv;
    }

    private ItemStack formatItem(ItemStack oldStack) {
        if (oldStack == null || oldStack.getType() == Material.AIR) return null;
        ItemStack stack = oldStack.clone();
        ItemMeta meta = stack.getItemMeta();
        if (meta == null) return stack;
        List<String> lores = meta.getLore();
        if (lores == null) return stack;
        List<String> buyLores = new ArrayList<>();
        List<String> mLores = new ArrayList<>();
        List<String> keptLores = new ArrayList<>();
        boolean remove = false;
        boolean noLimit = false;
        boolean lock = false;
        for (String lore : lores) {
            if (lore == null) continue;
            if (lore.startsWith("b~")) {
                String[] loreSplit = lore.split("~");
                String buyLore = "";
                String type = loreSplit.length > 1 ? loreSplit[1] : "none";
                if (type.equalsIgnoreCase("eco") && loreSplit.length > 2) {
                    buyLore = langMap.getOrDefault("EcoString", "").replace("<value>", loreSplit[2]);
                } else if (type.equalsIgnoreCase("point") && loreSplit.length > 2) {
                    buyLore = langMap.getOrDefault("PointString", "").replace("<value>", loreSplit[2]);
                } else if (type.equalsIgnoreCase("item") && loreSplit.length > 3) {
                    buyLore = langMap.getOrDefault("ItemString", "")
                            .replace("<item>", loreSplit[2]).replace("<value>", loreSplit[3]);
                } else if (type.equalsIgnoreCase("ia") && loreSplit.length > 3) {
                    buyLore = langMap.getOrDefault("IaString", "")
                            .replace("<item>", loreSplit[2]).replace("<value>", loreSplit[3]);
                } else if (type.equalsIgnoreCase("id") && loreSplit.length > 4) {
                    if (com.killercraft.jimy.Utils.CSItemsAdderHook.looksLikeId(loreSplit[2])) {
                        buyLore = langMap.getOrDefault("IaString", "")
                                .replace("<item>", loreSplit[2]).replace("<value>", loreSplit[4]);
                    } else {
                        buyLore = langMap.getOrDefault("IdString", "")
                                .replace("<item>", loreSplit[3]).replace("<value>", loreSplit[4]);
                    }
                } else if (type.equalsIgnoreCase("none")) {
                    buyLore = langMap.getOrDefault("NoneString", "");
                } else if (type.equalsIgnoreCase("perm") && loreSplit.length > 2) {
                    buyLore = langMap.getOrDefault("PermString", "").replace("<perm>", loreSplit[2]);
                } else if (type.equalsIgnoreCase("cost") && loreSplit.length > 3) {
                    if (costMap.containsKey(loreSplit[2])) {
                        buyLore = langMap.getOrDefault("CostString", "")
                                .replace("<cost>", costMap.get(loreSplit[2])).replace("<value>", loreSplit[3]);
                    }
                } else {
                    buyLore = lore;
                }
                if (!buyLore.isEmpty()) buyLores.add(buyLore);
            } else if (lore.startsWith("m~")) {
                if (lore.contains("~")) {
                    String[] loreSplit = lore.split("~", 2);
                    mLores.add(loreSplit[1]);
                } else {
                    buyLores.add(lore);
                }
            } else if (lore.startsWith("s~")) {
                String[] loreSplit = lore.split("~");
                if (loreSplit.length > 1 && loreSplit[1].equalsIgnoreCase("limit") && loreSplit.length > 2) {
                    mLores.add(langMap.getOrDefault("Limit", "").replace("<value>", loreSplit[2]));
                } else if (loreSplit.length > 1 && loreSplit[1].equalsIgnoreCase("daylimit")) {
                    if (loreSplit.length < 4) {
                        noLimit = true;
                    } else {
                        mLores.add(langMap.getOrDefault("DayLimit", "").replace("<value>", loreSplit[3]));
                    }
                } else if (loreSplit.length > 3 && loreSplit[1].equalsIgnoreCase("daytime")) {
                    if (checkTimeItem(loreSplit[2], loreSplit[3])) {
                        if (!lock) remove = true;
                    } else {
                        lock = true;
                        remove = false;
                    }
                } else if (loreSplit.length > 1 && loreSplit[1].equalsIgnoreCase("randomtime")) {
                    if (loreSplit.length < 5) {
                        noLimit = true;
                    } else if (checkTimeItem(loreSplit[3], loreSplit[4])) {
                        if (!lock) remove = true;
                    } else {
                        lock = true;
                        remove = false;
                    }
                }
            } else {
                keptLores.add(lore);
            }
        }
        if (remove || noLimit) return null;
        for (int i = 0; i < keptLores.size(); i++) {
            String lore = keptLores.get(i);
            if (lore.contains("<player>")) {
                keptLores.set(i, lore.replace("<player>", langMap.getOrDefault("PlayerString", "")));
            }
        }
        keptLores.add(langMap.getOrDefault("SplitString", ""));
        keptLores.addAll(buyLores);
        if (!mLores.isEmpty()) {
            keptLores.add(langMap.getOrDefault("SplitMsgString", ""));
            keptLores.addAll(mLores);
        }
        meta.setLore(keptLores);
        stack.setItemMeta(meta);
        return stack;
    }

    public HashMap<Integer, ItemStack> getItems() {
        return items;
    }

    public int getLine() {
        return line;
    }

    public void setItems(HashMap<Integer, ItemStack> items) {
        this.items = items == null ? new HashMap<>() : new HashMap<>(items);
        refreshItems();
    }

    public void refreshItems() {
        ensureShopInv();
        shopInv.clear();
        int size = line * 9;
        for (Map.Entry<Integer, ItemStack> entry : items.entrySet()) {
            Integer slot = entry.getKey();
            if (slot == null || slot < 0 || slot >= size) continue;
            shopInv.setItem(slot, formatItem(entry.getValue()));
        }
    }

    public String getShopName() {
        return shopName;
    }

    public void setShopName(String shopName) {
        this.shopName = shopName;
    }

    public void setLine(int line) {
        this.line = line;
    }

    /**
     * Returns true when the given "HH.mm" window is outside of the allowed time.
     */
    private boolean checkTimeItem(String time1, String time2) {
        int now = minutesNow();
        int start = parseTime(time1);
        int end = parseTime(time2);
        if (start < 0 || end < 0) return false;
        if (start < end) {
            return now < start || now >= end;
        } else if (start > end) {
            return now >= end && now < start;
        } else {
            return now != start;
        }
    }

    private int minutesNow() {
        Calendar calendar = Calendar.getInstance();
        return calendar.get(Calendar.HOUR_OF_DAY) * 60 + calendar.get(Calendar.MINUTE);
    }

    private int parseTime(String time) {
        if (time == null) return -1;
        String[] parts = time.trim().split("[.:]");
        if (parts.length < 1) return -1;
        try {
            int hour = Integer.parseInt(parts[0].trim());
            int minute = parts.length > 1 ? Integer.parseInt(parts[1].trim()) : 0;
            if (hour < 0 || hour > 23 || minute < 0 || minute > 59) return -1;
            return hour * 60 + minute;
        } catch (NumberFormatException e) {
            return -1;
        }
    }
}
