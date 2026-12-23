package com.killercraft.jimy.Runnables;

import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

import static com.killercraft.jimy.CustomShop.invClickCooldownMap;

public class CSInvCooldown implements Runnable {
    @Override
    public void run() {
        Iterator<Map.Entry<UUID, Integer>> it = invClickCooldownMap.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, Integer> e = it.next();
            int i = e.getValue() - 1;
            if (i <= 0) {
                it.remove();
            } else {
                e.setValue(i);
            }
        }
    }
}
