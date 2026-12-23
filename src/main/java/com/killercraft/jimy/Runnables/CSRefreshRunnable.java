package com.killercraft.jimy.Runnables;

import com.killercraft.jimy.Manager.GuiShop;

import java.util.Calendar;

import static com.killercraft.jimy.CustomShop.customShops;
import static com.killercraft.jimy.CustomShop.day;

public class CSRefreshRunnable implements Runnable {
    @Override
    public void run() {
        day = Calendar.getInstance().get(Calendar.DAY_OF_YEAR);
        for (GuiShop gs : customShops.values()) {
            gs.refreshItems();
        }
    }
}
