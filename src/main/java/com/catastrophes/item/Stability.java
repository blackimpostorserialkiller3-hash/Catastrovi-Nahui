package com.catastrophes.item;

import com.catastrophes.registry.ModItems;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

public class Stability {
    public static boolean has(Player player) {
        Item charm = ModItems.STABILITY_CHARM.get();
        for (ItemStack stack : player.getInventory().items) {
            if (stack.is(charm)) {
                return true;
            }
        }
        return player.getOffhandItem().is(charm);
    }
}
