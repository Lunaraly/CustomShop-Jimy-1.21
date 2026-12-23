package com.killercraft.jimy.Utils;

import com.killercraft.jimy.Manager.PlayerPointsHook;
import net.milkbowl.vault.economy.EconomyResponse;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import static com.killercraft.jimy.CustomShop.economy;

public class CSItemUtil {

    public static boolean checkItemNeed(String name, int need, Player player) {
        if (need <= 0) return false;
        Inventory inv = player.getInventory();
        int i = 0;
        for (int slot = 0; slot < 36; slot++) {
            ItemStack stack = inv.getItem(slot);
            if (stack != null && stack.hasItemMeta()) {
                ItemMeta meta = stack.getItemMeta();
                if (meta != null && meta.hasDisplayName() && name.equals(meta.getDisplayName())) {
                    i += stack.getAmount();
                }
            }
        }
        return i >= need;
    }

    public static boolean checkIdNeed(String idSpec, int need, Player player) {
        if (need <= 0) return false;
        Material material = resolveLegacyMaterial(idSpec);
        if (material == null) return false;
        Inventory inv = player.getInventory();
        int i = 0;
        for (int slot = 0; slot < 36; slot++) {
            ItemStack stack = inv.getItem(slot);
            if (stack != null && stack.getType() == material) {
                i += stack.getAmount();
            }
        }
        return i >= need;
    }

    public static void takeItemNeed(String name, int need, Player player) {
        if (need <= 0) return;
        Inventory inv = player.getInventory();
        for (int i = 0; i < 36 && need > 0; i++) {
            ItemStack stack = inv.getItem(i);
            if (stack == null || !stack.hasItemMeta()) continue;
            ItemMeta meta = stack.getItemMeta();
            if (meta == null || !meta.hasDisplayName() || !name.equals(meta.getDisplayName())) continue;
            int amount = stack.getAmount();
            if (amount > need) {
                stack.setAmount(amount - need);
                inv.setItem(i, stack);
                need = 0;
            } else {
                need -= amount;
                inv.setItem(i, null);
            }
        }
    }

    public static void takeIdNeed(String idSpec, int need, Player player) {
        if (need <= 0) return;
        Material material = resolveLegacyMaterial(idSpec);
        if (material == null) return;
        Inventory inv = player.getInventory();
        for (int i = 0; i < 36 && need > 0; i++) {
            ItemStack stack = inv.getItem(i);
            if (stack == null || stack.getType() != material) continue;
            int amount = stack.getAmount();
            if (amount > need) {
                stack.setAmount(amount - need);
                inv.setItem(i, stack);
                need = 0;
            } else {
                need -= amount;
                inv.setItem(i, null);
            }
        }
    }

    private static Material resolveLegacyMaterial(String idSpec) {
        if (idSpec == null) return null;
        String spec = idSpec.trim();
        Material material = Material.matchMaterial(spec);
        if (material != null) return material;
        try {
            String name = CSLegacyMaterial.nameForId(Integer.parseInt(spec));
            if (name == null) return null;
            material = Material.matchMaterial(name);
            if (material == null) {
                material = Material.matchMaterial("LEGACY_" + name);
            }
            return material;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    public static boolean checkCostNeed(String costId, int need, Player player) {
        return need > 0 && CSCostUtil.checkCost(player.getName(), costId) >= need;
    }

    public static boolean takeCostNeed(String costId, int need, Player player) {
        return need > 0 && CSCostUtil.takeCost(player.getName(), costId, need);
    }

    public static boolean checkEcoNeed(int need, Player player) {
        if (need <= 0 || economy == null) return false;
        return economy.getBalance(player) >= need;
    }

    public static boolean takeEcoNeed(int need, Player player) {
        if (need <= 0 || economy == null) return false;
        EconomyResponse response = economy.withdrawPlayer(player, need);
        return response != null && response.transactionSuccess();
    }

    public static boolean checkPointNeed(int need, Player player) {
        return need > 0 && PlayerPointsHook.isAvailable() && PlayerPointsHook.look(player.getUniqueId()) >= need;
    }

    public static boolean takePointNeed(int need, Player player) {
        return need > 0 && PlayerPointsHook.isAvailable() && PlayerPointsHook.take(player.getUniqueId(), need);
    }
}
