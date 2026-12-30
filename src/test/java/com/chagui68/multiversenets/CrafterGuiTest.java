package com.chagui68.multiversenets;

import com.chagui68.multiversenets.compat.SlimefunBridge;
import com.chagui68.multiversenets.craft.Blueprints;
import com.chagui68.multiversenets.craft.RecipeData;
import com.chagui68.multiversenets.gui.CrafterMenu;
import com.chagui68.multiversenets.item.DeviceType;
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
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;
import org.mockbukkit.mockbukkit.world.WorldMock;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * [EN] Tests AutoCrafter GUI interactions: installing blueprints, uninstalling, and clearing recipes.
 * [ES] Pruebas de interacción con la GUI del AutoCrafter: instalar blueprints, desinstalar y limpiar recetas.
 */
class CrafterGuiTest {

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

    private Block placeCrafter() {
        Block block = world.getBlockAt(0, 64, 0);
        block.setType(DeviceType.MVN_CRAFTER.material());
        NodeStore.put(block, NodeBlob.create(DeviceType.MVN_CRAFTER.name()));
        return block;
    }

    private ItemStack createSampleBlueprint() {
        ItemStack[] matrix = new ItemStack[]{
                new ItemStack(Material.IRON_INGOT), new ItemStack(Material.IRON_INGOT), new ItemStack(Material.IRON_INGOT),
                null, new ItemStack(Material.STICK), null,
                null, new ItemStack(Material.STICK), null
        };
        RecipeData data = new RecipeData(matrix, new ItemStack(Material.IRON_PICKAXE, 1));
        return Blueprints.toItem(data);
    }

    /**
     * [EN] Right clicking the crafter block opens CrafterMenu.
     * [ES] Clic derecho en el bloque crafter abre CrafterMenu.
     */
    @Test
    void rightClickOpensCrafterMenu() {
        Block crafter = placeCrafter();
        PlayerInteractEvent interact = new PlayerInteractEvent(player, Action.RIGHT_CLICK_BLOCK,
                null, crafter, BlockFace.NORTH, EquipmentSlot.HAND, null);
        server.getPluginManager().callEvent(interact);
        assertTrue(player.getOpenInventory().getTopInventory().getHolder() instanceof CrafterMenu,
                "right click on crafter opens CrafterMenu");
    }

    /**
     * [EN] Shift clicking a blueprint in player inventory installs it into the crafter.
     * [ES] Shift-clic en un blueprint del inventario lo instala en el crafter.
     */
    @Test
    void shiftClickInstallsBlueprint() {
        Block crafter = placeCrafter();
        ItemStack bp = createSampleBlueprint();
        player.getInventory().setItem(0, bp);

        new CrafterMenu(plugin, player, crafter).openMenu();

        InventoryClickEvent shift = new InventoryClickEvent(player.getOpenInventory(),
                InventoryType.SlotType.CONTAINER, 27, ClickType.SHIFT_LEFT, InventoryAction.MOVE_TO_OTHER_INVENTORY);
        server.getPluginManager().callEvent(shift);

        NodeBlob blob = NodeStore.get(crafter);
        assertEquals(1, blob.blueprintData.size(), "blueprint is installed in blob");
        RecipeData decoded = Blueprints.decode(blob.blueprintData.get(0));
        assertNotNull(decoded);
        assertEquals(Material.IRON_PICKAXE, decoded.output.getType());
    }

    /**
     * [EN] Clicking an installed blueprint slot with empty cursor uninstalls it back to player.
     * [ES] Clic sobre un blueprint instalado con el cursor vacío lo desinstala devolviéndolo al jugador.
     */
    @Test
    void clickWithEmptyCursorUninstallsBlueprint() {
        Block crafter = placeCrafter();
        ItemStack bp = createSampleBlueprint();
        RecipeData data = Blueprints.read(bp);
        NodeBlob blob = NodeStore.get(crafter);
        blob.blueprintData.add(Blueprints.encode(data));
        NodeStore.put(crafter, blob);

        new CrafterMenu(plugin, player, crafter).openMenu();
        player.getOpenInventory().setCursor(null);

        InventoryClickEvent click = new InventoryClickEvent(player.getOpenInventory(),
                InventoryType.SlotType.CONTAINER, 0, ClickType.LEFT, InventoryAction.PICKUP_ALL);
        server.getPluginManager().callEvent(click);

        NodeBlob after = NodeStore.get(crafter);
        assertTrue(after.blueprintData.isEmpty(), "clicking installed blueprint slot uninstalls it");
    }

