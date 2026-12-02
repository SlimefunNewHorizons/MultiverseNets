package com.chagui68.multiversenets.persist;

import org.bukkit.inventory.ItemStack;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

/**
 * [EN] Persistent Node State Data Object (Blob)
 * Serialized into Base64 within the chunk's PersistentDataContainer (PDC).
 *
 * Note: {@code serialVersionUID = 1L} must remain unchanged. Java accommodates new fields
 * during deserialization of legacy blobs (defaulting to null/false/0) only when UID matches.
 *
 * [ES] Objeto de Estado Persistente de Nodo (Blob)
 * Serializado en Base64 dentro del PersistentDataContainer (PDC) del chunk.
 *
 * Nota: {@code serialVersionUID = 1L} se mantiene intacto para garantizar retrocompatibilidad.
 */
public class NodeBlob implements Serializable {

    private static final long serialVersionUID = 1L;

    /** EN: DeviceType name / ES: Nombre del DeviceType. */
    public String typeName;
    /** EN: Sample item template stored in cell / ES: Muestra de ítem almacenado en la celda. */
    public ItemStack cellSample;
    /** EN: Total quantity stored in cell / ES: Cantidad total almacenada en la celda. */
    public long cellAmount;
    /** EN: True when the player explicitly registered the cell item via Set Item, keeping it when emptied. */
    public boolean cellLocked;
    /** EN: Material names/IDs for filtering / ES: Nombres/IDs de materiales para filtro. */
    public List<String> filterMaterials = new ArrayList<>();
    /** EN: Item templates for exact meta/custom filtering / ES: Plantillas de ítems para filtro exacto. */
    public List<ItemStack> filterItems = new ArrayList<>();
    /** EN: True if filter acts as blacklist; false for whitelist / ES: True para blacklist, false para whitelist. */
    public boolean filterBlacklist;
    /** EN: Legacy recipe string keys / ES: Claves de recetas antiguas. */
    public List<String> recipes = new ArrayList<>();
    /** EN: Encoded blueprints installed in auto-crafter / ES: Blueprints codificados en el autocrafteador. */
    public List<String> blueprintData = new ArrayList<>();
    /** EN: Persistent 3x3 crafting matrix template / ES: Matriz plantilla 3x3 persistente. */
    public ItemStack[] craftingMatrix = new ItemStack[9];
    /** EN: Particle visual marker flag / ES: Marca visual de partículas con crayon. */
    public boolean crayon;
    /** EN: Transmitter linked world UUID string / ES: UUID del mundo del transmisor vinculado. */
    public String txWorld;
    /** EN: Transmitter linked block X coordinate / ES: Coordenada X del transmisor vinculado. */
    public int txX;
    /** EN: Transmitter linked block Y coordinate / ES: Coordenada Y del transmisor vinculado. */
    public int txY;
    /** EN: Transmitter linked block Z coordinate / ES: Coordenada Z del transmisor vinculado. */
    public int txZ;
    /** EN: Selected target face direction / ES: Dirección seleccionada (NORTH, SOUTH, etc. o ALL). */
    public String targetFace;
    /** EN: Multi-item storage templates for Greedy Cell / ES: Plantillas de almacenamiento multi-ítem para Greedy Cell. */
    public List<ItemStack> greedySamples = new ArrayList<>();
    /** EN: Multi-item storage quantities for Greedy Cell / ES: Cantidades de almacenamiento multi-ítem para Greedy Cell. */
    public List<Long> greedyAmounts = new ArrayList<>();
    /** EN: CPU Virtual Cache Tier (1: L1, 2: L2, 3: L3, 4: DRAM, 5: Quantum) / ES: Nivel de Caché Virtual de CPU. */
    public int virtualCacheTier;
    /** EN: Multi-item storage templates for Virtual Cache / ES: Plantillas de ítems en la caché virtual. */
    public List<ItemStack> virtualSamples = new ArrayList<>();
    /** EN: Multi-item storage quantities for Virtual Cache / ES: Cantidades de ítems en la caché virtual. */
    public List<Long> virtualAmounts = new ArrayList<>();
    /**
     * EN: Sample (1 unit) of the items waiting in the transit buffer; the quantity is
     * {@link #transitAmount}. Use {@link #transitStack()}, {@link #setTransit} and
     * {@link #addTransit} instead of touching these fields.
     * ES: Muestra (1 unidad) de los ítems que esperan en el búfer de tránsito; la cantidad está en
     * {@link #transitAmount}. Usa {@link #transitStack()}, {@link #setTransit} y {@link #addTransit}.
     */
    public ItemStack transitBuffer;
    /**
     * EN: Units waiting in the transit buffer. Kept apart from the sample because Paper refuses to
     * serialize an ItemStack above 99 units, and a buffer can hold a whole Advanced Grabber cycle
     * (1,024): saving it threw inside the ticker and the items were lost.
     * ES: Unidades en el búfer de tránsito. Va aparte de la muestra porque Paper no serializa un
     * ItemStack de más de 99, y un búfer puede guardar un ciclo entero de un Advanced Grabber
     * (1.024): guardarlo lanzaba una excepción dentro del ticker y los ítems se perdían.
     */
    public long transitAmount;
    /** EN: Target item sample for stock quota limit / ES: Muestra de ítem objetivo para el delimitador de cuota. */
    public ItemStack quotaSample;
    /** EN: Maximum stock quota allowed in the network / ES: Cuota máxima de stock permitida en la red. */
    public long quotaLimit;
    /** EN: Whether quota limiter is actively enforced / ES: Si el delimitador de cuota está activo. */
    public boolean quotaActive = true;
    /** EN: Fluid type name stored in fluid cell (e.g. WATER, LAVA, MILK, HONEY) / ES: Tipo de fluido en la celda. */
    public String fluidType;
    /** EN: Quantity of fluid stored in millibuckets (mB) / ES: Cantidad de fluido almacenada en mB. */
    public long fluidAmount;
    /** EN: Liquid pump mode (DRAIN or FILL) / ES: Modo de bomba de líquidos (DRAIN o FILL). */
    public String pumpMode;
    /** EN: Liquid pump fluid filter (e.g. WATER, LAVA, etc. or null for ANY) / ES: Filtro de fluido para bomba. */
    public String pumpFluid;
    /**
     * EN: UUID of the player who placed this Controller, i.e. the network's owner. Only the
     * Controller carries it. It is what lets a network operate inside the claim of the player who
     * built it, instead of being blocked by land it cannot prove it belongs to.
     * ES: UUID del jugador que colocó este Controlador, es decir, el dueño de la red. Solo lo
     * lleva el Controlador. Es lo que permite a una red operar dentro del reclamo del jugador que
     * la construyó, en vez de quedar bloqueada por tierra que no puede demostrar que es suya.
     */
    public String ownerUuid;
    /** EN: Retained blank blueprints inside Recipe Encoder / ES: Planos en blanco guardados en el codificador. */
    public ItemStack encoderBlank;
    /** EN: Retained encoded blueprint output inside Recipe Encoder / ES: Plano codificado guardado en la salida. */
    public ItemStack encoderOutput;
    /**
     * EN: Legacy (single-module DRAM Bay): DeviceType name of the one installed module. Bays now keep
     * their modules in {@link #bayModules}; {@link #migrateSingleModuleBay()} moves an old bay there.
     * ES: Antiguo (DRAM Bay de un solo módulo): nombre del DeviceType del módulo instalado. Ahora los
     * bays guardan sus módulos en {@link #bayModules}; {@link #migrateSingleModuleBay()} mueve ahí un
     * bay antiguo.
     */
    public String installedModule;
    /**
     * EN: DRAM Bay only: the installed memory modules (up to 18), one blob each. A module blob has
     * the module's DeviceType as {@link #typeName}; an item module keeps its stock in
     * {@link #virtualSamples}/{@link #virtualAmounts} with {@link #virtualCacheTier} set to its tier,
     * the Fluid DRAM in {@link #dramFluids}/{@link #dramFluidAmounts}. Same layout as the stock a
     * module item carries.
     * ES: Solo DRAM Bay: los módulos de memoria instalados (hasta 18), un blob cada uno. El blob de un
     * módulo lleva su DeviceType en {@link #typeName}; un módulo de ítems guarda su stock en
     * {@link #virtualSamples}/{@link #virtualAmounts} con {@link #virtualCacheTier} igual a su nivel,
     * el Fluid DRAM en {@link #dramFluids}/{@link #dramFluidAmounts}. El mismo formato que el stock
     * que lleva el ítem de un módulo.
     */
    public List<NodeBlob> bayModules = new ArrayList<>();
    /**
     * EN: Controller only: memory modules that were installed inside it before the DRAM Bay
     * existed, taken out with their stock and waiting in the Terminal for a player to collect.
     * ES: Solo Controlador: módulos de memoria que estaban dentro de él antes del DRAM Bay, sacados
     * con su stock y esperando en el Terminal a que un jugador los recoja.
     */
    public List<ItemStack> recoveredModules = new ArrayList<>();
    /** EN: Fluid DRAM: fluid names / ES: Fluid DRAM: nombres de fluido. */
    public List<String> dramFluids = new ArrayList<>();
    /** EN: Fluid DRAM: millibuckets per fluid / ES: Fluid DRAM: mB por fluido. */
    public List<Long> dramFluidAmounts = new ArrayList<>();
    /** EN: Chicken Sorter: running / ES: Clasificador de pollos: activo. */
    public boolean chickenActive;
    /** EN: Chicken Sorter: true = pull into the network, false = push out / ES: true = importar, false = exportar. */
    public boolean chickenPull;
    /** EN: Chicken Sorter: accepted products (TYPE:n or SPECIES:id), empty = any / ES: productos aceptados, vacío = cualquiera. */
    public List<String> chickenProducts = new ArrayList<>();
    /** EN: Chicken Sorter: lowest tier accepted (null = 0) / ES: nivel mínimo (null = 0). */
    public Integer chickenMinTier;
    /** EN: Chicken Sorter: highest tier accepted (null = no limit) / ES: nivel máximo (null = sin límite). */
    public Integer chickenMaxTier;
    /** EN: Chicken Sorter: ANY, KNOWN or UNKNOWN DNA / ES: ADN ANY, KNOWN o UNKNOWN. */
    public String chickenKnown;
    /** EN: Chicken Sorter: ANY, ADULT or BABY / ES: ANY, ADULT o BABY. */
    public String chickenAge;
    /** EN: Chicken Sorter: lowest DNA strength accepted (0-6) / ES: fuerza de ADN mínima (0-6). */
    public int chickenMinStrength;
    /** EN: Chicken Sorter: only chickens without mixed (Aa) genes / ES: solo pollos sin genes mixtos (Aa). */
    public boolean chickenPureOnly;
    /** EN: DRAM Loader: item to load into the module / ES: DRAM Loader: ítem a cargar en el módulo. */
    public ItemStack loaderTarget;
    /** EN: DRAM Loader: fluid to load into a Fluid DRAM / ES: DRAM Loader: fluido a cargar en un Fluid DRAM. */
    public String loaderFluid;
    /** EN: DRAM Loader: amount the module must end up holding, 0 = fill it / ES: cantidad final, 0 = llenarlo. */
    public long loaderAmount;
    /** EN: DRAM Loader: loading / ES: DRAM Loader: cargando. */
    public boolean loaderActive;
    /**
     * EN: Network Cable: the block (1 unit) it is camouflaged as, held here until taken back or the
     * cable is broken. ES: Cable de red: el bloque (1 unidad) cuyo aspecto tiene, guardado aquí hasta
     * que se recupera o se rompe el cable.
     */
    public ItemStack camouflage;
    /** EN: Network Cable: its colour (DyeColor name), null = plain glass / ES: color del cable, null = cristal. */
    public String cableColor;

