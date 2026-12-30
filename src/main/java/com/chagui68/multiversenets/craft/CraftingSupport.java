package com.chagui68.multiversenets.craft;

import com.chagui68.multiversenets.compat.SlimefunBridge;
import com.chagui68.multiversenets.net.Network;
import com.chagui68.multiversenets.net.NetworkStorage;
import com.chagui68.multiversenets.persist.NodeBlob;
import com.chagui68.multiversenets.util.StackUtils;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ComplexRecipe;
import org.bukkit.inventory.CookingRecipe;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.Recipe;
import org.bukkit.inventory.RecipeChoice;
import org.bukkit.inventory.ShapedRecipe;
import org.bukkit.inventory.ShapelessRecipe;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Utility helper for network autocrafting operations (both recipe keys and blueprints).
 *
 * Clase utilitaria para operaciones de autocrafteo en la red (tanto claves de receta como planos).
 */
public final class CraftingSupport {

    private CraftingSupport() {
    }

    /**
     * Finds a registered Bukkit recipe from its NamespacedKey string.
 *
     * Busca una receta registrada de Bukkit a partir de su cadena de texto NamespacedKey.
     *
     * @param key String representation of NamespacedKey / Representación en texto de NamespacedKey
     * @return Bukkit Recipe or null / Receta de Bukkit o null
     */
    public static Recipe find(String key) {
        NamespacedKey nk = NamespacedKey.fromString(key);
        return nk == null ? null : Bukkit.getRecipe(nk);
    }

    /**
     * Extracts ingredient choices and their required counts from a Bukkit recipe.
 *
     * Extrae las opciones de ingredientes y sus cantidades requeridas de una receta Bukkit.
     *
     * @param recipe Target recipe / Receta objetivo
     * @return List of RecipeChoice requirements / Lista de requisitos RecipeChoice
     */
    public static List<Map.Entry<RecipeChoice, Integer>> requirements(Recipe recipe) {
        List<Map.Entry<RecipeChoice, Integer>> reqs = new ArrayList<>();
        if (recipe instanceof ShapedRecipe shaped) {
            Map<RecipeChoice, Integer> merged = new LinkedHashMap<>();
            for (RecipeChoice choice : shaped.getChoiceMap().values()) {
                if (choice != null) {
                    merged.merge(choice, 1, Integer::sum);
                }
            }
            merged.forEach((k, v) -> reqs.add(Map.entry(k, v)));
        } else if (recipe instanceof ShapelessRecipe shapeless) {
            Map<RecipeChoice, Integer> merged = new LinkedHashMap<>();
            for (RecipeChoice choice : shapeless.getChoiceList()) {
                if (choice != null) {
                    merged.merge(choice, 1, Integer::sum);
                }
            }
            merged.forEach((k, v) -> reqs.add(Map.entry(k, v)));
        } else if (recipe instanceof CookingRecipe<?> cooking) {
            RecipeChoice choice = cooking.getInputChoice();
            if (choice != null) {
                reqs.add(Map.entry(choice, 1));
            }
        }
        return reqs;
    }

    /**
     * Attempts to craft the first viable recipe configured in the node blob.
 *
     * Intenta craftear la primera receta viable configurada en el blob del nodo.
     *
     * @param net Target network / Red objetivo
     * @param blob Node configuration blob / Blob de configuración del nodo
     * @param limit Skip recipes whose result already reaches this stock (below 0: no cap) / Tope de stock
     * @return true if crafted / true si se crafteó
     */
    public static boolean tryCraftAll(Network net, NodeBlob blob, long limit) {
        boolean crafted = false;
        for (String key : new ArrayList<>(blob.recipes)) {
            Recipe recipe = find(key);
            if (recipe == null || recipe instanceof ComplexRecipe) {
                continue;
            }
            if (limit >= 0 && net.storage().countOf(recipe.getResult(), true) >= limit) {
                continue;
            }
            if (tryCraftOnce(net, recipe)) {
                crafted = true;
                break;
            }
        }
        return crafted;
    }