    /**
     * [EN] Clear button removes all installed blueprints and recipes.
     * [ES] El botón Clear limpia todos los blueprints y recetas instaladas.
     */
    @Test
    void clearButtonRemovesAllBlueprints() {
        Block crafter = placeCrafter();
        ItemStack bp = createSampleBlueprint();
        RecipeData data = Blueprints.read(bp);
        NodeBlob blob = NodeStore.get(crafter);
        blob.blueprintData.add(Blueprints.encode(data));
        blob.recipes.add("minecraft:iron_ingot");
        NodeStore.put(crafter, blob);

        new CrafterMenu(plugin, player, crafter).openMenu();

        InventoryClickEvent clearClick = new InventoryClickEvent(player.getOpenInventory(),
                InventoryType.SlotType.CONTAINER, CrafterMenu.CLEAR_SLOT, ClickType.LEFT, InventoryAction.PICKUP_ALL);
        server.getPluginManager().callEvent(clearClick);

        NodeBlob after = NodeStore.get(crafter);
        assertTrue(after.blueprintData.isEmpty(), "clear must empty blueprintData");
        assertTrue(after.recipes.isEmpty(), "clear must empty recipes");
    }

    private Block placeSfCrafter() {
        Block block = world.getBlockAt(1, 64, 0);
        block.setType(DeviceType.MVN_SF_CRAFTER.material());
        NodeStore.put(block, NodeBlob.create(DeviceType.MVN_SF_CRAFTER.name()));
        return block;
    }

    private ItemStack createSlimefunBlueprint() {
        ItemStack sfOut = new ItemStack(Material.GOLD_INGOT);
        var meta = sfOut.getItemMeta();
        meta.displayName(net.kyori.adventure.text.Component.text("Gold Dust"));
        meta.getPersistentDataContainer().set(new org.bukkit.NamespacedKey("slimefun", "slimefun_item"),
                org.bukkit.persistence.PersistentDataType.STRING, "GOLD_DUST");
        sfOut.setItemMeta(meta);

        ItemStack[] matrix = new ItemStack[9];
        matrix[0] = new ItemStack(Material.RAW_GOLD);
        RecipeData data = new RecipeData(matrix, sfOut);
        return Blueprints.toItem(data);
    }

    @Test
    void rightClickOpensSlimefunCrafterMenu() {
        Block sfCrafter = placeSfCrafter();
        PlayerInteractEvent interact = new PlayerInteractEvent(player, Action.RIGHT_CLICK_BLOCK,
                null, sfCrafter, BlockFace.NORTH, EquipmentSlot.HAND, null);
        server.getPluginManager().callEvent(interact);
        assertTrue(player.getOpenInventory().getTopInventory().getHolder() instanceof CrafterMenu,
                "right click on sf crafter opens CrafterMenu");
    }

    @Test
    void slimefunCrafterAcceptsVanillaBlueprint() {
        Block sfCrafter = placeSfCrafter();
        ItemStack vanillaBp = createSampleBlueprint();
        player.getInventory().setItem(0, vanillaBp);

        new CrafterMenu(plugin, player, sfCrafter).openMenu();

        InventoryClickEvent shift = new InventoryClickEvent(player.getOpenInventory(),
                InventoryType.SlotType.CONTAINER, 27, ClickType.SHIFT_LEFT, InventoryAction.MOVE_TO_OTHER_INVENTORY);
        server.getPluginManager().callEvent(shift);

        NodeBlob blob = NodeStore.get(sfCrafter);
        assertEquals(1, blob.blueprintData.size(), "Slimefun Crafter must also accept vanilla blueprints");
    }

    @Test
    void slimefunCrafterInstallsSlimefunBlueprint() {
        Block sfCrafter = placeSfCrafter();
        ItemStack sfBp = createSlimefunBlueprint();
        player.getInventory().setItem(0, sfBp);

        new CrafterMenu(plugin, player, sfCrafter).openMenu();

        InventoryClickEvent shift = new InventoryClickEvent(player.getOpenInventory(),
                InventoryType.SlotType.CONTAINER, 27, ClickType.SHIFT_LEFT, InventoryAction.MOVE_TO_OTHER_INVENTORY);
        server.getPluginManager().callEvent(shift);

        NodeBlob blob = NodeStore.get(sfCrafter);
        assertEquals(1, blob.blueprintData.size(), "Slimefun Crafter must accept Slimefun blueprints");
    }

    @Test
    void vanillaCrafterRejectsSlimefunBlueprint() {
        Block crafter = placeCrafter();
        ItemStack sfBp = createSlimefunBlueprint();
        player.getInventory().setItem(0, sfBp);

        new CrafterMenu(plugin, player, crafter).openMenu();

        InventoryClickEvent shift = new InventoryClickEvent(player.getOpenInventory(),
                InventoryType.SlotType.CONTAINER, 27, ClickType.SHIFT_LEFT, InventoryAction.MOVE_TO_OTHER_INVENTORY);
        server.getPluginManager().callEvent(shift);

        NodeBlob blob = NodeStore.get(crafter);
        assertTrue(blob.blueprintData.isEmpty(), "Standard Crafter must reject Slimefun blueprints");
    }

