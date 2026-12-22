package io.ncbpfluffybear.fluffymachines.utils;

import org.bukkit.inventory.ItemStack;

import javax.annotation.Nullable;
import java.lang.reflect.Method;

/**
 * Slimefun's own rule for an enchanted book in a recipe: a book fills the cell when it stores every enchantment the
 * cell names, at that level or a higher one.
 *
 * @implNote Looked up by name, since only Slimefun versions after 5.3.3.8 have the rule. On an older one any enchanted
 *           book fills the cell, as in that Slimefun's own workbench.
 */
public final class StoredEnchantments {

    private static final Method RULE = findRule();

    private StoredEnchantments() {}

    public static boolean match(@Nullable ItemStack stack, @Nullable ItemStack ingredient) {
        if (RULE == null) {
            return true;
        }

        try {
            return (Boolean) RULE.invoke(null, stack, ingredient);
        } catch (ReflectiveOperationException refused) {
            return false;
        }
    }

    @Nullable
    private static Method findRule() {
        try {
            return Class.forName("io.github.thebusybiscuit.slimefun5.core.multiblocks.RecipeInputs")
                .getMethod("storesEnchantmentsOf", ItemStack.class, ItemStack.class);
        } catch (ReflectiveOperationException olderSlimefun) {
            return null;
        }
    }
}
