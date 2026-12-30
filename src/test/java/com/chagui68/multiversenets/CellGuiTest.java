package com.chagui68.multiversenets;

import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;
import org.mockbukkit.mockbukkit.world.WorldMock;
import com.chagui68.multiversenets.gui.CellMenu;
import com.chagui68.multiversenets.item.DeviceType;
import com.chagui68.multiversenets.net.Network;
import com.chagui68.multiversenets.persist.NodeBlob;
import com.chagui68.multiversenets.persist.NodeStore;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.event.block.Action;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryAction;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * [EN] Tests Quantum Cell GUI interactions: setting item template, quick depositing, withdrawing, and capacity safety.
 * [ES] Pruebas de interacción con la GUI de Quantum Cell: fijar plantilla de item, depósito rápido, extracción y seguridad de capacidad.
 */
class CellGuiTest {

    private ServerMock server;
    private MultiverseNets plugin;
    private WorldMock world;
    private PlayerMock player;

    @BeforeEach
    void setUp() {
        server = MockBukkit.mock();
        plugin = MockBukkit.load(MultiverseNets.class);
        world = server.addSimpleWorld("world");
        player = server.addPlayer();
    }

    @AfterEach
    void tearDown() {
        MockBukkit.unmock();
    }

    private Block placeCell(int x, int y, int z, DeviceType type) {
        Block block = world.getBlockAt(x, y, z);
        block.setType(type.material());
        NodeStore.put(block, NodeBlob.create(type.name()));
        return block;
    }

    /**
     * [EN] Right clicking a cell opens its CellMenu GUI.
     * [ES] Hacer clic derecho en una celda abre su menú CellMenu.
     */
    @Test
    void cellOpensOnRightClick() {
        Block cell = placeCell(0, 64, 0, DeviceType.MVN_CELL_T1);
        PlayerInteractEvent interact = new PlayerInteractEvent(player, Action.RIGHT_CLICK_BLOCK,
                null, cell, BlockFace.NORTH, EquipmentSlot.HAND, null);
        server.getPluginManager().callEvent(interact);
        assertTrue(player.getOpenInventory().getTopInventory().getHolder() instanceof CellMenu,
                "right click on cell should open its menu");
    }

    /**
     * [EN] Clicking Set Item button with item on cursor registers the item template without consuming cursor.
     * [ES] Clic en el botón Set Item con item en cursor registra la plantilla sin consumir el cursor.
     */
    @Test
    void setItemButtonSetsFilterSample() {
        Block cell = placeCell(0, 64, 0, DeviceType.MVN_CELL_T1);

        CellMenu menu = new CellMenu(plugin, player, cell, DeviceType.MVN_CELL_T1);
        menu.openMenu();
        player.getOpenInventory().setCursor(new ItemStack(Material.DIAMOND, 5));

        InventoryClickEvent click = new InventoryClickEvent(player.getOpenInventory(),
                InventoryType.SlotType.CONTAINER, 13, ClickType.LEFT, InventoryAction.PICKUP_ALL);
        server.getPluginManager().callEvent(click);

        NodeBlob blob = NodeStore.get(cell);
        assertNotNull(blob.cellSample, "cell sample must be set after clicking Set Item");
        assertEquals(Material.DIAMOND, blob.cellSample.getType());
        assertEquals(5, player.getItemOnCursor().getAmount());
    }

    /**
     * [EN] Quick Deposit button deposits matching items from player inventory into cell storage.
     * [ES] El botón Quick Deposit guarda items coincidentes del inventario del jugador en la celda.
     */
    @Test
    void quickDepositDepositsInventoryItemsIntoCell() {
        Block cell = placeCell(0, 64, 0, DeviceType.MVN_CELL_T1);
        NodeBlob blob = NodeStore.get(cell);
        blob.cellSample = new ItemStack(Material.COBBLESTONE);
        blob.cellAmount = 0;
        NodeStore.put(cell, blob);

        player.getInventory().addItem(new ItemStack(Material.COBBLESTONE, 64));
        CellMenu menu = new CellMenu(plugin, player, cell, DeviceType.MVN_CELL_T1);
        menu.openMenu();

        InventoryClickEvent click = new InventoryClickEvent(player.getOpenInventory(),
                InventoryType.SlotType.CONTAINER, CellMenu.DEPOSIT_ALL_SLOT, ClickType.LEFT, InventoryAction.PICKUP_ALL);
        server.getPluginManager().callEvent(click);

        NodeBlob after = NodeStore.get(cell);
        assertEquals(64, after.cellAmount, "quick deposit saves matching items to cell");
        assertFalse(player.getInventory().contains(Material.COBBLESTONE), "items removed from player inventory");
    }