    public long totalDramFluid() {
        long total = 0;
        if (dramFluidAmounts != null) {
            for (Long amt : dramFluidAmounts) {
                if (amt != null) {
                    total += amt;
                }
            }
        }
        return total;
    }

    public long dramFluidAmount(String fluid) {
        int idx = indexOfDramFluid(fluid);
        return idx < 0 ? 0 : dramFluidAmounts.get(idx);
    }

    public int indexOfDramFluid(String fluid) {
        if (fluid == null || dramFluids == null) {
            return -1;
        }
        for (int i = 0; i < dramFluids.size(); i++) {
            if (fluid.equalsIgnoreCase(dramFluids.get(i))) {
                return i;
            }
        }
        return -1;
    }

    public void addDramFluid(String fluid, long amount) {
        if (fluid == null || amount <= 0) {
            return;
        }
        if (dramFluids == null) {
            dramFluids = new ArrayList<>();
        }
        if (dramFluidAmounts == null) {
            dramFluidAmounts = new ArrayList<>();
        }
        int idx = indexOfDramFluid(fluid);
        if (idx >= 0) {
            dramFluidAmounts.set(idx, dramFluidAmounts.get(idx) + amount);
        } else {
            dramFluids.add(fluid.toUpperCase(java.util.Locale.ROOT));
            dramFluidAmounts.add(amount);
        }
    }

