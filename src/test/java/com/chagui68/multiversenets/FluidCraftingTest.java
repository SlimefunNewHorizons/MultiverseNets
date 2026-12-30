package com.chagui68.multiversenets;

import com.chagui68.multiversenets.craft.Blueprints;
import com.chagui68.multiversenets.craft.CraftingSupport;
import com.chagui68.multiversenets.craft.RecipeData;
import com.chagui68.multiversenets.gui.CraftingGridMenu;
import com.chagui68.multiversenets.gui.RequestTerminalMenu;
import com.chagui68.multiversenets.item.DeviceType;
import com.chagui68.multiversenets.net.Network;
import com.chagui68.multiversenets.persist.NodeBlob;
import com.chagui68.multiversenets.persist.NodeStore;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.block.Block;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryAction;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.ShapedRecipe;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;
import org.mockbukkit.mockbukkit.world.WorldMock;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * [EN] Recipes with a filled bucket: the network's fluid stands in for a missing bucket, and a real
 * bucket comes back empty. Test recipe: 1 water bucket over 1 sand gives 1 clock.
 * [ES] Recetas con un cubo lleno: el fluido de la red suple al cubo que falta, y un cubo real vuelve
 * vacío. Receta de prueba: 1 cubo de agua sobre 1 arena da 1 reloj.
 */
class FluidCraftingTest {

    private ServerMock server;
    private MultiverseNets plugin;
    private WorldMock world;
    private PlayerMock player;
    private NamespacedKey recipeKey;

    @BeforeEach
    void setUp() {
        server = MockBukkit.mock();
        plugin = MockBukkit.load(MultiverseNets.class);
        world = server.addSimpleWorld("world");
        player = server.addPlayer();
        recipeKey = new NamespacedKey(plugin, "test_wet_sand");
        ShapedRecipe recipe = new ShapedRecipe(recipeKey, new ItemStack(Material.CLOCK));
        recipe.shape("W", "S");
        recipe.setIngredient('W', Material.WATER_BUCKET);
        recipe.setIngredient('S', Material.SAND);
        server.addRecipe(recipe);
    }

    @AfterEach
    void tearDown() {
        MockBukkit.unmock();
    }

    private Block place(int x, int y, int z, DeviceType type) {
        Block block = world.getBlockAt(x, y, z);
        block.setType(type.material());
        NodeStore.put(block, NodeBlob.create(type.name()));
        return block;
    }

    /** Controller, one fluid cell and {@code cells} Quantum Cells in a row. */
    private Network network(int cells) {
        Block controller = place(0, 64, 0, DeviceType.MVN_CONTROLLER);
        plugin.networks().registerController(controller);
        place(0, 65, 0, DeviceType.MVN_FLUID_CELL);
        for (int i = 1; i <= cells; i++) {
            place(i, 64, 0, DeviceType.MVN_CELL_T1);
        }
        Network net = plugin.networks().networkByController(controller.getLocation());
        net.scan();
        return net;
    }

    private static RecipeData blueprint() {
        ItemStack[] inputs = new ItemStack[9];
        inputs[0] = new ItemStack(Material.WATER_BUCKET);
        inputs[3] = new ItemStack(Material.SAND);
        return new RecipeData(inputs, new ItemStack(Material.CLOCK));
    }

    private static long count(Network net, Material material) {
        return net.storage().count(i -> i.getType() == material);
    }

    private void click(int raw) {
        server.getPluginManager().callEvent(new InventoryClickEvent(player.getOpenInventory(),
                InventoryType.SlotType.CONTAINER, raw, ClickType.LEFT, InventoryAction.PICKUP_ALL));
    }

    @Test
    void blueprintUsesTheNetworkFluidWhenThereIsNoBucket() {
        Network net = network(4);
        net.storage().deposit(new ItemStack(Material.SAND, 5));
        net.fluidStorage().deposit("WATER", 2500);

        assertTrue(CraftingSupport.tryCraftBlueprint(net, blueprint()));

        assertEquals(1, count(net, Material.CLOCK));
        assertEquals(4, count(net, Material.SAND));
        assertEquals(1500, net.fluidStorage().count("WATER"));
        assertEquals(0, count(net, Material.BUCKET), "no real bucket went in, so none comes out");
    }