    /**
     * Attempts a single craft of a given Bukkit recipe using network storage items.
 *
     * Intenta un único crafteo de una receta Bukkit usando ítems del almacenamiento de red.
     *
     * @param net Target network / Red objetivo
     * @param recipe Bukkit recipe / Receta Bukkit
     * @return true if crafted and deposited / true si se crafteó y depositó
     */
    public static boolean tryCraftOnce(Network net, Recipe recipe) {
        var reqs = requirements(recipe);
        if (reqs.isEmpty()) {
            return false;
        }
        for (var entry : reqs) {
            RecipeChoice choice = entry.getKey();
            int needed = entry.getValue();
            if (net.storage().count(choice::test, choiceMaterials(choice))
                    + fluidContainers(net, fluidSample(choice)) < needed) {
                return false;
            }
        }
        List<ItemStack> taken = new ArrayList<>();
        Map<String, Long> owedFluids = new LinkedHashMap<>();
        for (var entry : reqs) {
            ItemStack got = net.storage().withdraw(entry.getKey()::test, choiceMaterials(entry.getKey()),
                    entry.getValue(), -1L, true);
            int have = got == null ? 0 : got.getAmount();
            if (have > 0) {
                taken.add(got);
            }
            if (have < entry.getValue()
                    && !oweFluid(net, fluidSample(entry.getKey()), entry.getValue() - have, owedFluids)) {
                returnOrDrop(net, taken);
                return false;
            }
        }
        // El crafteo ya ocurrio: lo que no quepa en la red cae junto al controlador, no desaparece.
        returnOrDrop(net, List.of(recipe.getResult().clone()));
        settle(net, taken, owedFluids);
        return true;
    }

    /** Filled containers whose fluid the network can store / Envases llenos cuyo fluido guarda la red. */
    private static final List<Material> FLUID_CONTAINERS = List.of(
            Material.WATER_BUCKET, Material.LAVA_BUCKET, Material.MILK_BUCKET, Material.HONEY_BOTTLE);

    private record Fluid(String name, int mb) {
    }

    /**
     * EN: The network fluid that stands in for a plain filled container, or null. Powder snow is left
     * out: crafting does not give its bucket back, so its fluid alone would save a real bucket.
     * ES: El fluido de la red que suple a un envase lleno normal, o null. La nieve en polvo queda
     * fuera: el crafteo no devuelve su cubo, así que usar solo el fluido ahorraría un cubo real.
     */
    private static Fluid fluidOf(ItemStack sample) {
        if (sample == null || !FLUID_CONTAINERS.contains(sample.getType())
                || !sample.isSimilar(new ItemStack(sample.getType()))) {
            return null;
        }
        return switch (sample.getType()) {
            case WATER_BUCKET -> new Fluid("WATER", 1000);
            case LAVA_BUCKET -> new Fluid("LAVA", 1000);
            case MILK_BUCKET -> new Fluid("MILK", 1000);
            case HONEY_BOTTLE -> new Fluid("HONEY", 250);
            default -> null;
        };
    }

    private static ItemStack fluidSample(RecipeChoice choice) {
        for (Material material : FLUID_CONTAINERS) {
            ItemStack sample = new ItemStack(material);
            if (choice.test(sample)) {
                return sample;
            }
        }
        return null;
    }

    /** Containers of {@code sample} the stored fluid could fill / Envases que llenaría el fluido guardado. */
    private static long fluidContainers(Network net, ItemStack sample) {
        Fluid fluid = fluidOf(sample);
        return fluid == null ? 0 : net.fluidStorage().count(fluid.name()) / fluid.mb();
    }

    /** The stored fluids as the filled containers a recipe asks for / Los fluidos como envases llenos. */
    public static List<NetworkStorage.View> fluidsAsContainers(Network net) {
        List<NetworkStorage.View> views = new ArrayList<>();
        for (Material material : FLUID_CONTAINERS) {
            ItemStack sample = new ItemStack(material);
            views.add(new NetworkStorage.View(sample, fluidContainers(net, sample)));
        }
        return views;
    }

    /** Units of an ingredient a craft can use: stored items plus fluid / Unidades utilizables. */
    public static long available(Network net, ItemStack sample, boolean checkLore) {
        return net.storage().countOf(sample, checkLore) + fluidContainers(net, sample);
    }

    /**
     * EN: Covers {@code missing} containers with fluid, noting the volume in {@code owed} without
     * taking it yet: {@link #settle} takes it once the craft is certain, so a failed craft has no
     * fluid to give back. Returns false if the network does not hold enough.
     * ES: Cubre {@code missing} envases con fluido y apunta el volumen en {@code owed} sin sacarlo
     * aún: {@link #settle} lo saca cuando el crafteo es seguro, así un crafteo fallido no tiene
     * fluido que devolver. Devuelve false si la red no tiene bastante.
     */
    public static boolean oweFluid(Network net, ItemStack sample, int missing, Map<String, Long> owed) {
        Fluid fluid = fluidOf(sample);
        if (fluid == null) {
            return false;
        }
        long total = owed.getOrDefault(fluid.name(), 0L) + (long) missing * fluid.mb();
        if (net.fluidStorage().count(fluid.name()) < total) {
            return false;
        }
        owed.put(fluid.name(), total);
        return true;
    }