    /**
     * [EN] Right clicking stored item slot extracts 1 stack to cursor.
     * [ES] Clic derecho en el slot de item almacenado saca 1 stack al cursor.
     */
    @Test
    void storedItemSlotAllowsWithdrawingItems() {
        Block cell = placeCell(0, 64, 0, DeviceType.MVN_CELL_T1);
        NodeBlob blob = NodeStore.get(cell);
        blob.cellSample = new ItemStack(Material.DIAMOND);
        blob.cellAmount = 100;
        NodeStore.put(cell, blob);

        CellMenu menu = new CellMenu(plugin, player, cell, DeviceType.MVN_CELL_T1);
        menu.openMenu();

        InventoryClickEvent click = new InventoryClickEvent(player.getOpenInventory(),
                InventoryType.SlotType.CONTAINER, CellMenu.ITEM_SLOT, ClickType.RIGHT, InventoryAction.PICKUP_ALL);
        server.getPluginManager().callEvent(click);

        NodeBlob after = NodeStore.get(cell);
        assertEquals(36, after.cellAmount, "withdrew 64 items from cell");
        assertNotNull(player.getItemOnCursor());
        assertEquals(64, player.getItemOnCursor().getAmount());
    }

    /**
     * [EN] Shift clicking stored item slot extracts items directly into player inventory.
     * [ES] Shift-clic en el slot de item extrae items directamente al inventario del jugador.
     */
    @Test
    void storedItemSlotShiftClickExtractsToInventory() {
        Block cell = placeCell(0, 64, 0, DeviceType.MVN_CELL_T1);
        NodeBlob blob = NodeStore.get(cell);
        blob.cellSample = new ItemStack(Material.EMERALD);
        blob.cellAmount = 100;
        NodeStore.put(cell, blob);

        CellMenu menu = new CellMenu(plugin, player, cell, DeviceType.MVN_CELL_T1);
        menu.openMenu();

        InventoryClickEvent click = new InventoryClickEvent(player.getOpenInventory(),
                InventoryType.SlotType.CONTAINER, CellMenu.ITEM_SLOT, ClickType.SHIFT_LEFT, InventoryAction.MOVE_TO_OTHER_INVENTORY);
        server.getPluginManager().callEvent(click);

        NodeBlob after = NodeStore.get(cell);
        assertEquals(0, after.cellAmount, "all 100 items moved to player inventory");
        assertTrue(player.getInventory().contains(Material.EMERALD));
    }

    /**
     * [EN] CellMenu top inventory has 18 slots (2 rows).
     * [ES] El menú CellMenu tiene 18 ranuras (2 filas).
     */
    @Test
    void cellMenuHasTwoRows() {
        assertEquals(18, cellMenuSize());
    }

    private int cellMenuSize() {
        Block cell = placeCell(0, 64, 0, DeviceType.MVN_CELL_T1);
        CellMenu menu = new CellMenu(plugin, player, cell, DeviceType.MVN_CELL_T1);
        menu.openMenu();
        return player.getOpenInventory().getTopInventory().getSize();
    }

    /**
     * [EN] Set Item does not overwrite the template of a non-empty cell.
     * [ES] Set Item no sobrescribe el tipo de una celda que contiene items.
     */
    @Test
    void setItemDoesNotOverwriteNonEmptyCell() {
        Block cell = placeCell(0, 64, 0, DeviceType.MVN_CELL_T1);
        NodeBlob blob = NodeStore.get(cell);
        blob.cellSample = new ItemStack(Material.COBBLESTONE);
        blob.cellAmount = 100;
        NodeStore.put(cell, blob);

        player.setItemOnCursor(new ItemStack(Material.DIAMOND, 1));
        CellMenu menu = new CellMenu(plugin, player, cell, DeviceType.MVN_CELL_T1);
        menu.openMenu();
        InventoryClickEvent click = new InventoryClickEvent(player.getOpenInventory(),
                InventoryType.SlotType.CONTAINER, 13, ClickType.LEFT, InventoryAction.PICKUP_ALL);
        server.getPluginManager().callEvent(click);

        NodeBlob after = NodeStore.get(cell);
        assertEquals(Material.COBBLESTONE, after.cellSample.getType(),
                "cell with items cannot have its template changed");
    }