    @Test
    void slimefunCrafterInstallsSlimefunBlueprintViaCursorClick() {
        Block sfCrafter = placeSfCrafter();
        ItemStack sfBp = createSlimefunBlueprint();

        new CrafterMenu(plugin, player, sfCrafter).openMenu();
        player.getOpenInventory().setCursor(sfBp);

        InventoryClickEvent click = new InventoryClickEvent(player.getOpenInventory(),
                InventoryType.SlotType.CONTAINER, 0, ClickType.LEFT, InventoryAction.SWAP_WITH_CURSOR);
        server.getPluginManager().callEvent(click);

        NodeBlob blob = NodeStore.get(sfCrafter);
        assertEquals(1, blob.blueprintData.size(), "Cursor click must install Slimefun blueprint into Slimefun Crafter");
    }

    @Test
    void slimefunCrafterAcceptsTaggedSfBlueprint() {
        Block sfCrafter = placeSfCrafter();
        ItemStack vanillaOut = new ItemStack(Material.BREAD);
        ItemStack[] matrix = new ItemStack[9];
        matrix[0] = new ItemStack(Material.WHEAT);
        RecipeData data = new RecipeData(matrix, vanillaOut);
        ItemStack taggedBp = Blueprints.toItem(data);
        var meta = taggedBp.getItemMeta();
        meta.getPersistentDataContainer().set(com.chagui68.multiversenets.util.Keys.SF_BLUEPRINT,
                org.bukkit.persistence.PersistentDataType.BYTE, (byte) 1);
        taggedBp.setItemMeta(meta);

        player.getInventory().setItem(0, taggedBp);
        new CrafterMenu(plugin, player, sfCrafter).openMenu();

        InventoryClickEvent shift = new InventoryClickEvent(player.getOpenInventory(),
                InventoryType.SlotType.CONTAINER, 27, ClickType.SHIFT_LEFT, InventoryAction.MOVE_TO_OTHER_INVENTORY);
        server.getPluginManager().callEvent(shift);

        NodeBlob blob = NodeStore.get(sfCrafter);
        assertEquals(1, blob.blueprintData.size(), "Tagged SF blueprint must be accepted even if output is vanilla");
    }

    /** Runs {@code body} as if Slimefun were installed with this single recipe. */
    private void withSlimefunRecipe(ItemStack[] inputs, ItemStack output, Runnable body) throws Exception {
        var available = SlimefunBridge.class.getDeclaredField("available");
        var loaded = SlimefunBridge.class.getDeclaredField("recipesLoaded");
        var recipes = SlimefunBridge.class.getDeclaredField("SF_RECIPES");
        available.setAccessible(true);
        loaded.setAccessible(true);
        recipes.setAccessible(true);
        @SuppressWarnings("unchecked")
        var list = (java.util.List<SlimefunBridge.SlimefunRecipeDetails>) recipes.get(null);
        list.add(new SlimefunBridge.SlimefunRecipeDetails(inputs, output, "TEST_ITEM", "Test"));
        available.set(null, true);
        loaded.set(null, true);
        try {
            body.run();
        } finally {
            list.clear();
            available.set(null, false);
            loaded.set(null, false);
        }
    }

    private static ItemStack[] nineGold() {
        ItemStack[] inputs = new ItemStack[9];
        java.util.Arrays.setAll(inputs, i -> new ItemStack(Material.GOLD_INGOT));
        return inputs;
    }

    private int installedAfterShiftClick(ItemStack blueprint) {
        Block crafter = placeCrafter();
        player.getInventory().setItem(0, blueprint);
        new CrafterMenu(plugin, player, crafter).openMenu();
        server.getPluginManager().callEvent(new InventoryClickEvent(player.getOpenInventory(),
                InventoryType.SlotType.CONTAINER, 27, ClickType.SHIFT_LEFT, InventoryAction.MOVE_TO_OTHER_INVENTORY));
        return NodeStore.get(crafter).blueprintData.size();
    }

    /**
     * [EN] 9 gold ingots -> gold block goes into the standard crafter even when an addon has a
     * Slimefun recipe with the same 9 ingots.
     * [ES] 9 lingotes de oro -> bloque de oro entra en el crafter estándar aunque un addon tenga una
     * receta de Slimefun con los mismos 9 lingotes.
     */
    @Test
    void vanillaCrafterAcceptsAVanillaRecipeThatASlimefunRecipeShadows() throws Exception {
        ItemStack blueprint = Blueprints.toItem(new RecipeData(nineGold(), new ItemStack(Material.GOLD_BLOCK)));
        withSlimefunRecipe(nineGold(), new ItemStack(Material.NETHER_STAR),
                () -> assertEquals(1, installedAfterShiftClick(blueprint)));
    }

    /**
     * [EN] The same ingots with the Slimefun output are still refused.
     * [ES] Los mismos lingotes con la salida de Slimefun se siguen rechazando.
     */
    @Test
    void vanillaCrafterStillRejectsTheSlimefunOutputOfThoseIngredients() throws Exception {
        ItemStack blueprint = Blueprints.toItem(new RecipeData(nineGold(), new ItemStack(Material.NETHER_STAR)));
        withSlimefunRecipe(nineGold(), new ItemStack(Material.NETHER_STAR),
                () -> assertEquals(0, installedAfterShiftClick(blueprint)));
    }
}