    public long removeDramFluid(String fluid, long amount) {
        int idx = indexOfDramFluid(fluid);
        if (idx < 0 || amount <= 0) {
            return 0;
        }
        long current = dramFluidAmounts.get(idx);
        long take = Math.min(current, amount);
        if (current - take <= 0) {
            dramFluids.remove(idx);
            dramFluidAmounts.remove(idx);
        } else {
            dramFluidAmounts.set(idx, current - take);
        }
        return take;
    }

    /**
     * EN: Returns the combined sum of all items stored in the Greedy Cell.
     *
     * ES: Devuelve la suma combinada de todos los ítems almacenados en la Greedy Cell.
     */
    public long totalGreedyAmount() {
        long total = 0;
        if (greedyAmounts != null) {
            for (Long amt : greedyAmounts) {
                if (amt != null) {
                    total += amt;
                }
            }
        }
        return total;
    }

    /**
     * EN: Finds the index of a matching item sample in greedy storage.
     *
     * ES: Encuentra el índice de una muestra coincidente en el almacenamiento greedy.
     */
    public int indexOfGreedySample(ItemStack item) {
        if (item == null || greedySamples == null) {
            return -1;
        }
        for (int i = 0; i < greedySamples.size(); i++) {
            if (com.chagui68.multiversenets.util.StackUtils.itemsMatch(greedySamples.get(i), item)) {
                return i;
            }
        }
        return -1;
    }

