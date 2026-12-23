package com.killercraft.jimy.Listeners;

import com.killercraft.jimy.Manager.CSShopHolder;
import com.killercraft.jimy.Utils.CSCostUtil;
import com.killercraft.jimy.Utils.CSUtil;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryAction;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.UUID;

import static com.killercraft.jimy.CustomShop.invClickCooldownMap;
import static com.killercraft.jimy.CustomShop.langMap;
import static com.killercraft.jimy.CustomShop.plugin;
import static com.killercraft.jimy.MySQL.CustomShopDatabase.enableMySQL;
import static com.killercraft.jimy.Utils.CSUtil.clickShop;
import static com.killercraft.jimy.Utils.CSUtil.closeShop;

public class CSInvListener implements Listener {

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        if (!enableMySQL || plugin == null || !plugin.isEnabled()) return;
        String name = event.getPlayer().getName();
        // Warm the balance cache off the main thread so placeholders do not start at 0.
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> CSCostUtil.refreshCache(name));
    }

    @EventHandler
    public void onClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player)) return;
        Player player = (Player) event.getWhoClicked();
        Inventory top = event.getView().getTopInventory();
        if (!(top.getHolder() instanceof CSShopHolder holder)) return;

        if (holder.getType() == CSShopHolder.Type.EDIT) {
            ClickType ct = event.getClick();
            if (ct == ClickType.SHIFT_RIGHT || ct == ClickType.NUMBER_KEY || ct == ClickType.SHIFT_LEFT
                    || ct == ClickType.SWAP_OFFHAND || event.getAction() == InventoryAction.COLLECT_TO_CURSOR) {
                event.setCancelled(true);
                player.sendMessage(langMap.getOrDefault("NoShift", ""));
                return;
            }
            if (event.getRawSlot() >= top.getSize()) return;
            ItemStack cursor = event.getCursor();
            if (cursor == null || cursor.getType() == Material.AIR) return;
            if (isForbiddenInEdit(cursor)) {
                event.setCancelled(true);
                player.sendMessage(langMap.getOrDefault("NoShopItem", ""));
            }
            return;
        }

        event.setCancelled(true);
        if (event.getRawSlot() < 0 || event.getRawSlot() >= top.getSize()) return;
        ItemStack current = event.getCurrentItem();
        if (current == null || !current.hasItemMeta()) return;
        UUID uuid = player.getUniqueId();
        if (invClickCooldownMap.containsKey(uuid) || !CSUtil.clickingPlayers.add(uuid)) {
            player.sendMessage(langMap.getOrDefault("NoClick", ""));
            return;
        }
        invClickCooldownMap.put(uuid, 3);
        clickShop(holder.getShopName(), player, event.getRawSlot());
    }

    @EventHandler
    public void onClose(InventoryCloseEvent event) {
        Inventory top = event.getView().getTopInventory();
        if (top.getHolder() instanceof CSShopHolder holder && holder.getType() == CSShopHolder.Type.EDIT) {
            closeShop(holder.getShopName(), top);
        }
    }

    @EventHandler
    public void onDrag(InventoryDragEvent event) {
        if (!(event.getWhoClicked() instanceof Player)) return;
        Player player = (Player) event.getWhoClicked();
        Inventory top = event.getView().getTopInventory();
        if (!(top.getHolder() instanceof CSShopHolder holder)) return;

        if (holder.getType() == CSShopHolder.Type.EDIT) {
            ItemStack cursor = event.getOldCursor();
            if (cursor == null || cursor.getType() == Material.AIR) return;
            for (int rawSlot : event.getRawSlots()) {
                if (rawSlot < top.getSize() && isForbiddenInEdit(cursor)) {
                    event.setCancelled(true);
                    player.sendMessage(langMap.getOrDefault("NoShopItem", ""));
                    return;
                }
            }
        } else {
            event.setCancelled(true);
        }
    }

    private boolean isForbiddenInEdit(ItemStack stack) {
        if (stack != null && stack.hasItemMeta()) {
            ItemMeta meta = stack.getItemMeta();
            if (meta != null && meta.hasLore()) {
                for (String lore : meta.getLore()) {
                    if (lore != null && lore.startsWith("b~")) {
                        return true;
                    }
                }
            }
        }
        return false;
    }
}
