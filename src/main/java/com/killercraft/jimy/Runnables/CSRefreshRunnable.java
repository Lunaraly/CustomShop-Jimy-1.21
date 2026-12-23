package com.killercraft.jimy.Runnables;

import com.killercraft.jimy.Manager.GuiShop;

import static com.killercraft.jimy.ConfigManager.CSConfig.currentDay;
import static com.killercraft.jimy.CustomShop.customShops;
import static com.killercraft.jimy.CustomShop.day;

public class CSRefreshRunnable implements Runnable {
    @Override
    public void run() {
        day = currentDay();
        for (GuiShop gs : customShops.values()) {
            gs.refreshItems();
        }
    }
}
