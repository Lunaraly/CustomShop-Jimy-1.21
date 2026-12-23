package com.killercraft.jimy.Manager;

import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import static com.killercraft.jimy.CustomShop.costMap;
import static com.killercraft.jimy.Utils.CSCostUtil.checkCost;

public class CSPAPIHooker extends PlaceholderExpansion {

    @Override
    public boolean canRegister() {
        return Bukkit.getPluginManager().getPlugin(getRequiredPlugin()) != null;
    }

    @Override
    public String getAuthor() {
        return "Jimy_Spirits";
    }

    @Override
    public String getIdentifier() {
        return "cshop";
    }

    @Override
    public String getRequiredPlugin() {
        return "CustomShop";
    }

    @Override
    public String getVersion() {
        return "2.0.0";
    }

    @Override
    public String onPlaceholderRequest(Player player, String params) {
        if (player == null || params == null) return null;
        if (params.startsWith("cost_")) {
            String[] split = params.split("_", 3);
            if (split.length < 3) return null;
            String costId = split[1];
            String costName = costMap.get(costId);
            if (costName == null) return null;
            if (split[2].equals("name")) {
                return costName;
            } else if (split[2].equals("bal")) {
                return String.valueOf(checkCost(player.getName(), costId));
            }
        }
        return null;
    }
}