    /**
     * [EN] Shift clicking item from player inventory into cell deposits it into cell storage.
     * [ES] Shift-clic en un item del inventario del jugador hacia la celda lo deposita en su almacenamiento.
     */
    @Test
    void shiftClickFromPlayerInventoryDepositsIntoCell() {
        Block cell = placeCell(0, 64, 0, DeviceType.MVN_CELL_T1);
        NodeBlob blob = NodeStore.get(cell);
        blob.cellSample = new ItemStack(Material.COBBLESTONE);
        blob.cellAmount = 0;
        NodeStore.put(cell, blob);

        player.getInventory().setItem(0, new ItemStack(Material.COBBLESTONE, 32));

        CellMenu menu = new CellMenu(plugin, player, cell, DeviceType.MVN_CELL_T1);
        menu.openMenu();

        InventoryClickEvent shift = new InventoryClickEvent(player.getOpenInventory(),
                InventoryType.SlotType.CONTAINER, 18, ClickType.SHIFT_LEFT, InventoryAction.MOVE_TO_OTHER_INVENTORY);
        server.getPluginManager().callEvent(shift);

        NodeBlob after = NodeStore.get(cell);
        assertEquals(32, after.cellAmount, "cell should have absorbed 32 cobblestone");
        assertNull(player.getInventory().getItem(0), "player inventory slot 0 should be cleared");
    }

    /**
     * [EN] Quantum Cells do not duplicate items when network ticker runs or when items are stored.
     * [ES] Las celdas cuánticas no duplican ítems cuando corre el network ticker o cuando se almacenan ítems.
     */
    @Test
    void cellItemsDoNotDuplicateOnNetworkTick() {
        Block cell = placeCell(0, 64, 0, DeviceType.MVN_CELL_T1);
        NodeBlob blob = NodeStore.get(cell);
        blob.cellSample = new ItemStack(Material.DIAMOND);
        blob.cellAmount = 64;
        NodeStore.put(cell, blob);

        // Run network ticker
        new com.chagui68.multiversenets.net.NetworkTicker(plugin, plugin.networks()).tick();

        NodeBlob after = NodeStore.get(cell);
        assertEquals(64, after.cellAmount, "Cell item amount must remain exactly 64 without duplication");
    }

    @Test
    void setItemDisplaysRegisteredItemWhenEmpty() {
        Block cell = placeCell(0, 64, 0, DeviceType.MVN_CELL_T1);
        CellMenu menu = new CellMenu(plugin, player, cell, DeviceType.MVN_CELL_T1);
        menu.openMenu();
        player.getOpenInventory().setCursor(new ItemStack(Material.DIAMOND, 1));

        InventoryClickEvent click = new InventoryClickEvent(player.getOpenInventory(),
                InventoryType.SlotType.CONTAINER, CellMenu.SET_SLOT, ClickType.LEFT, InventoryAction.PICKUP_ALL);
        server.getPluginManager().callEvent(click);

        NodeBlob blob = NodeStore.get(cell);
        assertTrue(blob.cellLocked, "Set Item must lock the cell to the registered item");
        ItemStack display = player.getOpenInventory().getTopInventory().getItem(CellMenu.ITEM_SLOT);
        assertNotNull(display);
        assertEquals(Material.DIAMOND, display.getType(),
                "empty registered cell must display the registered item instead of red glass");
        assertEquals(Material.LIME_DYE, player.getOpenInventory().getTopInventory().getItem(CellMenu.KEEP_SLOT).getType(),
                "Set Item turns the Keep item when empty button on");
    }

    @Test
    void registeredCellKeepsItemAfterNetworkEmptiesIt() {
        Block ctrl = world.getBlockAt(0, 64, 0);
        ctrl.setType(DeviceType.MVN_CONTROLLER.material());
        NodeStore.put(ctrl, NodeBlob.create(DeviceType.MVN_CONTROLLER.name()));
        plugin.networks().registerController(ctrl);

        Block cell = placeCell(1, 64, 0, DeviceType.MVN_CELL_T1);
        CellMenu menu = new CellMenu(plugin, player, cell, DeviceType.MVN_CELL_T1);
        menu.openMenu();
        player.getOpenInventory().setCursor(new ItemStack(Material.DIAMOND, 1));
        server.getPluginManager().callEvent(new InventoryClickEvent(player.getOpenInventory(),
                InventoryType.SlotType.CONTAINER, CellMenu.SET_SLOT, ClickType.LEFT, InventoryAction.PICKUP_ALL));

        Network net = plugin.networks().networkAt(ctrl);
        net.scan();

        assertEquals(0, net.storage().deposit(new ItemStack(Material.DIAMOND, 32)));
        assertEquals(32, NodeStore.get(cell).cellAmount);

        ItemStack withdrawn = net.storage().withdraw(it -> it.getType() == Material.DIAMOND, 32);
        assertNotNull(withdrawn);
        assertEquals(32, withdrawn.getAmount());

        NodeBlob emptied = NodeStore.get(cell);
        assertEquals(0, emptied.cellAmount);
        assertTrue(emptied.cellLocked, "explicitly registered cell must remain locked after emptying");
        assertNotNull(emptied.cellSample, "explicitly registered cell must retain its item sample when emptied");
        assertEquals(Material.DIAMOND, emptied.cellSample.getType());

        // Different items must not hijack the locked cell
        assertEquals(16, net.storage().deposit(new ItemStack(Material.COBBLESTONE, 16)),
                "unrelated items must not overwrite a locked empty cell");
        // Matching items go right back into it
        assertEquals(0, net.storage().deposit(new ItemStack(Material.DIAMOND, 10)));
        assertEquals(10, NodeStore.get(cell).cellAmount);
    }

