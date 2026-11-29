package io.ncbpfluffybear.fluffymachines.items.tools;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.github.thebusybiscuit.slimefun5.api.items.ItemGroup;
import io.github.thebusybiscuit.slimefun5.api.items.SlimefunItem;
import io.github.thebusybiscuit.slimefun5.api.items.SlimefunItemStack;
import io.github.thebusybiscuit.slimefun5.api.recipes.RecipeType;
import io.github.thebusybiscuit.slimefun5.core.handlers.ItemUseHandler;
import io.github.thebusybiscuit.slimefun5.implementation.Slimefun;
import io.github.thebusybiscuit.slimefun5.implementation.SlimefunItems;
import io.github.thebusybiscuit.slimefun5.implementation.items.SimpleSlimefunItem;
import io.github.thebusybiscuit.slimefun5.libraries.dough.collections.Pair;
import io.github.thebusybiscuit.slimefun5.libraries.dough.items.CustomItemStack;
import io.github.thebusybiscuit.slimefun5.libraries.dough.protection.Interaction;
import io.github.thebusybiscuit.slimefun5.utils.SlimefunUtils;
import io.github.thebusybiscuit.slimefun5.utils.compatibility.InventoryCompat;
import io.ncbpfluffybear.fluffymachines.FluffyMachines;
import io.ncbpfluffybear.fluffymachines.utils.Messages;
import io.ncbpfluffybear.fluffymachines.utils.Utils;
import me.mrCookieSlime.Slimefun.api.BlockStorage;
import me.mrCookieSlime.Slimefun.api.inventory.BlockMenu;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Color;
import org.bukkit.Particle;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;

import javax.annotation.Nonnull;
import java.util.HashMap;
import java.util.Map;

/**
 * used to quickly manipulate cargo nodes
 *
 * @author NCBPFluffyBear
 */
public class CargoManipulator extends SimpleSlimefunItem<ItemUseHandler> implements Listener {

    private static final int[] CARGO_SLOTS = {19, 20, 21, 28, 29, 30, 37, 38, 39};
    private final Map<Player, Pair<JsonObject, ItemStack[]>> storedFilters = new HashMap<>();

    public CargoManipulator(ItemGroup category, SlimefunItemStack item, RecipeType recipeType, ItemStack[] recipe) {
        super(category, item, recipeType, recipe);
        setGuideType("logistics");

        Bukkit.getPluginManager().registerEvents(this, FluffyMachines.getInstance());
    }

    @Nonnull
    @Override
    public ItemUseHandler getItemHandler() {
        return e -> e.setUseBlock(Event.Result.DENY); // Prevent opening inventories
    }

    @EventHandler
    private void onCargoManipulatorUse(PlayerInteractEvent e) {

        ItemStack manipulator = e.getItem();

        // Check item is cargo manipulator
        if (manipulator == null || !this.isItem(manipulator)) {
            return;
        }

        e.setCancelled(true);

        Action act = e.getAction();
        Player p = e.getPlayer();
        Block b = e.getClickedBlock();

        // Check if targeted block is cargo node
        ItemStack nodeType = getCargoNodeType(b);
        if (nodeType == null || (
                !SlimefunUtils.isItemSimilar(nodeType, SlimefunItems.CARGO_OUTPUT_NODE.item(), false) &&
                        !SlimefunUtils.isItemSimilar(nodeType, SlimefunItems.CARGO_OUTPUT_NODE_2.item(), false) &&
                        !SlimefunUtils.isItemSimilar(nodeType, SlimefunItems.CARGO_INPUT_NODE.item(), false)
        )) {
            return;
        }

        if (!Slimefun.getProtectionManager().hasPermission(e.getPlayer(), b.getLocation(), Interaction.INTERACT_BLOCK)) {
            return;
        }

        if (act == Action.RIGHT_CLICK_BLOCK) {
            if (p.isSneaking()) {
                clearNode(b, p, getCargoNodeType(b));
            } else {
                copyNode(b, p, getCargoNodeType(b));
            }
        } else {
            pasteNode(b, p, getCargoNodeType(b));
        }
    }

