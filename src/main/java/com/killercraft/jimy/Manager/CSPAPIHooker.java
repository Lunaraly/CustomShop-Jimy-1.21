package com.killercraft.jimy.Manager;

import com.killercraft.jimy.CustomShop;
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
        CustomShop plugin = CustomShop.plugin;
        return plugin == null ? "2.0.3" : plugin.getDescription().getVersion();
    }

    @Override
    public String onPlaceholderRequest(Player player, String params) {
        if (player == null || params == null) return null;
        if (params.startsWith("cost_")) {
            String costId;
            String field;
            if (params.endsWith("_name")) {
                costId = params.substring("cost_".length(), params.length() - "_name".length());
                field = "name";
            } else if (params.endsWith("_bal")) {
                costId = params.substring("cost_".length(), params.length() - "_bal".length());
                field = "bal";
            } else {
                return null;
            }
            if (costId.isEmpty()) return null;
            String costName = costMap.get(costId);
            if (costName == null) return null;
            if (field.equals("name")) {
                return costName;
            } else {
                return String.valueOf(checkCost(player.getName(), costId));
            }
        }
        return null;
    }
}
