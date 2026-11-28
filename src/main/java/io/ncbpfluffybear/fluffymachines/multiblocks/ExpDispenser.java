package io.ncbpfluffybear.fluffymachines.multiblocks;

import io.github.thebusybiscuit.slimefun5.api.items.ItemGroup;
import io.github.thebusybiscuit.slimefun5.api.items.SlimefunItem;
import io.github.thebusybiscuit.slimefun5.api.items.SlimefunItemStack;
import io.github.thebusybiscuit.slimefun5.core.multiblocks.MultiBlockMachine;
import io.ncbpfluffybear.fluffymachines.items.Barrel;
import io.ncbpfluffybear.fluffymachines.utils.Messages;
import io.ncbpfluffybear.fluffymachines.utils.Utils;
import me.mrCookieSlime.Slimefun.api.BlockStorage;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import io.github.thebusybiscuit.slimefun5.libraries.xseries.XMaterial;
import io.ncbpfluffybear.fluffymachines.utils.MaterialCompat;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.BlockState;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import io.ncbpfluffybear.fluffymachines.utils.CompatUtils;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/**
 * Dispenses multiple bottles of exp at once
 */
public class ExpDispenser extends MultiBlockMachine {

    private static final int EXP_PER_BOTTLE = 7; // Average exp per bottle

    public ExpDispenser(ItemGroup itemGroup, SlimefunItemStack item, ItemStack[] recipe) {
        super(itemGroup, item, recipe, BlockFace.SELF);
        setGuideType("machines");
    }

    /**
     * @implNote Bottles are removed by slot: on 1.8 to 1.10 a live inventory stack set to amount 0 stays in the
     *           dispenser, so every bottle paid out its experience and was kept (see core's {@code InventoryCompat#consumeSlot}).
     */
    @Override
    public void onInteract(Player p, Block b) {
        Block dispenser = b.getRelative(0, -1, 0);
        // org.bukkit.block.Container only exists on 1.14+; casting to it here NoClassDefFounds on 1.8-1.13.
        // InventoryHolder is present on every version and every container BlockState implements it.
        BlockState state = dispenser.getState();

        if (!(state instanceof InventoryHolder)) {
            return;
        }

        InventoryHolder container = (InventoryHolder) state;
        int experience = 0;

        Inventory inventory = container.getInventory();
        for (int slot = 0; slot < inventory.getSize(); slot++) {
            ItemStack bottle = inventory.getItem(slot);
            if (bottle != null && bottle.getType() == MaterialCompat.safe(XMaterial.EXPERIENCE_BOTTLE)) { // Search for xp bottles
                experience += EXP_PER_BOTTLE * bottle.getAmount(); // Collect experience from bottle
                inventory.setItem(slot, null);
            }
        }

        Block barrel = dispenser.getRelative(CompatUtils.getFacing(dispenser));
        SlimefunItem sfItem = BlockStorage.check(barrel);

        if (sfItem instanceof Barrel) {
            Barrel sfBarrel = (Barrel) sfItem;
            if (sfBarrel.getStoredItem(barrel).getType() == MaterialCompat.safe(XMaterial.EXPERIENCE_BOTTLE)) {
                experience += sfBarrel.getStored(barrel) * EXP_PER_BOTTLE;
                sfBarrel.setStored(barrel, 0);
                sfBarrel.updateMenu(barrel, BlockStorage.getInventory(barrel), true, sfBarrel.getCapacity(b));
            }
        }

        if (experience == 0) {
            Messages.send(p, ChatColor.RED, "exp-dispenser.empty", "There were no experience bottles in the dispenser!");
        } else {
            int gained = experience;
            p.giveExp(gained);
            Messages.send(p, ChatColor.GREEN, "exp-dispenser.gained", "+%amount% XP",
                    line -> line.replace("%amount%", String.valueOf(gained)));
        }
    }
}