    /**
     * EN: Adds an item amount to the multi-item greedy storage.
     *
     * ES: Añade una cantidad de ítem al almacenamiento greedy multi-ítem.
     */
    public void addGreedyItem(ItemStack item, long amount) {
        if (item == null || amount <= 0) {
            return;
        }
        if (greedySamples == null) {
            greedySamples = new ArrayList<>();
        }
        if (greedyAmounts == null) {
            greedyAmounts = new ArrayList<>();
        }
        int idx = indexOfGreedySample(item);
        if (idx >= 0) {
            greedyAmounts.set(idx, greedyAmounts.get(idx) + amount);
        } else {
            greedySamples.add(com.chagui68.multiversenets.util.StackUtils.getAsQuantity(item, 1));
            greedyAmounts.add(amount);
        }
    }

    /**
     * EN: Removes up to {@code amount} of an item at the given index.
     *
     * ES: Retira hasta {@code amount} del ítem en el índice especificado.
     */
    public long removeGreedyItem(int index, long amount) {
        if (greedyAmounts == null || index < 0 || index >= greedyAmounts.size() || amount <= 0) {
            return 0;
        }
        long current = greedyAmounts.get(index);
        long take = Math.min(current, amount);
        long remaining = current - take;
        if (remaining <= 0) {
            greedySamples.remove(index);
            greedyAmounts.remove(index);
        } else {
            greedyAmounts.set(index, remaining);
        }
        return take;
    }

    public long totalVirtualAmount() {
        long total = 0;
        if (virtualAmounts != null) {
            for (Long amt : virtualAmounts) {
                if (amt != null) {
                    total += amt;
                }
            }
        }
        return total;
    }

    public int indexOfVirtualSample(ItemStack item) {
        if (item == null || virtualSamples == null) {
            return -1;
        }
        for (int i = 0; i < virtualSamples.size(); i++) {
            if (com.chagui68.multiversenets.util.StackUtils.itemsMatch(virtualSamples.get(i), item)) {
                return i;
            }
        }
        return -1;
    }

    public void addVirtualItem(ItemStack item, long amount) {
        if (item == null || amount <= 0) {
            return;
        }
        if (virtualSamples == null) {
            virtualSamples = new ArrayList<>();
        }
        if (virtualAmounts == null) {
            virtualAmounts = new ArrayList<>();
        }
        int idx = indexOfVirtualSample(item);
        if (idx >= 0) {
            virtualAmounts.set(idx, virtualAmounts.get(idx) + amount);
        } else {
            virtualSamples.add(com.chagui68.multiversenets.util.StackUtils.getAsQuantity(item, 1));
            virtualAmounts.add(amount);
        }
    }

    public long removeVirtualItem(int index, long amount) {
        if (virtualAmounts == null || index < 0 || index >= virtualAmounts.size() || amount <= 0) {
            return 0;
        }
        long current = virtualAmounts.get(index);
        long take = Math.min(current, amount);
        long remaining = current - take;
        if (remaining <= 0) {
            virtualSamples.remove(index);
            virtualAmounts.remove(index);
        } else {
            virtualAmounts.set(index, remaining);
        }
        return take;
    }

    /**
     * EN: Units waiting in the transit buffer. Blobs saved before {@link #transitAmount} existed
     * kept the quantity in the sample itself, so that is the fallback.
     * ES: Unidades en el búfer de tránsito. Los blobs guardados antes de {@link #transitAmount}
     * llevaban la cantidad en la propia muestra, de ahí el respaldo.
     */
    public long transitAmount() {
        if (transitBuffer == null || transitBuffer.getType().isAir()) {
            return 0;
        }
        return transitAmount > 0 ? transitAmount : transitBuffer.getAmount();
    }