    /** Takes the fluid a finished craft owes / Saca el fluido que debe un crafteo terminado. */
    public static void payFluids(Network net, Map<String, Long> owed) {
        owed.forEach((fluid, mb) -> net.fluidStorage().withdraw(fluid, mb));
    }

    /** What crafting leaves of the items it used: empty buckets and bottles / Envases vacíos que quedan. */
    public static List<ItemStack> emptyContainers(List<ItemStack> used) {
        List<ItemStack> empties = new ArrayList<>();
        for (ItemStack stack : used) {
            // Los unicos items vanilla que dejan envase al craftear.
            Material empty = switch (stack.getType()) {
                case WATER_BUCKET, LAVA_BUCKET, MILK_BUCKET -> Material.BUCKET;
                case HONEY_BOTTLE, DRAGON_BREATH -> Material.GLASS_BOTTLE;
                default -> null;
            };
            if (empty != null) {
                empties.add(new ItemStack(empty, stack.getAmount()));
            }
        }
        return empties;
    }

    private static void settle(Network net, List<ItemStack> used, Map<String, Long> owed) {
        payFluids(net, owed);
        returnOrDrop(net, emptyContainers(used));
    }

    /**
     * EN: The Materials a recipe choice can accept, or null when it is not a material or exact
     * choice. Lets the storage look only at those cells.
     * ES: Los Material que acepta una opción de receta, o null si no es de material ni exacta.
     */
    static java.util.Set<org.bukkit.Material> choiceMaterials(RecipeChoice choice) {
        if (choice instanceof RecipeChoice.MaterialChoice mc) {
            return mc.getChoices().isEmpty() ? java.util.Set.of() : java.util.EnumSet.copyOf(mc.getChoices());
        }
        if (choice instanceof RecipeChoice.ExactChoice ec) {
            java.util.EnumSet<org.bukkit.Material> out = java.util.EnumSet.noneOf(org.bukkit.Material.class);
            for (ItemStack option : ec.getChoices()) {
                if (option != null) {
                    out.add(option.getType());
                }
            }
            return out;
        }
        return null;
    }

    /**
     * EN: Puts every stack back into the network and drops ONLY what did not fit next to the
     * controller. Dropping the whole stack after a partial deposit would duplicate the part that
     * did get stored, which is what the old rollback did.
     *
     * ES: Devuelve cada stack a la red y suelta SOLO lo que no cupo junto al controlador. Soltar el
     * stack entero tras un depósito parcial duplicaría la parte que sí entró, que es lo que hacía
     * el rollback anterior.
     */
    static void returnOrDrop(Network net, List<ItemStack> stacks) {
        for (ItemStack stack : stacks) {
            if (stack == null || stack.getAmount() <= 0) {
                continue;
            }
            int leftover = net.storage().deposit(stack);
            if (leftover > 0) {
                var controller = net.block(net.controllerPos());
                controller.getWorld().dropItemNaturally(controller.getLocation().add(0.5, 1.0, 0.5),
                        StackUtils.getAsQuantity(stack, leftover));
            }
        }
    }

    /**
     * Crafts once from an installed Blueprint (NetworksV6 auto-crafter logic):
     * *   - Resolves the vanilla recipe from the matrix and asserts its output matches the blueprint.
     *   - Aggregates ingredient requirements and checks all-or-nothing availability.
     *   - Extracts ingredients item-by-item; rolls back if anything fails midway.
     *   - Deposits the result; rolls back ingredients if output did not fit.
     * * 
     * Craftea una vez desde un Blueprint instalado (lógica de NetworkAutoCrafter):
     * *   - Resuelve la receta de vanilla de la matriz y exige que su salida coincida con la del blueprint.
     *   - Cuenta los ingredientes agrupados y comprueba disponibilidad antes de tocar nada (all-or-nothing).
     *   - Extrae ingrediente a ingrediente; si alguno falla a mitad, devuelve lo sacado.
     *   - Entrega el resultado a la red; si no cupo entero, revierte los ingredientes extraídos.
     * *
     * @param net Target network / Red objetivo
     * @param data Blueprint recipe data / Datos de la receta del plano
     * @return true if successfully crafted and deposited / true si se crafteó y depositó con éxito
     */
    public static boolean tryCraftBlueprint(Network net, RecipeData data) {
        if (data == null || Blueprints.isEmpty(data.inputs) || data.output == null) {
            return false;
        }
        ItemStack result = blueprintResult(net, data);
        if (result == null) {
            return false;
        }
        return craftWithResult(net, data, result);
    }

    private record ResolvedResult(ItemStack result, long at) {
    }