    /**
     * Copy's a node's data into the manipulator. Cargo inventories stored in map.
     * Action: Right Click Block
     */
    private void copyNode(Block parent, Player p, ItemStack nodeType) {
        // Copy BlockStorage data
        JsonObject nodeData = (JsonObject) new JsonParser().parse(BlockStorage.getBlockInfoAsJson(parent));

        ItemStack[] filterItems = new ItemStack[9];
        if (!SlimefunUtils.isItemSimilar(nodeType, SlimefunItems.CARGO_OUTPUT_NODE.item(), false)) { // No inventory
            // Copy inventory into map
            BlockMenu parentInventory = BlockStorage.getInventory(parent);
            for (int i = 0; i < 9; i++) { // Iterate through all slots in cargo filter
                ItemStack menuItem = parentInventory.getItemInSlot(CARGO_SLOTS[i]);
                if (menuItem != null) {
                    filterItems[i] = CustomItemStack.create(menuItem, 1);
                } else {
                    filterItems[i] = null;
                }
            }
        }

        storedFilters.put(p, new Pair<>(nodeData, filterItems)); // Save cargo slots into map

        Messages.send(p, ChatColor.GREEN, "cargo.copied", "Your %item% has been copied.",
                line -> line.replace("%item%", Messages.itemName(p, SlimefunItem.getById(nodeData.get("id").getAsString()))));
        createParticle(parent, Color.fromRGB(255, 252, 51)); // Bright Yellow
    }

    /**
     * Pastes stored node contents
     * Action: Left Click
     */
    private void pasteNode(Block child, Player p, ItemStack nodeType) {
        Pair<JsonObject, ItemStack[]> nodeSettings = storedFilters.getOrDefault(p, null);

        // No data saved yet
        if (nodeSettings == null) {
            Messages.send(p, ChatColor.RED, "cargo.nothing-copied", "You have not copied a cargo node yet.");
            return;
        }

        // Get saved data
        JsonObject jsonData = nodeSettings.getFirstValue();

        ItemStack savedNodeType = SlimefunItem.getById(jsonData.get("id").getAsString()).getItem();
        if (!SlimefunUtils.isItemSimilar(savedNodeType, nodeType, false)) {
            Messages.send(p, ChatColor.RED, "cargo.wrong-node",
                    "You copied a %copied% but you are trying to modify a %target%!",
                    line -> line.replace("%copied%", Messages.itemName(p, savedNodeType))
                            .replace("%target%", Messages.itemName(p, nodeType)));
            createParticle(child, Color.RED);
            return;
        }

        // Set the data
        BlockStorage.setBlockInfo(child, jsonData.toString(), false);

        if (!SlimefunUtils.isItemSimilar(nodeType, SlimefunItems.CARGO_OUTPUT_NODE.item(), false)) {
            // Set the filter
            BlockMenu nodeMenu = BlockStorage.getInventory(child);
            ItemStack[] filterItems = nodeSettings.getSecondValue();
            Inventory playerInventory = p.getInventory();

            for (int i = 0; i < 9; i++) {

                // Check if item already exists in slot
                if (SlimefunUtils.isItemSimilar(filterItems[i], nodeMenu.getItemInSlot(CARGO_SLOTS[i]), true, false)) {
                    continue;
                }

                // Drop item in filter slot
                clearFilterSlot(nodeMenu, CARGO_SLOTS[i], p);

                // No need to insert new items in
                if (filterItems[i] == null) {
                    continue;
                }

                // Check if item not in inventory
                if (!SlimefunUtils.containsSimilarItem(playerInventory, filterItems[i], true)) {
                    createParticle(child, Color.AQUA);
                    ItemStack missing = filterItems[i];
                    Messages.send(p, ChatColor.RED, "cargo.missing-filter-item", "You do not have %item%. Skipping this item.",
                            line -> line.replace("%item%", Messages.itemName(p, missing)));
                    continue;
                }

                // Consume item in player inventory
                for (int playerSlot = 0; playerSlot < playerInventory.getSize(); playerSlot++) {
                    final ItemStack playerItem = playerInventory.getItem(playerSlot);
                    if (SlimefunUtils.isItemSimilar(playerItem, filterItems[i], false, false)) {
                        final ItemStack single = CustomItemStack.create(playerItem, 1);
                        InventoryCompat.consumeSlot(playerInventory, playerSlot, 1, false);

                        // Insert item into node menu
                        nodeMenu.replaceExistingItem(CARGO_SLOTS[i], single);
                        break;
                    }
                }
            }
        }

        // Force menu update
        BlockStorage.getStorage(child.getWorld()).reloadInventory(child.getLocation());
        Messages.send(p, ChatColor.GREEN, "cargo.pasted", "Your %item% has been pasted.",
                line -> line.replace("%item%", Messages.itemName(p, savedNodeType)));
        createParticle(child, Color.LIME);

    }

