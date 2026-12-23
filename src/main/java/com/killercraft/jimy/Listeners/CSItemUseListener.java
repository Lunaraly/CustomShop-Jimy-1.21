package com.killercraft.jimy.Listeners;

import com.killercraft.jimy.Utils.CSColor;
import com.killercraft.jimy.Utils.CSItemsAdderHook;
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

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static com.killercraft.jimy.CustomShop.costMap;
import static com.killercraft.jimy.CustomShop.iaCostItems;
import static com.killercraft.jimy.CustomShop.langMap;
import static com.killercraft.jimy.Utils.CSCostUtil.giveCost;

public class CSItemUseListener implements Listener {
    private static final Pattern AMOUNT_PATTERN = Pattern.compile("[xX×]\\s*(\\d+)");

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
        if (meta == null) return;

        // ItemsAdder custom items can be mapped to a currency in config.yml:
        //   ItemsAdder:
        //     CostItems:
        //       'namespace:item': merits
        String customId = CSItemsAdderHook.getCustomId(stack);
        if (customId != null) {
            String mappedCost = iaCostItems.get(customId.toLowerCase(Locale.ROOT));
            if (mappedCost != null) {
                int amount = parseIaAmount(meta.hasLore() ? meta.getLore() : null);
                if (amount > 0) {
                    event.setCancelled(true);
                    int heldSlot = player.getInventory().getHeldItemSlot();
                    String msg = giveCost(player.getName(), mappedCost, amount,
                            () -> consumeIa(player, customId, heldSlot));
                    if (msg != null) player.sendMessage(msg);
                    return;
                }
            }
        }

        if (!meta.hasLore()) return;
        String costLore = langMap.getOrDefault("CostLore", "");
        if (costLore.isEmpty()) return;
        for (String lore : meta.getLore()) {
            if (lore == null || !lore.contains(costLore)) continue;
            String remaining = lore.replace(costLore, "");
            String plainRemaining = CSColor.stripColor(remaining);
            String costId = null;
            String matchedName = null;
            for (Map.Entry<String, String> entry : costMap.entrySet()) {
                String plainName = CSColor.stripColor(entry.getValue());
                // Prefer the longest matching display name so "点数" cannot shadow "高级点数".
                if (!plainName.isEmpty() && plainRemaining.contains(plainName)
                        && (matchedName == null || plainName.length() > matchedName.length())) {
                    costId = entry.getKey();
                    matchedName = plainName;
                }
            }
            if (costId == null) continue;
            String rest = plainRemaining.replace(matchedName, "");
            Matcher matcher = AMOUNT_PATTERN.matcher(rest);
            if (!matcher.find()) continue;
            int num;
            try {
                num = Integer.parseInt(matcher.group(1));
            } catch (NumberFormatException e) {
                continue;
            }
            if (num > 0) {
                event.setCancelled(true);
                int heldSlot = player.getInventory().getHeldItemSlot();
                // The item is only consumed once the balance was actually granted; in MySQL
                // mode the callback runs on the main thread after the async write succeeded.
                // The original hotbar slot is consumed so switching slots during the async
                // write cannot leave the item uncharged.
                String msg = giveCost(player.getName(), costId, num, () -> consumeOne(player, costLore, heldSlot));
                if (msg != null) player.sendMessage(msg);
            }
            break;
        }
    }

    private int parseIaAmount(List<String> lores) {
        if (lores != null) {
            for (String lore : lores) {
                if (lore == null) continue;
                Matcher matcher = AMOUNT_PATTERN.matcher(CSColor.stripColor(lore));
                if (matcher.find()) {
                    try {
                        int value = Integer.parseInt(matcher.group(1));
                        if (value > 0) return value;
                    } catch (NumberFormatException ignored) {
                    }
                }
            }
        }
        return 1;
    }

    private void consumeIa(Player player, String customId, int slot) {
        PlayerInventory inv = player.getInventory();
        ItemStack hand = inv.getItem(slot);
        if (!CSItemsAdderHook.matches(hand, customId)) return;
        int amount = hand.getAmount();
        if (amount > 1) {
            hand.setAmount(amount - 1);
            inv.setItem(slot, hand);
        } else {
            inv.setItem(slot, null);
        }
    }

    private void consumeOne(Player player, String costLore, int slot) {
        PlayerInventory inv = player.getInventory();
        ItemStack hand = inv.getItem(slot);
        if (hand == null || hand.getType() == Material.AIR || !hand.hasItemMeta()) return;
        ItemMeta meta = hand.getItemMeta();
        if (meta == null || !meta.hasLore()) return;
        boolean match = false;
        for (String lore : meta.getLore()) {
            if (lore != null && lore.contains(costLore)) {
                match = true;
                break;
            }
        }
        if (!match) return;
        int amount = hand.getAmount();
        if (amount > 1) {
            hand.setAmount(amount - 1);
            inv.setItem(slot, hand);
        } else {
            inv.setItem(slot, null);
        }
    }
}