    /**
     * Result of a blueprint, by blueprint instance (decoded blueprints are shared, see
     * {@link Blueprints#decodeCached}). Resolving meant serializing the matrix for the cache key,
     * matching Bukkit recipes and, for Slimefun blueprints, scanning every Slimefun recipe, on every
     * craft cycle of every crafter. Answers expire so a recipe registered later is picked up.
     */
    private static final Map<RecipeData, ResolvedResult> RESULTS =
            java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());
    private static final long RESULT_TTL_MS = 30_000L;

    /** Drops every cached blueprint result, together with {@link Blueprints#clearRecipeCache}. */
    public static void clearResultCache() {
        RESULTS.clear();
    }

    private static ItemStack blueprintResult(Network net, RecipeData data) {
        long now = System.currentTimeMillis();
        ResolvedResult cached = RESULTS.get(data);
        if (cached == null || now - cached.at() > RESULT_TTL_MS) {
            cached = new ResolvedResult(resolveResult(net, data), now);
            RESULTS.put(data, cached);
        }
        return cached.result() == null ? null : cached.result().clone();
    }

    private static ItemStack resolveResult(Network net, RecipeData data) {
        ItemStack result = null;
        Recipe recipe = Blueprints.resolve(data.inputs, net.world());
        if (Blueprints.matchesOutput(recipe, data.output)) {
            result = recipe.getResult().clone();
        } else if (SlimefunBridge.isAvailable()) {
            ItemStack sfResult = SlimefunBridge.findSlimefunRecipe(data.inputs);
            if (sfResult != null) {
                String expectedId = SlimefunBridge.getId(data.output);
                String actualId = SlimefunBridge.getId(sfResult);
                if (expectedId != null && expectedId.equalsIgnoreCase(actualId)) {
                    result = sfResult.clone();
                } else if (StackUtils.itemsMatch(sfResult, data.output, false)) {
                    result = sfResult.clone();
                }
            }
        }
        if (result == null && data.output != null && (SlimefunBridge.isSlimefunItem(data.output) || SlimefunBridge.getId(data.output) != null)) {
            result = data.output.clone();
        }
        return result;
    }

    private static boolean craftWithResult(Network net, RecipeData data, ItemStack result) {
        record Need(ItemStack sample, int amount) {
        }
        List<Need> needs = new ArrayList<>();
        for (ItemStack input : data.inputs) {
            if (input == null || input.getType().isAir()) {
                continue;
            }
            boolean merged = false;
            for (int i = 0; i < needs.size(); i++) {
                Need n = needs.get(i);
                if (StackUtils.itemsMatch(n.sample(), input)) {
                    needs.set(i, new Need(n.sample(), n.amount() + 1));
                    merged = true;
                    break;
                }
            }
            if (!merged) {
                needs.add(new Need(StackUtils.getAsQuantity(input, 1), 1));
            }
        }
        for (Need need : needs) {
            if (available(net, need.sample(), true) < need.amount()) {
                return false;
            }
        }

        List<ItemStack> taken = new ArrayList<>();
        Map<String, Long> owedFluids = new LinkedHashMap<>();
        for (Need need : needs) {
            ItemStack got = net.storage().withdraw(item -> StackUtils.itemsMatch(item, need.sample()),
                    com.chagui68.multiversenets.net.NetworkStorage.only(need.sample().getType()), need.amount(), -1L, true);
            int have = got == null ? 0 : got.getAmount();
            if (have > 0) {
                taken.add(got);
            }
            if (have < need.amount() && !oweFluid(net, need.sample(), need.amount() - have, owedFluids)) {
                returnOrDrop(net, taken);
                return false;
            }
        }

        int resultAmount = result.getAmount();
        int leftover = net.storage().deposit(result);
        if (leftover > 0) {
            // No cupo entero. Se retira lo que si entro del resultado y se devuelven los
            // ingredientes: o el crafteo ocurre entero o no ocurre. Antes la parte depositada se
            // quedaba en la red ADEMAS de los ingredientes devueltos.
            int stored = resultAmount - leftover;
            if (stored > 0) {
                ItemStack sample = StackUtils.getAsQuantity(result, 1);
                ItemStack back = net.storage().withdraw(item -> StackUtils.itemsMatch(item, sample), stored);
                int recovered = back == null ? 0 : back.getAmount();
                if (recovered < stored) {
                    // La red ya no devuelve todo el resultado (algo lo consumio en medio): el
                    // crafteo se da por hecho y los ingredientes no vuelven.
                    if (back != null) {
                        returnOrDrop(net, List.of(back));
                    }
                    returnOrDrop(net, List.of(StackUtils.getAsQuantity(result, leftover)));
                    settle(net, taken, owedFluids);
                    return true;
                }
            }
            returnOrDrop(net, taken);
            return false;
        }
        settle(net, taken, owedFluids);
        return true;
    }
}