    @Test
    void registeredCellKeepsItemAfterGuiExtractAndClearsOnRightClick() {
        Block cell = placeCell(0, 64, 0, DeviceType.MVN_CELL_T1);
        CellMenu menu = new CellMenu(plugin, player, cell, DeviceType.MVN_CELL_T1);
        menu.openMenu();
        player.getOpenInventory().setCursor(new ItemStack(Material.EMERALD, 1));
        server.getPluginManager().callEvent(new InventoryClickEvent(player.getOpenInventory(),
                InventoryType.SlotType.CONTAINER, CellMenu.SET_SLOT, ClickType.LEFT, InventoryAction.PICKUP_ALL));

        NodeBlob blob = NodeStore.get(cell);
        blob.cellAmount = 16;
        NodeStore.put(cell, blob);

        // Extract all via Shift-Click on ITEM_SLOT
        player.getOpenInventory().setCursor(null);
        server.getPluginManager().callEvent(new InventoryClickEvent(player.getOpenInventory(),
                InventoryType.SlotType.CONTAINER, CellMenu.ITEM_SLOT, ClickType.SHIFT_LEFT, InventoryAction.MOVE_TO_OTHER_INVENTORY));

        NodeBlob afterExtract = NodeStore.get(cell);
        assertEquals(0, afterExtract.cellAmount);
        assertTrue(afterExtract.cellLocked);
        assertNotNull(afterExtract.cellSample, "GUI extraction must preserve registered item on locked cell");
        assertEquals(Material.EMERALD, afterExtract.cellSample.getType());

        // Right-click SET_SLOT with empty cursor clears the registered item
        server.getPluginManager().callEvent(new InventoryClickEvent(player.getOpenInventory(),
                InventoryType.SlotType.CONTAINER, CellMenu.SET_SLOT, ClickType.RIGHT, InventoryAction.PICKUP_HALF));

        NodeBlob afterClear = NodeStore.get(cell);
        assertNull(afterClear.cellSample, "right-clicking Set Item on an empty cell must clear the item");
        assertFalse(afterClear.cellLocked, "clearing the registered item must unlock the cell");
    }

    @Test
    void unregisteredCellFreesItselfWhenNetworkEmptiesIt() {
        Block ctrl = world.getBlockAt(0, 64, 0);
        ctrl.setType(DeviceType.MVN_CONTROLLER.material());
        NodeStore.put(ctrl, NodeBlob.create(DeviceType.MVN_CONTROLLER.name()));
        plugin.networks().registerController(ctrl);

        Block cell = placeCell(1, 64, 0, DeviceType.MVN_CELL_T1);
        Network net = plugin.networks().networkAt(ctrl);
        net.scan();

        assertEquals(0, net.storage().deposit(new ItemStack(Material.IRON_INGOT, 16)));
        ItemStack withdrawn = net.storage().withdraw(it -> it.getType() == Material.IRON_INGOT, 16);
        assertNotNull(withdrawn);
        assertEquals(16, withdrawn.getAmount());

        NodeBlob emptied = NodeStore.get(cell);
        assertEquals(0, emptied.cellAmount);
        assertFalse(emptied.cellLocked);
        assertNull(emptied.cellSample, "auto-assigned unlocked cell must free itself when emptied");
    }

    private void clickCell(Block cell, int slot, ClickType type) {
        new CellMenu(plugin, player, cell, DeviceType.MVN_CELL_T1).openMenu();
        server.getPluginManager().callEvent(new InventoryClickEvent(player.getOpenInventory(),
                InventoryType.SlotType.CONTAINER, slot, type, InventoryAction.PICKUP_ALL));
    }

