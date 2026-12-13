package de.tommod;

import net.minecraft.world.item.ItemStack;

final class ItemText {
    private ItemText() {
    }

    /** "64x Name" bzw. nur der Name. */
    static String label(ItemStack stack) {
        String name = stack.getHoverName().getString().replace("{", "(").replace("}", ")");
        return stack.getCount() > 1 ? stack.getCount() + "x " + name : name;
    }
}
