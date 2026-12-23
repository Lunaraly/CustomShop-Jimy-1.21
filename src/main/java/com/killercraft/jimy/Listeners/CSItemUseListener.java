package com.killercraft.jimy.Listeners;

import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.ItemMeta;

import static com.killercraft.jimy.CustomShop.costMap;
import static com.killercraft.jimy.CustomShop.langMap;
import static com.killercraft.jimy.Utils.CSCostUtil.giveCost;

public class CSItemUseListener implements Listener {
    @EventHandler
    public void onUse(PlayerInteractEvent event) {
        Action ac = event.getAction();
        if (ac != Action.RIGHT_CLICK_AIR && ac != Action.RIGHT_CLICK_BLOCK) return;
        if (event.getHand() != EquipmentSlot.HAND) return;
        Player player = event.getPlayer();
        PlayerInventory inv = player.getInventory();
        ItemStack stack = inv.getItemInMainHand();
        if (stack == null || stack.getType() == Material.AIR || !stack.hasItemMeta()) return;
        ItemMeta meta = stack.getItemMeta();
        if (meta == null || !meta.hasLore()) return;
        String costLore = langMap.getOrDefault("CostLore", "");
        if (costLore.isEmpty()) return;
        for (String lore : meta.getLore()) {
            if (lore == null || !lore.contains(costLore)) continue;
            String remaining = lore.replace(costLore, "");
            String costId = null;
            String matchedName = null;
            for (java.util.Map.Entry<String, String> entry : costMap.entrySet()) {
                String plainName = com.killercraft.jimy.Utils.CSColor.stripColor(entry.getValue());
                if (!plainName.isEmpty() && com.killercraft.jimy.Utils.CSColor.stripColor(remaining).contains(plainName)) {
                    costId = entry.getKey();
                    matchedName = plainName;
                    break;
                }
            }
            if (costId == null) continue;
            String rest = com.killercraft.jimy.Utils.CSColor.stripColor(remaining).replace(matchedName, "");
            java.util.regex.Matcher matcher = java.util.regex.Pattern.compile("[xX×]\\s*(\\d+)").matcher(rest);
            if (!matcher.find()) continue;
            int num;
            try {
                num = Integer.parseInt(matcher.group(1));
            } catch (NumberFormatException e) {
                continue;
            }
            if (num > 0) {
                String msg = giveCost(player.getName(), costId, num);
                if (msg != null) player.sendMessage(msg);
                int amount = stack.getAmount();
                if (amount > 1) {
                    stack.setAmount(amount - 1);
                    inv.setItemInMainHand(stack);
                } else {
                    inv.setItemInMainHand(null);
                }
                event.setCancelled(true);
            }
            break;
        }
    }
}