    public boolean hasTransit() {
        return transitAmount() > 0;
    }

    /**
     * EN: The buffered items as a single stack (in memory only, it may exceed 99), or null.
     * ES: Los ítems del búfer como un solo stack (solo en memoria, puede pasar de 99), o null.
     */
    public ItemStack transitStack() {
        long amount = transitAmount();
        if (amount <= 0) {
            return null;
        }
        return com.chagui68.multiversenets.util.StackUtils.getAsQuantity(transitBuffer,
                (int) Math.min(Integer.MAX_VALUE, amount));
    }

    /**
     * EN: Replaces the buffer with {@code stack} (null or empty clears it).
     * ES: Reemplaza el búfer por {@code stack} (null o vacío lo vacía).
     */
    public void setTransit(ItemStack stack) {
        if (stack == null || stack.getType().isAir() || stack.getAmount() <= 0) {
            transitBuffer = null;
            transitAmount = 0;
            return;
        }
        transitBuffer = com.chagui68.multiversenets.util.StackUtils.getAsQuantity(stack, 1);
        transitAmount = stack.getAmount();
    }

    /**
     * EN: Adds {@code stack} to the buffer. False when the buffer already holds a different item,
     * in which case nothing changes and the caller keeps the stack.
     * ES: Suma {@code stack} al búfer. False si el búfer ya tiene otro ítem; entonces no cambia
     * nada y el llamante conserva el stack.
     */
    public boolean addTransit(ItemStack stack) {
        if (stack == null || stack.getType().isAir() || stack.getAmount() <= 0) {
            return true;
        }
        if (!hasTransit()) {
            setTransit(stack);
            return true;
        }
        if (!com.chagui68.multiversenets.util.StackUtils.itemsMatch(transitBuffer, stack)) {
            return false;
        }
        long total = transitAmount() + stack.getAmount();
        transitBuffer = com.chagui68.multiversenets.util.StackUtils.getAsQuantity(transitBuffer, 1);
        transitAmount = total;
        return true;
    }

    /**
     * EN: Parses {@link #ownerUuid} back into a UUID, or null when absent/corrupt.
     *
     * ES: Convierte {@link #ownerUuid} en UUID, o null si falta o está corrupto.
     */
    public java.util.UUID owner() {
        if (ownerUuid == null || ownerUuid.isBlank()) {
            return null;
        }
        try {
            return java.util.UUID.fromString(ownerUuid);
        } catch (IllegalArgumentException ignored) {
            return null;
        }
    }

    /**
     * EN: Factory method to create a new NodeBlob for a given device type.
     *
     * ES: Método factoría para crear un nuevo NodeBlob con el tipo especificado.
     */
    public static NodeBlob create(String typeName) {
        NodeBlob blob = new NodeBlob();
        blob.typeName = typeName;
        return blob;
    }

    /**
     * EN: A DRAM Bay saved when it held a single module keeps that module (and its stock) on its
     * own fields. This moves it into {@link #bayModules} as module 1 and clears those fields. Does
     * nothing for anything else. True when something moved.
     *
     * ES: Un DRAM Bay guardado cuando solo admitía un módulo tiene ese módulo (y su stock) en sus
     * propios campos. Esto lo pasa a {@link #bayModules} como módulo 1 y limpia esos campos. No hace
     * nada con lo demás. True si se movió algo.
     */
    public boolean migrateSingleModuleBay() {
        if (bayModules == null) {
            bayModules = new ArrayList<>();
        }
        if (installedModule == null || !("MVN_DRAM_BAY".equals(typeName) || "DRAM_BAY".equals(typeName))) {
            return false;
        }
        NodeBlob module = create(installedModule);
        module.virtualCacheTier = virtualCacheTier;
        module.virtualSamples = virtualSamples != null ? virtualSamples : new ArrayList<>();
        module.virtualAmounts = virtualAmounts != null ? virtualAmounts : new ArrayList<>();
        module.dramFluids = dramFluids != null ? dramFluids : new ArrayList<>();
        module.dramFluidAmounts = dramFluidAmounts != null ? dramFluidAmounts : new ArrayList<>();
        bayModules.add(0, module);
        installedModule = null;
        virtualCacheTier = 0;
        virtualSamples = new ArrayList<>();
        virtualAmounts = new ArrayList<>();
        dramFluids = new ArrayList<>();
        dramFluidAmounts = new ArrayList<>();
        return true;
    }
}