    private Block cellWithDiamonds(int x, long amount) {
        Block cell = placeCell(x, 64, 0, DeviceType.MVN_CELL_T1);
        NodeBlob blob = NodeStore.get(cell);
        blob.cellSample = new ItemStack(Material.DIAMOND);
        blob.cellAmount = amount;
        NodeStore.put(cell, blob);
        return cell;
    }

    /**
     * [EN] With "Keep item when empty" on, taking everything out of the menu leaves the item registered.
     * [ES] Con "Keep item when empty" activo, sacar todo desde el menú deja el ítem registrado.
     */
    @Test
    void keepButtonLeavesTheItemRegisteredWhenEmptiedByHand() {
        Block cell = cellWithDiamonds(0, 10);
        clickCell(cell, CellMenu.KEEP_SLOT, ClickType.LEFT);
        clickCell(cell, CellMenu.EXTRACT_ALL_SLOT, ClickType.LEFT);

        NodeBlob after = NodeStore.get(cell);
        assertEquals(0, after.cellAmount);
        assertNotNull(after.cellSample, "the emptied cell stays registered");
        assertEquals(Material.DIAMOND, player.getOpenInventory().getTopInventory().getItem(CellMenu.ITEM_SLOT).getType(),
                "the menu shows the registered item");
    }

    /**
     * [EN] The same for the picked-up stack: the last item taken with the cursor.
     * [ES] Lo mismo con el cursor: el último ítem sacado con un clic.
     */
    @Test
    void keepAlsoHoldsWhenTheLastItemGoesToTheCursor() {
        Block cell = cellWithDiamonds(0, 1);
        clickCell(cell, CellMenu.KEEP_SLOT, ClickType.LEFT);
        clickCell(cell, CellMenu.ITEM_SLOT, ClickType.LEFT);

        assertEquals(0, NodeStore.get(cell).cellAmount);
        assertNotNull(NodeStore.get(cell).cellSample);
    }

    /**
     * [EN] A kept cell emptied by the network refuses other items and takes its own back; turning the
     * switch off frees it.
     * [ES] Una celda fija vaciada por la red rechaza otros ítems y vuelve a aceptar el suyo; apagar el
     * interruptor la libera.
     */
    @Test
    void keptCellEmptiedByTheNetworkOnlyTakesItsOwnItem() {
        Block controller = placeCell(0, 64, 0, DeviceType.MVN_CONTROLLER);
        plugin.networks().registerController(controller);
        Block cell = cellWithDiamonds(1, 10);
        clickCell(cell, CellMenu.KEEP_SLOT, ClickType.LEFT);
        var net = plugin.networks().networkByController(controller.getLocation());
        net.scan();

        assertEquals(10, net.storage().withdraw(i -> i.getType() == Material.DIAMOND, 10).getAmount());
        assertEquals(5, net.storage().deposit(new ItemStack(Material.DIRT, 5)), "dirt has nowhere to go");
        assertEquals(0, net.storage().deposit(new ItemStack(Material.DIAMOND, 3)));
        assertEquals(3, net.storage().withdraw(i -> i.getType() == Material.DIAMOND, 3).getAmount());

        clickCell(cell, CellMenu.KEEP_SLOT, ClickType.LEFT);
        assertNull(NodeStore.get(cell).cellSample, "switching it off frees an empty cell");
    }

    /**
     * [EN] A kept cell that is empty carries its item and its switch through break and place.
     * [ES] Una celda fija y vacía conserva su ítem y su interruptor al romperla y colocarla.
     */
    @Test
    void keptEmptyCellSurvivesBreakAndPlace() {
        Block cell = cellWithDiamonds(0, 0);
        clickCell(cell, CellMenu.KEEP_SLOT, ClickType.LEFT);
        server.getPluginManager().callEvent(new org.bukkit.event.block.BlockBreakEvent(cell, player));
        ItemStack drop = world.getEntitiesByClass(org.bukkit.entity.Item.class).iterator().next().getItemStack();

        Block placed = world.getBlockAt(5, 64, 0);
        player.getInventory().setItemInMainHand(drop);
        server.getPluginManager().callEvent(new org.bukkit.event.block.BlockPlaceEvent(placed, placed.getState(),
                placed.getRelative(BlockFace.DOWN), drop, player, true, EquipmentSlot.HAND));

        NodeBlob after = NodeStore.get(placed);
        assertNotNull(after.cellSample);
        assertTrue(after.cellLocked);
    }
}