    @Test
    void aRealBucketGoesFirstAndComesBackEmpty() {
        Network net = network(4);
        net.storage().deposit(new ItemStack(Material.SAND, 5));
        net.storage().deposit(new ItemStack(Material.WATER_BUCKET));
        net.fluidStorage().deposit("WATER", 1000);

        assertTrue(CraftingSupport.tryCraftBlueprint(net, blueprint()));

        assertEquals(0, count(net, Material.WATER_BUCKET));
        assertEquals(1, count(net, Material.BUCKET), "the empty bucket returns to the network");
        assertEquals(1000, net.fluidStorage().count("WATER"));
    }

    @Test
    void lessThanABucketOfFluidCraftsNothing() {
        Network net = network(4);
        net.storage().deposit(new ItemStack(Material.SAND, 5));
        net.fluidStorage().deposit("WATER", 999);

        assertFalse(CraftingSupport.tryCraftBlueprint(net, blueprint()));

        assertEquals(5, count(net, Material.SAND));
        assertEquals(999, net.fluidStorage().count("WATER"));
    }

    @Test
    void aResultThatDoesNotFitLeavesTheFluidUntouched() {
        Network net = network(1);
        net.storage().deposit(new ItemStack(Material.SAND, 5));
        net.fluidStorage().deposit("WATER", 1000);

        assertFalse(CraftingSupport.tryCraftBlueprint(net, blueprint()), "the only cell holds sand");

        assertEquals(5, count(net, Material.SAND));
        assertEquals(1000, net.fluidStorage().count("WATER"));
    }

    @Test
    void aLegacyRecipeKeyUsesFluidAndReturnsRealBuckets() {
        Network net = network(4);
        net.storage().deposit(new ItemStack(Material.SAND, 5));
        net.storage().deposit(new ItemStack(Material.WATER_BUCKET));
        net.fluidStorage().deposit("WATER", 1000);
        var recipe = CraftingSupport.find(recipeKey.toString());

        assertTrue(CraftingSupport.tryCraftOnce(net, recipe), "with the real bucket");
        assertTrue(CraftingSupport.tryCraftOnce(net, recipe), "with the fluid");
        assertFalse(CraftingSupport.tryCraftOnce(net, recipe), "nothing left");

        assertEquals(2, count(net, Material.CLOCK));
        assertEquals(1, count(net, Material.BUCKET));
        assertEquals(0, net.fluidStorage().count("WATER"));
    }

    @Test
    void theCraftingGridUsesFluidAndReturnsRealBuckets() {
        Network net = network(4);
        net.storage().deposit(new ItemStack(Material.SAND, 5));
        net.storage().deposit(new ItemStack(Material.WATER_BUCKET));
        net.fluidStorage().deposit("WATER", 1000);
        Block grid = place(0, 63, 0, DeviceType.MVN_CRAFTING_GRID);
        NodeBlob blob = NodeStore.get(grid);
        blob.craftingMatrix[0] = new ItemStack(Material.WATER_BUCKET);
        blob.craftingMatrix[3] = new ItemStack(Material.SAND);
        NodeStore.put(grid, blob);

        new CraftingGridMenu(plugin, player, net, grid).openMenu();
        click(33);
        click(33);
        click(33);

        assertTrue(player.getInventory().containsAtLeast(new ItemStack(Material.CLOCK), 2));
        assertFalse(player.getInventory().containsAtLeast(new ItemStack(Material.CLOCK), 3));
        assertEquals(1, count(net, Material.BUCKET));
        assertEquals(0, net.fluidStorage().count("WATER"));
        assertEquals(3, count(net, Material.SAND));
    }

    @Test
    void theRequestTerminalUsesFluidAndReturnsRealBuckets() {
        Network net = network(4);
        Block crafter = place(0, 64, 1, DeviceType.MVN_REQUEST_CRAFTER);
        Block terminal = place(0, 64, -1, DeviceType.MVN_REQUEST_TERMINAL);
        NodeBlob blob = NodeStore.get(crafter);
        blob.blueprintData.add(Blueprints.encode(blueprint()));
        NodeStore.put(crafter, blob);
        net.scan();
        net.storage().deposit(new ItemStack(Material.SAND, 5));
        net.storage().deposit(new ItemStack(Material.WATER_BUCKET));
        net.fluidStorage().deposit("WATER", 1000);

        new RequestTerminalMenu(plugin, player, net, terminal).openMenu();
        click(0);
        click(0);
        click(0);

        assertTrue(player.getInventory().containsAtLeast(new ItemStack(Material.CLOCK), 2));
        assertFalse(player.getInventory().containsAtLeast(new ItemStack(Material.CLOCK), 3));
        assertEquals(1, count(net, Material.BUCKET));
        assertEquals(0, net.fluidStorage().count("WATER"));
        assertEquals(3, count(net, Material.SAND));
    }
}