    /**
     * Clears the data of a targeted node
     * Action: Sneak + Right Click Block
     */
    private void clearNode(Block node, Player p, ItemStack nodeType) {
        // Clear node settings
        BlockStorage.addBlockInfo(node, "owner", p.getUniqueId().toString());
        BlockStorage.addBlockInfo(node, "frequency", "0");

        // These settings are only for Input and Advanced Output nodes
        if (!SlimefunUtils.isItemSimilar(nodeType, SlimefunItems.CARGO_OUTPUT_NODE.item(), false)) {
            // AbstractFilterNode settings
            BlockStorage.addBlockInfo(node, "index", "0");
            BlockStorage.addBlockInfo(node, "filter-type", "whitelist");
            BlockStorage.addBlockInfo(node, "filter-lore", String.valueOf(true));
            BlockStorage.addBlockInfo(node, "filter-durability", String.valueOf(false));

            if (SlimefunUtils.isItemSimilar(nodeType, SlimefunItems.CARGO_INPUT_NODE.item(), false)) {
                // CargoInputNode settings
                BlockStorage.addBlockInfo(node, "round-robin", String.valueOf(false));
                BlockStorage.addBlockInfo(node, "smart-fill", String.valueOf(false));
            }

            clearNodeFilter(node, p);

            // Force update
            BlockStorage.getStorage(node.getWorld()).reloadInventory(node.getLocation());

            Messages.send(p, ChatColor.GREEN, "cargo.cleared", "The selected Cargo Node has been cleared");
            createParticle(node, Color.fromRGB(255, 152, 56)); // Light orange
        }
    }

    private void clearNodeFilter(Block node, Player p) {
        // Empty filter contents
        BlockMenu nodeMenu = BlockStorage.getInventory(node);
        for (int i = 0; i < 9; i++) {
            clearFilterSlot(nodeMenu, CARGO_SLOTS[i], p);
        }
    }

    private void clearFilterSlot(BlockMenu nodeMenu, int slot, Player p) {
        ItemStack filterItem = nodeMenu.getItemInSlot(slot);
        if (filterItem != null) {
            Utils.giveOrDropItem(p, filterItem); // Give player item in filter
            nodeMenu.replaceExistingItem(slot, null); // Clear item in filter
        }
    }

    /**
     * Get the SlimefunItemStack of the cargo node
     */
    private ItemStack getCargoNodeType(Block b) {
        if (b == null) {
            return null;
        }

        String blockId = BlockStorage.checkID(b);

        if (blockId == null) {
            return null;
        }

        return SlimefunItem.getById(blockId).getItem();
    }

    private void createParticle(Block b, Color color) {
        Particle.DustOptions dustOption = new Particle.DustOptions(color, 1);
        b.getLocation().getWorld().spawnParticle(Particle.REDSTONE, b.getLocation().add(0.5, 0.5, 0.5), 1, dustOption);
    }
}

