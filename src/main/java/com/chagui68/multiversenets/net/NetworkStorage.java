package com.chagui68.multiversenets.net;

import com.chagui68.multiversenets.compat.SlimefunBridge;
import com.chagui68.multiversenets.item.DeviceType;
import com.chagui68.multiversenets.persist.NodeBlob;
import com.chagui68.multiversenets.persist.NodeStore;
import com.chagui68.multiversenets.util.PosUtil;
import com.chagui68.multiversenets.util.Settings;
import com.chagui68.multiversenets.util.StackUtils;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

/**
 * [EN] Network Storage Engine
 * Aggregated storage engine combining:
 * 1. Memory modules (T1-T5 in DRAM Bays; a legacy module inside the Controller still counts)
 * 2. Quantum Cells (T1-T6) & Infinity Barrels
 * 3. External Slimefun Barrels (Native integration via SlimefunBridge)
 * 4. Dedicated Greedy Cells (Output buffers / sinks)
 *
 * [ES] Motor de Almacenamiento Agregado de Red
 * Combina los módulos de memoria de los DRAM Bays, Celdas Cuánticas, Barriles de Slimefun y Celdas Greedy.
 */
public class NetworkStorage {

    private static final long VIEW_CACHE_MS = 500;

    public record View(ItemStack sample, long amount) {
    }

    private record CellRef(long pos, int tier, boolean greedy, boolean barrel) {
    }

    private static final class CellState {
        private final long pos;
        private final boolean greedy;
        private final boolean barrel;
        private final Block block;
        private final NodeBlob blob;
        private final long capacity;
        /** Position in the network's cell order; every pass keeps it / Orden de la celda en la red. */
        private final int order;
        private boolean dirty;

        private CellState(long pos, boolean greedy, boolean barrel, Block block, NodeBlob blob, long capacity,
                          int order) {
            this.pos = pos;
            this.greedy = greedy;
            this.barrel = barrel;
            this.block = block;
            this.blob = blob;
            this.capacity = capacity;
            this.order = order;
        }
    }

    private static final java.util.Comparator<CellState> BY_ORDER = java.util.Comparator.comparingInt(c -> c.order);

    /**
     * One item memory module. {@code blob} holds the stock; {@code owner} is what gets saved: the
     * DRAM Bay that contains the module (up to 18 per bay), or the module's own blob for a legacy
     * Controller cache.
     */
    private static final class VirtualCacheState {
        private final Block block;
        private final NodeBlob owner;
        private final NodeBlob blob;
        private final long capacity;
        private boolean dirty;

        private VirtualCacheState(Block block, NodeBlob owner, NodeBlob blob, long capacity) {
            this.block = block;
            this.owner = owner;
            this.blob = blob;
            this.capacity = capacity;
        }
    }

    private final Network network;
    private final List<CellRef> cells = new ArrayList<>();
    private final List<Long> bays = new ArrayList<>();
    // Posiciones por tipo, rehechas solo cuando cambia la topologia. Antes cada deposito recorria
    // todos los nodos de la red buscando Quota Limiters y cada prueba de filtro de una Greedy Cell
    // los recorria otra vez buscando Pushers.
    private final List<Long> pushers = new ArrayList<>();
    private final List<Long> limiters = new ArrayList<>();
    private final List<Long> purgers = new ArrayList<>();
    private long boundVersion = -1;
    private List<View> viewCache;
    private long viewCacheAt;

    // Lo leido de las celdas, valido durante un tick mientras no cambien ni la topologia ni la
    // instancia viva de ningun nodo (NodeStore.liveEpoch). Un ciclo del ticker hace decenas de
    // depositos y retiradas sobre la misma red; antes cada uno releia todas las celdas, los
    // modulos de memoria y los barriles de Slimefun.
    private static final int NO_TICK = Integer.MIN_VALUE;
    private List<CellState> cachedStates;
    /**
     * Indice de {@link #cachedStates}, rehecho con ella. Cada deposito, retirada y conteo recorria
     * todas las celdas de la red; con miles de celdas y cientos de Grabbers, Pushers, Purgers y
     * Crafters eso era el coste dominante de una red grande. Ahora cada paso mira solo las celdas
     * del Material del item (o de los Material que admite el filtro). Todas las listas conservan el
     * orden de la red, asi que el resultado es el mismo que recorriendolas todas.
     */
    private final Map<Material, List<CellState>> cellsByMaterial = new EnumMap<>(Material.class);
    /** Cells and barrels with no item yet, in network order / Celdas sin ítem, en orden. */
    private final List<CellState> emptyCells = new ArrayList<>();
    private final List<CellState> greedyCells = new ArrayList<>();
    private List<VirtualCacheState> cachedCaches;
    private List<Block> cachedBarrels;
    private List<VanillaStorage.Linked> cachedContainers = List.of();
    private int fingerprintTick = NO_TICK;
    private long fingerprint;
    private long cachedVersion = -1;
    private long cachedEpoch = -1;
    private int cachedTick = NO_TICK;
    /** Bumped on every change of stored items, for menus that redraw only on change / Sello de cambios. */
    private long changeStamp;

    public NetworkStorage(Network network) {
        this.network = network;
    }

    public synchronized void invalidate() {
        boundVersion = -1;
        viewCache = null;
        cachedStates = null;
        changeStamp++;
    }

    /** Changes whenever the stored items may have changed / Cambia cuando pudo cambiar lo guardado. */
    public synchronized long changeStamp() {
        if (network.vanillaContainers().isEmpty()) {
            return changeStamp;
        }
        // Un cofre enlazado tambien cambia a mano o con una tolva, sin pasar por la red.
        int tick = currentTick();
        if (tick == NO_TICK || tick != fingerprintTick) {
            fingerprint = VanillaStorage.fingerprint(loadContainers());
            fingerprintTick = tick;
        }
        return changeStamp * 31 + fingerprint;
    }

    private static int currentTick() {
        try {
            return org.bukkit.Bukkit.getCurrentTick();
        } catch (RuntimeException | LinkageError noServer) {
            return NO_TICK;
        }
    }

    /** Loads cells, memory modules and Slimefun barrels once per tick / Una lectura por tick. */
    private void ensureLoaded() {
        sync();
        int tick = currentTick();
        long epoch = NodeStore.liveEpoch();
        if (cachedStates != null && tick != NO_TICK && cachedTick == tick
                && cachedEpoch == epoch && cachedVersion == boundVersion) {
            return;
        }
        cachedStates = loadCells();
        indexCells(cachedStates);
        cachedCaches = loadVirtualCachesUncached();
        cachedBarrels = loadSfBarrelsUncached();
        cachedContainers = VanillaStorage.load(network);
        cachedTick = tick;
        cachedEpoch = epoch;
        cachedVersion = boundVersion;
    }

    private List<VirtualCacheState> loadVirtualCaches() {
        ensureLoaded();
        return cachedCaches;
    }

    private void indexCells(List<CellState> states) {
        cellsByMaterial.clear();
        emptyCells.clear();
        greedyCells.clear();
        for (CellState state : states) {
            if (state.greedy) {
                greedyCells.add(state);
            } else if (state.blob.cellSample == null) {
                emptyCells.add(state);
            } else {
                cellsByMaterial.computeIfAbsent(state.blob.cellSample.getType(), m -> new ArrayList<>()).add(state);
            }
        }
    }

    /** Inserts keeping network order / Inserta conservando el orden de la red. */
    private static void insertOrdered(List<CellState> list, CellState state) {
        int at = java.util.Collections.binarySearch(list, state, BY_ORDER);
        list.add(at < 0 ? -at - 1 : at, state);
    }

    /** An empty cell takes its first item: it moves to that item's Material / Celda vacía que recibe ítem. */
    private void assignSample(CellState state, ItemStack item) {
        state.blob.cellSample = StackUtils.getAsQuantity(item, 1);
        emptyCells.remove(state);
        insertOrdered(cellsByMaterial.computeIfAbsent(item.getType(), m -> new ArrayList<>()), state);
    }

    /** A cell gave its last unit away and forgets its item / Celda que se vacía y olvida su ítem. */
    private void clearSample(CellState state) {
        ItemStack old = state.blob.cellSample;
        state.blob.cellSample = null;
        if (old != null) {
            List<CellState> list = cellsByMaterial.get(old.getType());
            if (list != null) {
                list.remove(state);
            }
        }
        insertOrdered(emptyCells, state);
    }

    /**
     * EN: Non-greedy cells and barrels that can hold an item of these Materials, in network order;
     * every cell (greedy ones included, callers skip them) for null. {@code copy} for a caller that
     * may empty a cell while walking the list.
     *
     * ES: Celdas y barriles (no Greedy) que pueden tener un ítem de estos Material, en orden; todas
     * (Greedy incluidas, el llamante las salta) para null. {@code copy} para quien puede vaciar una
     * celda mientras recorre la lista.
     */
    private List<CellState> cellsFor(java.util.Set<Material> materials, List<CellState> states, boolean copy) {
        if (materials == null) {
            // clearSample y assignSample nunca tocan states: no hace falta copiarla.
            return states;
        }
        if (materials.size() == 1) {
            List<CellState> list = cellsByMaterial.get(materials.iterator().next());
            if (list == null) {
                return List.of();
            }
            return copy ? new ArrayList<>(list) : list;
        }
        List<CellState> merged = new ArrayList<>();
        for (Material material : materials) {
            List<CellState> list = cellsByMaterial.get(material);
            if (list != null) {
                merged.addAll(list);
            }
        }
        merged.sort(BY_ORDER);
        return merged;
    }

    @SuppressWarnings("unchecked")
    private static final java.util.Set<Material>[] SINGLE = new java.util.Set[Material.values().length];

    /** A shared one-Material hint / Una pista de un solo Material, compartida. */
    public static java.util.Set<Material> only(Material material) {
        java.util.Set<Material> set = SINGLE[material.ordinal()];
        if (set == null) {
            set = java.util.Collections.unmodifiableSet(java.util.EnumSet.of(material));
            SINGLE[material.ordinal()] = set;
        }
        return set;
    }

    private static boolean admits(java.util.Set<Material> materials, ItemStack sample) {
        return materials == null || materials.contains(sample.getType());
    }

    private List<Block> loadSfBarrels() {
        ensureLoaded();
        return cachedBarrels;
    }

    private List<CellState> load() {
        ensureLoaded();
        return cachedStates;
    }

    private List<VanillaStorage.Linked> loadContainers() {
        ensureLoaded();
        return cachedContainers;
    }

    private void sync() {
        long current = network.versionSnapshot();
        if (boundVersion == current) {
            return;
        }
        cells.clear();
        bays.clear();
        pushers.clear();
        limiters.clear();
        purgers.clear();
        synchronized (network.nodes()) {
            for (var entry : network.nodes().entrySet()) {
                DeviceType type = entry.getValue();
                if (type == DeviceType.MVN_PUSHER || type == DeviceType.MVN_PUSHER_HT) {
                    pushers.add(entry.getKey());
                } else if (type == DeviceType.MVN_LIMITER) {
                    limiters.add(entry.getKey());
                } else if (type == DeviceType.MVN_PURGER) {
                    purgers.add(entry.getKey());
                }
                if (type == DeviceType.MVN_DRAM_BAY) {
                    bays.add(entry.getKey());
                } else if (type.isCell()) {
                    cells.add(new CellRef(entry.getKey(), type.cellTier(), false, false));
                } else if (type == DeviceType.MVN_GREEDY_CELL) {
                    cells.add(new CellRef(entry.getKey(), 0, true, false));
                } else if (type == DeviceType.MVN_INFINITY_BARREL) {
                    cells.add(new CellRef(entry.getKey(), 0, false, true));
                }
            }
        }
        boundVersion = current;
        viewCache = null;
    }

    /**
     * EN: Every item memory module of the network: every cache module in every DRAM Bay, plus
     * the module of a Controller built before the DRAM Bay existed (it keeps working until it is
     * moved to a bay).
     *
     * ES: Todos los módulos de memoria de ítems de la red: cada módulo de caché de cada DRAM Bay,
     * más el módulo de un Controlador anterior al DRAM Bay (sigue funcionando hasta moverlo).
     */
    private List<VirtualCacheState> loadVirtualCachesUncached() {
        List<VirtualCacheState> caches = new ArrayList<>();
        addVirtualCache(caches, network.controllerPos(), false);
        for (long pos : bays) {
            addVirtualCache(caches, pos, true);
        }
        return caches;
    }

    private void addVirtualCache(List<VirtualCacheState> caches, long pos, boolean bay) {
        int cx = PosUtil.unpackX(pos) >> 4;
        int cz = PosUtil.unpackZ(pos) >> 4;
        if (!network.world().isChunkLoaded(cx, cz)) {
            return;
        }
        Block block = network.block(pos);
        NodeBlob blob = NodeStore.canonical(block);
        if (blob == null) {
            return;
        }
        if (!bay) {
            long cap = Settings.virtualCacheCapacity(blob.virtualCacheTier);
            if (blob.virtualCacheTier > 0 && cap > 0) {
                caches.add(new VirtualCacheState(block, blob, blob, cap));
            }
            return;
        }
        if (DeviceType.parse(blob.typeName) != DeviceType.MVN_DRAM_BAY) {
            return;
        }
        for (NodeBlob module : MemoryModules.modules(blob)) {
            DeviceType type = MemoryModules.typeOf(module);
            if (type == null || !type.isCacheModule()) {
                continue;
            }
            long cap = MemoryModules.itemCapacity(type);
            if (cap > 0) {
                caches.add(new VirtualCacheState(block, blob, module, cap));
            }
        }
    }

    private List<Block> loadSfBarrelsUncached() {
        if (!Settings.compatSlimefun() || !SlimefunBridge.isAvailable()) {
            return List.of();
        }
        List<Block> list = new ArrayList<>();
        for (long pos : network.slimefunBarrels()) {
            int cx = PosUtil.unpackX(pos) >> 4;
            int cz = PosUtil.unpackZ(pos) >> 4;
            if (!network.world().isChunkLoaded(cx, cz)) {
                continue;
            }
            // Sin isBarrel aqui: cada operacion sobre el barril ya comprueba que siga siendo uno, y
            // esta lista se rehace en cada deposito y retirada.
            list.add(network.block(pos));
        }
        return list;
    }

    private List<CellState> loadCells() {
        List<CellState> states = new ArrayList<>(cells.size());
        for (CellRef ref : cells) {
            int cx = PosUtil.unpackX(ref.pos()) >> 4;
            int cz = PosUtil.unpackZ(ref.pos()) >> 4;
            if (!network.world().isChunkLoaded(cx, cz)) {
                continue;
            }
            Block block = network.block(ref.pos());
            // canonical(), no get(): esta lista se reconstruye en cada deposito y retirada, y
            // decodificar el blob de cada celda cada vez era el coste dominante del ticker.
            NodeBlob blob = NodeStore.canonical(block);
            if (blob == null) {
                continue;
            }
            DeviceType real = DeviceType.parse(blob.typeName);
            boolean stillValid;
            long cap;
            if (ref.greedy()) {
                stillValid = real == DeviceType.MVN_GREEDY_CELL;
                cap = Settings.greedyCapacity();
            } else if (ref.barrel()) {
                stillValid = real == DeviceType.MVN_INFINITY_BARREL;
                cap = Settings.barrelCapacity();
            } else {
                stillValid = real != null && real.isCell();
                cap = Settings.cellCapacity(ref.tier());
            }
            if (!stillValid) {
                continue;
            }
            states.add(new CellState(ref.pos(), ref.greedy(), ref.barrel(), block, blob, cap, states.size()));
        }
        return states;
    }

    private void flush(List<CellState> states, List<VirtualCacheState> vCaches) {
        boolean anyDirty = false;
        for (CellState state : states) {
            if (state.dirty) {
                NodeStore.put(state.block, state.blob);
                state.dirty = false;
                anyDirty = true;
            }
        }
        for (VirtualCacheState vCache : vCaches) {
            if (vCache.dirty) {
                NodeStore.put(vCache.block, vCache.owner);
                vCache.dirty = false;
                anyDirty = true;
            }
        }
        if (anyDirty) {
            viewCache = null;
            changeStamp++;
        }
    }

    public synchronized long remainingQuota(ItemStack item) {
        List<CellState> states = load();
        return remainingQuota(item, states, loadVirtualCaches(), loadSfBarrels());
    }

    /**
     * Misma regla que la version publica, pero sobre estructuras que el llamante ya leyó. Existe para
     * que un deposito no vuelva a leer y deserializar cada celda solo para calcular su cuota.
     */
    private long remainingQuota(ItemStack item, List<CellState> states,
                                List<VirtualCacheState> vCaches, List<Block> sfBarrels) {
        if (item == null || item.getType().isAir()) {
            return Long.MAX_VALUE;
        }
        long minAllowed = Long.MAX_VALUE;
        boolean hasLimiter = false;
        sync();
        for (long pos : limiters) {
            int cx = PosUtil.unpackX(pos) >> 4;
            int cz = PosUtil.unpackZ(pos) >> 4;
            if (!network.world().isChunkLoaded(cx, cz)) {
                continue;
            }
            NodeBlob blob = NodeStore.canonical(network.block(pos));
            if (blob == null || !blob.quotaActive || blob.quotaSample == null || blob.quotaLimit < 0) {
                continue;
            }
            if (StackUtils.itemsMatch(blob.quotaSample, item)) {
                hasLimiter = true;
                if (blob.quotaLimit < minAllowed) {
                    minAllowed = blob.quotaLimit;
                }
            }
        }
        if (!hasLimiter) {
            return Long.MAX_VALUE;
        }
        long currentTotal = count(i -> StackUtils.itemsMatch(i, item), only(item.getType()), states, vCaches, sfBarrels);
        return Math.max(0, minAllowed - currentTotal);
    }

    public synchronized int deposit(ItemStack item) {
        return deposit(item, true);
    }

    /**
     * EN: What a player puts in by hand (Terminal, Crafting Grid). Quota Limiters only cap automatic
     * imports (Grabbers, Vacuums, Crafters...), never the player.
     *
     * ES: Lo que un jugador mete a mano (Terminal, Crafting Grid). Los Quota Limiters solo limitan la
     * importación automática (Grabbers, Vacuums, Crafters...), nunca al jugador.
     */
    public synchronized int depositManual(ItemStack item) {
        return deposit(item, false);
    }

    private int deposit(ItemStack item, boolean applyQuota) {
        if (item == null || item.getType().isAir() || item.getAmount() <= 0) {
            return 0;
        }
        // Una sola lectura de las celdas para toda la operacion. Antes el calculo de cuota volvia a
        // llamar a count(), que re-deserializaba cada blob, y un deposito pagaba tres lecturas por
        // celda en lugar de una.
        List<CellState> states = load();
        List<VirtualCacheState> vCaches = loadVirtualCaches();
        List<Block> sfBarrels = loadSfBarrels();

        long quotaHeadroom = applyQuota ? remainingQuota(item, states, vCaches, sfBarrels) : Long.MAX_VALUE;
        if (quotaHeadroom <= 0) {
            return item.getAmount();
        }
        long amountToDeposit = Math.min((long) item.getAmount(), quotaHeadroom);
        long rejectedByQuota = item.getAmount() - amountToDeposit;
        long remaining = amountToDeposit;

        // Un item que un Pusher de la red tiene en su whitelist ya no se guarda en Greedy Cells:
        // va a las celdas, de donde ese Pusher lo exporta.
        boolean released = releasedByPushers(item);

        // 1. Greedy cells
        for (CellState state : released ? List.<CellState>of() : greedyCells) {
            long space = state.capacity - state.blob.totalGreedyAmount();
            if (space <= 0) continue;
            boolean matchesExisting = state.blob.indexOfGreedySample(item) >= 0;
            boolean matchesFilter = (state.blob.filterMaterials != null && !state.blob.filterMaterials.isEmpty())
                    || (state.blob.filterItems != null && !state.blob.filterItems.isEmpty());
            if (matchesExisting || (matchesFilter && NetworkManager.filterPredicate(state.blob).test(item))) {
                long take = Math.min(space, remaining);
                state.blob.addGreedyItem(item, take);
                state.dirty = true;
                remaining -= take;
                if (remaining <= 0) break;
            }
        }

        // 2. Memory modules (matching existing sample)
        for (VirtualCacheState vCache : vCaches) {
            if (remaining <= 0) break;
            long space = vCache.capacity - vCache.blob.totalVirtualAmount();
            if (space > 0 && vCache.blob.indexOfVirtualSample(item) >= 0) {
                long take = Math.min(space, remaining);
                vCache.blob.addVirtualItem(item, take);
                vCache.dirty = true;
                remaining -= take;
            }
        }

        // 3. Slimefun Barrels (matching existing sample)
        if (remaining > 0 && !sfBarrels.isEmpty()) {
            for (Block barrel : sfBarrels) {
                ItemStack storedSample = SlimefunBridge.getBarrelStoredItem(barrel);
                if (storedSample != null && StackUtils.itemsMatch(storedSample, item)) {
                    ItemStack toDeposit = StackUtils.getAsQuantity(item, (int) Math.min(Integer.MAX_VALUE, remaining));
                    int unhoused = SlimefunBridge.depositBarrel(barrel, toDeposit);
                    long deposited = toDeposit.getAmount() - unhoused;
                    remaining -= deposited;
                    if (remaining <= 0) break;
                }
            }
        }

        // 4. Normal cells with same type
        boolean voidExcess = false;
        if (remaining > 0) {
            for (CellState state : cellsFor(only(item.getType()), states, false)) {
                if (state.greedy || state.blob.cellSample == null
                        || !StackUtils.itemsMatch(state.blob.cellSample, item)) {
                    continue;
                }
                // filterBlacklist es el interruptor "Void excess" de las celdas y los Infinity Barrels.
                voidExcess |= state.blob.filterBlacklist;
                remaining = pour(state, item, remaining);
                if (remaining <= 0) break;
            }
        }
        // Una celda o barril de este ítem con "Void excess" activo destruye lo que no cabe en vez de
        // dejar que ocupe celdas vacías.
        if (voidExcess) {
            remaining = 0;
        }

        // 5. Memory modules (empty / new item space)
        for (VirtualCacheState vCache : vCaches) {
            if (remaining <= 0) break;
            long space = vCache.capacity - vCache.blob.totalVirtualAmount();
            if (space > 0) {
                long take = Math.min(space, remaining);
                vCache.blob.addVirtualItem(item, take);
                vCache.dirty = true;
                remaining -= take;
            }
        }

        // 6. Empty Slimefun Barrels
        if (remaining > 0 && !sfBarrels.isEmpty()) {
            for (Block barrel : sfBarrels) {
                if (SlimefunBridge.getBarrelStoredAmount(barrel) == 0) {
                    ItemStack toDeposit = StackUtils.getAsQuantity(item, (int) Math.min(Integer.MAX_VALUE, remaining));
                    int unhoused = SlimefunBridge.depositBarrel(barrel, toDeposit);
                    long deposited = toDeposit.getAmount() - unhoused;
                    remaining -= deposited;
                    if (remaining <= 0) break;
                }
            }
        }

        // 7. Empty normal cells
        if (remaining > 0) {
            // assignSample saca la celda de emptyCells, asi que el indice no avanza al usarla.
            for (int i = 0; i < emptyCells.size() && remaining > 0; ) {
                CellState state = emptyCells.get(i);
                if (state.greedy || state.blob.cellSample != null) {
                    i++;
                    continue;
                }
                assignSample(state, item);
                remaining = pour(state, item, remaining);
            }
        }

        // 8. Open Greedy cells (fallback when greedy cell has no filter configured: acts as shared general storage)
        if (remaining > 0 && !released) {
            for (CellState state : greedyCells) {
                boolean hasFilter = (state.blob.filterMaterials != null && !state.blob.filterMaterials.isEmpty())
                        || (state.blob.filterItems != null && !state.blob.filterItems.isEmpty());
                if (hasFilter) continue; // Filtered greedy cells were handled in step 1
                long space = state.capacity - state.blob.totalGreedyAmount();
                if (space <= 0) continue;
                long take = Math.min(space, remaining);
                state.blob.addGreedyItem(item, take);
                state.dirty = true;
                remaining -= take;
                if (remaining <= 0) break;
            }
        }

        // 9. Vanilla containers linked by a Container Connector: last, only what the network's own
        // storage could not take. Sobre stacks del mismo item primero, luego ranuras vacias.
        if (remaining > 0) {
            remaining = VanillaStorage.deposit(loadContainers(), item, remaining);
        }

        flush(states, vCaches);
        int left = (int) (remaining + rejectedByQuota);
        if (left < item.getAmount()) {
            // Los barriles de Slimefun no pasan por flush: el sello tambien cubre lo que entro en ellos.
            changeStamp++;
            viewCache = null;
        }
        return left;
    }

    /**
     * EN: Units of {@code sample} a Greedy Cell must keep: 1 when the item is defined in its filter
     * (whitelist, or not listed in a blacklist), 0 otherwise. That last unit is the Greedy's internal
     * marker for "this item stays out of the cells"; only a release by a Pusher moves it out.
     *
     * ES: Unidades de {@code sample} que una Greedy Cell debe conservar: 1 si el ítem está definido en
     * su filtro, 0 si no. Esa última unidad es la marca interna de la Greedy de "este ítem no va a las
     * celdas"; solo la liberación por un Pusher la saca.
     */
    public static long greedyReserve(NodeBlob greedy, ItemStack sample) {
        boolean hasFilter = (greedy.filterMaterials != null && !greedy.filterMaterials.isEmpty())
                || (greedy.filterItems != null && !greedy.filterItems.isEmpty());
        return hasFilter && NetworkManager.filterPredicate(greedy).test(sample) ? 1 : 0;
    }

    /**
     * EN: True when a Pusher of this network has {@code item} in its whitelist. Greedy Cells then
     * release that item completely to the other storages and stop taking it, so the Pusher exports
     * it from there. Blacklist Pushers never release anything.
     *
     * ES: True si un Pusher de esta red tiene {@code item} en su whitelist. Las Greedy Cells sueltan
     * entonces todo ese ítem al resto del almacenamiento y dejan de tomarlo, así el Pusher lo exporta
     * desde allí. Los Pushers en blacklist nunca liberan nada.
     */
    public synchronized boolean releasedByPushers(ItemStack item) {
        if (item == null || item.getType().isAir()) {
            return false;
        }
        ensureReleases();
        // Casi ningun deposito es de un item que algun Pusher tenga en su whitelist: el Material
        // descarta sin mirar ningun filtro.
        if (!releaseAnyMaterial && !releaseMaterials.contains(item.getType())) {
            return false;
        }
        for (Predicate<ItemStack> release : releases) {
            if (release.test(item)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Whitelists de los Pushers cargados, leidas una vez por tick mientras no cambien ni la
     * topologia ni ningun nodo (un menu o la llave escriben una copia nueva). Antes cada deposito
     * recorria todos los Pushers de la red y leia el blob de cada uno.
     */
    private final List<Predicate<ItemStack>> releases = new ArrayList<>();
    private final java.util.EnumSet<Material> releaseMaterials = java.util.EnumSet.noneOf(Material.class);
    private boolean releaseAnyMaterial;
    private long releaseVersion = -1;
    private long releaseEpoch = -1;
    private int releaseTick = NO_TICK;

    private void ensureReleases() {
        sync();
        int tick = currentTick();
        long epoch = NodeStore.liveEpoch();
        if (tick != NO_TICK && releaseTick == tick && releaseEpoch == epoch && releaseVersion == boundVersion) {
            return;
        }
        releases.clear();
        releaseMaterials.clear();
        releaseAnyMaterial = false;
        for (long pos : pushers) {
            int cx = PosUtil.unpackX(pos) >> 4;
            int cz = PosUtil.unpackZ(pos) >> 4;
            if (!network.world().isChunkLoaded(cx, cz)) {
                continue;
            }
            NodeBlob blob = NodeStore.canonical(network.block(pos));
            if (blob == null || blob.filterBlacklist) {
                continue;
            }
            boolean hasFilter = (blob.filterMaterials != null && !blob.filterMaterials.isEmpty())
                    || (blob.filterItems != null && !blob.filterItems.isEmpty());
            if (!hasFilter) {
                continue;
            }
            releases.add(NetworkManager.filterPredicate(blob));
            java.util.Set<Material> materials = NetworkManager.filterMaterials(blob);
            if (materials == null) {
                releaseAnyMaterial = true;
            } else {
                releaseMaterials.addAll(materials);
            }
        }
        releaseTick = tick;
        releaseEpoch = epoch;
        releaseVersion = boundVersion;
    }

    private static long pour(CellState state, ItemStack item, long remaining) {
        long space = state.capacity - state.blob.cellAmount;
        if (space <= 0) {
            return remaining;
        }
        long take = Math.min(space, remaining);
        state.blob.cellAmount += take;
        state.dirty = true;
        return remaining - take;
    }

    public synchronized int depositAll(List<ItemStack> items) {
        int leftover = 0;
        for (ItemStack item : items) {
            leftover += deposit(item);
        }
        return leftover;
    }

    public synchronized ItemStack withdraw(Predicate<ItemStack> matcher, int want) {
        return withdraw(matcher, want, -1L, true);
    }

    /**
     * EN: {@link #withdraw(Predicate, int, long, boolean)} for a matcher that only accepts items of
     * {@code materials} (null: any). Only the cells of those Materials are looked at.
     * ES: Igual, para un matcher que solo acepta ítems de {@code materials} (null: cualquiera). Solo
     * se miran las celdas de esos Material.
     */
    public synchronized ItemStack withdraw(Predicate<ItemStack> matcher, java.util.Set<Material> materials,
                                           int want, long excludePos, boolean includeGreedy) {
        return withdrawIndexed(matcher, materials, want, excludePos, includeGreedy);
    }

    /** Units matching {@code matcher}, an item of {@code materials} (null: any) / Unidades que casan. */
    public synchronized long count(Predicate<ItemStack> matcher, java.util.Set<Material> materials) {
        List<CellState> states = load();
        return count(matcher, materials, states, loadVirtualCaches(), loadSfBarrels());
    }

    /** Units equal to {@code sample} (lore compared when {@code checkLore}) / Unidades iguales a la muestra. */
    public synchronized long countOf(ItemStack sample, boolean checkLore) {
        if (sample == null || sample.getType().isAir()) {
            return 0;
        }
        return count(item -> StackUtils.itemsMatch(item, sample, checkLore), only(sample.getType()));
    }

    public synchronized ItemStack withdraw(Predicate<ItemStack> matcher, int want, long excludePos) {
        return withdraw(matcher, want, excludePos, true);
    }

    public synchronized ItemStack peek(Predicate<ItemStack> matcher, long excludePos, boolean includeGreedy) {
        return peek(matcher, null, excludePos, includeGreedy);
    }

    public synchronized ItemStack peek(Predicate<ItemStack> matcher, java.util.Set<Material> materials,
                                       long excludePos, boolean includeGreedy) {
        List<CellState> states = load();
        List<VirtualCacheState> vCaches = loadVirtualCaches();
        List<Block> sfBarrels = loadSfBarrels();

        // Pass 0: Memory modules (DRAM Bays and a legacy Controller cache)
        for (VirtualCacheState vCache : vCaches) {
            if (vCache.blob.virtualSamples == null) {
                continue;
            }
            for (int i = 0; i < vCache.blob.virtualSamples.size(); i++) {
                ItemStack sample = vCache.blob.virtualSamples.get(i);
                Long amount = vCache.blob.virtualAmounts.get(i);
                if (sample != null && amount != null && amount > 0 && matcher.test(sample)) {
                    return StackUtils.getAsQuantity(sample, 1);
                }
            }
        }

        // Pass 1: Quantum Cells & Infinity Barrels
        for (CellState state : cellsFor(materials, states, false)) {
            if (state.greedy || state.pos == excludePos || blobEmpty(state.blob) || !matcher.test(state.blob.cellSample)) {
                continue;
            }
            if (state.blob.cellAmount > 0) {
                return StackUtils.getAsQuantity(state.blob.cellSample, 1);
            }
        }

        // Pass 2: Slimefun Barrels
        if (!sfBarrels.isEmpty()) {
            for (Block barrel : sfBarrels) {
                ItemStack sample = SlimefunBridge.getBarrelStoredItem(barrel);
                if (sample != null && matcher.test(sample)) {
                    return StackUtils.getAsQuantity(sample, 1);
                }
            }
        }

        // Pass 3: Greedy cells (output buffer sink)
        if (includeGreedy) {
            for (CellState state : greedyCells) {
                if (state.pos == excludePos || state.blob.greedySamples == null || state.blob.greedyAmounts == null) {
                    continue;
                }
                for (int i = 0; i < state.blob.greedySamples.size(); i++) {
                    ItemStack sample = state.blob.greedySamples.get(i);
                    Long amount = state.blob.greedyAmounts.get(i);
                    if (sample != null && amount != null && admits(materials, sample)
                            && amount > greedyReserve(state.blob, sample) && matcher.test(sample)) {
                        return StackUtils.getAsQuantity(sample, 1);
                    }
                }
            }
        }

        // Pass 4: Linked vanilla containers
        return VanillaStorage.peek(loadContainers(), matcher, materials);
    }

    public synchronized ItemStack withdraw(Predicate<ItemStack> matcher, int want, long excludePos, boolean includeGreedy) {
        return withdrawIndexed(matcher, null, want, excludePos, includeGreedy);
    }

    private ItemStack withdrawIndexed(Predicate<ItemStack> matcher, java.util.Set<Material> materials,
                                      int want, long excludePos, boolean includeGreedy) {
        if (want <= 0) {
            return null;
        }
        List<CellState> states = load();
        List<VirtualCacheState> vCaches = loadVirtualCaches();
        List<Block> sfBarrels = loadSfBarrels();
        ItemStack result = null;
        long got = 0;

        // Pass 0: Memory modules (DRAM Bays and a legacy Controller cache)
        for (VirtualCacheState vCache : vCaches) {
            if (got >= want || vCache.blob.virtualSamples == null) {
                continue;
            }
            for (int i = 0; i < vCache.blob.virtualSamples.size(); i++) {
                ItemStack sample = vCache.blob.virtualSamples.get(i);
                Long amount = vCache.blob.virtualAmounts.get(i);
                if (sample == null || amount == null || amount <= 0 || !matcher.test(sample)) {
                    continue;
                }
                if (result == null) {
                    result = StackUtils.getAsQuantity(sample, 0);
                } else if (!StackUtils.itemsMatch(result, sample)) {
                    continue;
                }
                long take = Math.min(want - got, amount);
                long removed = vCache.blob.removeVirtualItem(i, take);
                got += removed;
                vCache.dirty = true;
                if (removed >= amount) {
                    i--;
                }
                if (got >= want) break;
            }
        }

        // Pass 1: Quantum Cells & Infinity Barrels
        if (got < want) {
            // Copia: clearSample saca de la lista de su Material la celda que se vacia.
            for (CellState state : cellsFor(materials, states, true)) {
                if (state.greedy || state.pos == excludePos || blobEmpty(state.blob) || !matcher.test(state.blob.cellSample)) {
                    continue;
                }
                if (result == null) {
                    result = StackUtils.getAsQuantity(state.blob.cellSample, 0);
                } else if (!StackUtils.itemsMatch(result, state.blob.cellSample)) {
                    continue;
                }
                long take = Math.min(want - got, state.blob.cellAmount);
                state.blob.cellAmount -= take;
                got += take;
                if (state.blob.cellAmount <= 0) {
                    state.blob.cellAmount = 0;
                    if (!state.barrel && !state.blob.cellLocked) {
                        clearSample(state);
                    }
                }
                state.dirty = true;
                if (got >= want) break;
            }
        }

        // Pass 2: Slimefun Barrels
        if (got < want && !sfBarrels.isEmpty()) {
            for (Block barrel : sfBarrels) {
                ItemStack sample = SlimefunBridge.getBarrelStoredItem(barrel);
                if (sample == null || !matcher.test(sample)) continue;
                if (result == null) {
                    result = StackUtils.getAsQuantity(sample, 0);
                } else if (!StackUtils.itemsMatch(result, sample)) {
                    continue;
                }
                ItemStack extracted = SlimefunBridge.withdrawBarrel(barrel, matcher, (int) Math.min(Integer.MAX_VALUE, want - got));
                if (extracted != null) {
                    got += extracted.getAmount();
                }
                if (got >= want) break;
            }
        }

        // Pass 3: Greedy cells (output buffer sink)
        if (includeGreedy && got < want) {
            for (CellState state : greedyCells) {
                if (state.pos == excludePos || state.blob.greedySamples == null || state.blob.greedyAmounts == null) {
                    continue;
                }
                for (int i = 0; i < state.blob.greedySamples.size(); i++) {
                    ItemStack sample = state.blob.greedySamples.get(i);
                    Long amount = state.blob.greedyAmounts.get(i);
                    if (sample == null || amount == null || amount <= 0 || !admits(materials, sample)
                            || !matcher.test(sample)) {
                        continue;
                    }
                    if (result != null && !StackUtils.itemsMatch(result, sample)) {
                        continue;
                    }
                    // Un item definido en el filtro de la Greedy Cell deja siempre 1 dentro: es el
                    // filtro interno que lo mantiene fuera de las celdas.
                    long take = Math.min(want - got, amount - greedyReserve(state.blob, sample));
                    if (take <= 0) {
                        continue;
                    }
                    if (result == null) {
                        result = StackUtils.getAsQuantity(sample, 0);
                    }
                    long removed = state.blob.removeGreedyItem(i, take);
                    got += removed;
                    state.dirty = true;
                    if (removed >= amount) {
                        i--;
                    }
                    if (got >= want) break;
                }
                if (got >= want) break;
            }
        }

        // Pass 4: Linked vanilla containers. Only stacks similar to what the other passes took: a
        // shulker box or a tool comes out exactly as it was stored.
        if (got < want) {
            ItemStack taken = VanillaStorage.withdraw(loadContainers(), matcher, materials, result, (int) (want - got));
            if (taken != null) {
                if (result == null) {
                    result = taken;
                }
                got += taken.getAmount();
            }
        }

        flush(states, vCaches);
        if (result == null || got <= 0) {
            return null;
        }
        changeStamp++;
        viewCache = null;
        result.setAmount((int) got);
        return result;
    }

    private static boolean blobEmpty(NodeBlob blob) {
        return blob.cellSample == null || blob.cellAmount <= 0;
    }

    public synchronized long count(Predicate<ItemStack> matcher) {
        return count(matcher, null);
    }

    private long count(Predicate<ItemStack> matcher, java.util.Set<Material> materials, List<CellState> states,
                       List<VirtualCacheState> vCaches, List<Block> sfBarrels) {
        long total = 0;
        for (VirtualCacheState vCache : vCaches) {
            if (vCache.blob.virtualSamples == null) {
                continue;
            }
            for (int i = 0; i < vCache.blob.virtualSamples.size(); i++) {
                ItemStack sample = vCache.blob.virtualSamples.get(i);
                Long amt = vCache.blob.virtualAmounts.get(i);
                if (sample != null && amt != null && amt > 0 && matcher.test(sample)) {
                    total += amt;
                }
            }
        }
        for (CellState state : greedyCells) {
            if (state.blob.greedySamples != null && state.blob.greedyAmounts != null) {
                for (int i = 0; i < state.blob.greedySamples.size(); i++) {
                    ItemStack sample = state.blob.greedySamples.get(i);
                    Long amount = state.blob.greedyAmounts.get(i);
                    if (sample != null && amount != null && amount > 0 && matcher.test(sample)) {
                        total += amount;
                    }
                }
            }
        }
        for (CellState state : cellsFor(materials, states, false)) {
            if (!state.greedy && !blobEmpty(state.blob) && matcher.test(state.blob.cellSample)) {
                total += state.blob.cellAmount;
            }
        }
        for (Block barrel : sfBarrels) {
            ItemStack sample = SlimefunBridge.getBarrelStoredItem(barrel);
            if (sample != null && matcher.test(sample)) {
                total += SlimefunBridge.getBarrelStoredAmount(barrel);
            }
        }
        return total + VanillaStorage.count(loadContainers(), matcher, materials);
    }

    public synchronized List<View> view() {
        long now = System.currentTimeMillis();
        if (viewCache != null && now - viewCacheAt < VIEW_CACHE_MS) {
            return new ArrayList<>(viewCache);
        }
        Map<Material, List<View>> buckets = new EnumMap<>(Material.class);

        // Memory modules
        List<CellState> cellStates = load();
        for (VirtualCacheState vCache : loadVirtualCaches()) {
            if (vCache.blob.virtualSamples == null) {
                continue;
            }
            for (int i = 0; i < vCache.blob.virtualSamples.size(); i++) {
                ItemStack sample = vCache.blob.virtualSamples.get(i);
                Long amt = vCache.blob.virtualAmounts.get(i);
                if (sample != null && amt != null && amt > 0) {
                    addToBuckets(buckets, sample, amt);
                }
            }
        }

        // Cells
        for (CellState state : cellStates) {
            if (state.greedy) {
                if (state.blob.greedySamples != null && state.blob.greedyAmounts != null) {
                    for (int i = 0; i < state.blob.greedySamples.size(); i++) {
                        ItemStack sample = state.blob.greedySamples.get(i);
                        Long amount = state.blob.greedyAmounts.get(i);
                        if (sample == null || amount == null || amount <= 0) {
                            continue;
                        }
                        addToBuckets(buckets, sample, amount);
                    }
                }
            } else {
                if (blobEmpty(state.blob)) {
                    continue;
                }
                addToBuckets(buckets, state.blob.cellSample, state.blob.cellAmount);
            }
        }

        // Slimefun Barrels
        for (Block barrel : loadSfBarrels()) {
            ItemStack sample = SlimefunBridge.getBarrelStoredItem(barrel);
            long amt = SlimefunBridge.getBarrelStoredAmount(barrel);
            if (sample != null && amt > 0) {
                addToBuckets(buckets, sample, amt);
            }
        }

        // Linked vanilla containers
        for (VanillaStorage.Linked container : loadContainers()) {
            if (!container.valid()) {
                continue;
            }
            for (ItemStack it : container.inventory.getStorageContents()) {
                if (it != null && !it.getType().isAir()) {
                    addToBuckets(buckets, it, it.getAmount());
                }
            }
        }

        List<View> merged = new ArrayList<>();
        for (List<View> bucket : buckets.values()) {
            merged.addAll(bucket);
        }
        viewCache = List.copyOf(merged);
        viewCacheAt = now;
        return new ArrayList<>(viewCache);
    }


    public synchronized long getGreedyStoredAmount(ItemStack item) {
        if (item == null) {
            return 0;
        }
        long total = 0;
        load();
        for (CellState state : greedyCells) {
            if (state.blob.greedySamples != null && state.blob.greedyAmounts != null) {
                for (int i = 0; i < state.blob.greedySamples.size(); i++) {
                    ItemStack sample = state.blob.greedySamples.get(i);
                    Long amt = state.blob.greedyAmounts.get(i);
                    if (sample != null && amt != null && amt > 0 && StackUtils.itemsMatch(sample, item)) {
                        total += amt;
                    }
                }
            }
        }
        return total;
    }

    /**
     * EN: Where the units of one item are kept, by kind of storage. The parts add up to the
     * Terminal's total: nothing is counted twice.
     * ES: Dónde están las unidades de un ítem, por tipo de almacenamiento. Las partes suman el total
     * del Terminal: nada se cuenta dos veces.
     */
    public record Breakdown(long memory, long cells, long barrels, long greedy, long slimefunBarrels,
                            long containers) {
        public long total() {
            return memory + cells + barrels + greedy + slimefunBarrels + containers;
        }
    }

    /** One pass over every storage of the network for {@code item}. */
    public synchronized Breakdown breakdown(ItemStack item) {
        if (item == null) {
            return new Breakdown(0, 0, 0, 0, 0, 0);
        }
        List<CellState> states = load();
        long memory = 0;
        for (VirtualCacheState vCache : loadVirtualCaches()) {
            if (vCache.blob.virtualSamples == null) {
                continue;
            }
            for (int i = 0; i < vCache.blob.virtualSamples.size(); i++) {
                ItemStack sample = vCache.blob.virtualSamples.get(i);
                Long amt = vCache.blob.virtualAmounts.get(i);
                if (sample != null && amt != null && amt > 0 && StackUtils.itemsMatch(sample, item)) {
                    memory += amt;
                }
            }
        }
        long cellTotal = 0;
        long barrelTotal = 0;
        long greedyTotal = 0;
        for (CellState state : greedyCells) {
            if (state.blob.greedySamples == null || state.blob.greedyAmounts == null) {
                continue;
            }
            for (int i = 0; i < state.blob.greedySamples.size(); i++) {
                ItemStack sample = state.blob.greedySamples.get(i);
                Long amt = state.blob.greedyAmounts.get(i);
                if (sample != null && amt != null && amt > 0 && StackUtils.itemsMatch(sample, item)) {
                    greedyTotal += amt;
                }
            }
        }
        for (CellState state : cellsFor(only(item.getType()), states, false)) {
            if (!state.greedy && !blobEmpty(state.blob) && StackUtils.itemsMatch(state.blob.cellSample, item)) {
                if (state.barrel) {
                    barrelTotal += state.blob.cellAmount;
                } else {
                    cellTotal += state.blob.cellAmount;
                }
            }
        }
        long sf = 0;
        for (Block barrel : loadSfBarrels()) {
            ItemStack sample = SlimefunBridge.getBarrelStoredItem(barrel);
            if (sample != null && StackUtils.itemsMatch(sample, item)) {
                sf += SlimefunBridge.getBarrelStoredAmount(barrel);
            }
        }
        long containers = VanillaStorage.count(loadContainers(), i -> StackUtils.itemsMatch(i, item), only(item.getType()));
        return new Breakdown(memory, cellTotal, barrelTotal, greedyTotal, sf, containers);
    }

    /** Units of {@code item} held by memory modules (DRAM Bays), for the Terminal's lore. */
    public synchronized long getMemoryStoredAmount(ItemStack item) {
        if (item == null) {
            return 0;
        }
        load();
        long total = 0;
        for (VirtualCacheState vCache : loadVirtualCaches()) {
            if (vCache.blob.virtualSamples == null) {
                continue;
            }
            for (int i = 0; i < vCache.blob.virtualSamples.size(); i++) {
                ItemStack sample = vCache.blob.virtualSamples.get(i);
                Long amt = vCache.blob.virtualAmounts.get(i);
                if (sample != null && amt != null && amt > 0 && StackUtils.itemsMatch(sample, item)) {
                    total += amt;
                }
            }
        }
        return total;
    }

    public synchronized boolean isItemPurged(ItemStack item) {
        if (item == null || item.getType().isAir()) {
            return false;
        }
        sync();
        for (long pos : purgers) {
            int cx = PosUtil.unpackX(pos) >> 4;
            int cz = PosUtil.unpackZ(pos) >> 4;
            if (!network.world().isChunkLoaded(cx, cz)) {
                continue;
            }
            NodeBlob blob = NodeStore.canonical(network.block(pos));
            if (blob == null) {
                continue;
            }
            boolean hasItems = blob.filterItems != null && !blob.filterItems.isEmpty();
            boolean hasMats = blob.filterMaterials != null && !blob.filterMaterials.isEmpty();
            if (!hasItems && !hasMats) {
                continue;
            }
            Predicate<ItemStack> pred = NetworkManager.filterPredicate(blob);
            if (pred.test(item)) {
                return true;
            }
        }
        return false;
    }

    public synchronized List<View> getPurgedItemsView() {
        Map<Material, List<View>> buckets = new EnumMap<>(Material.class);
        List<View> allStored = view();

        for (View v : allStored) {
            if (isItemPurged(v.sample())) {
                addToBuckets(buckets, v.sample(), v.amount());
            }
        }

        synchronized (network.nodes()) {
            for (var entry : network.nodes().entrySet()) {
                if (entry.getValue() == DeviceType.MVN_PURGER) {
                    long pos = entry.getKey();
                    int cx = PosUtil.unpackX(pos) >> 4;
                    int cz = PosUtil.unpackZ(pos) >> 4;
                    if (!network.world().isChunkLoaded(cx, cz)) {
                        continue;
                    }
                    Block b = network.block(pos);
                    NodeBlob blob = NodeStore.canonical(b);
                    if (blob == null) {
                        continue;
                    }
                    if (!blob.filterBlacklist) {
                        boolean hasItems = blob.filterItems != null && !blob.filterItems.isEmpty();
                        if (hasItems) {
                            for (ItemStack sample : blob.filterItems) {
                                if (sample != null && !sample.getType().isAir()) {
                                    addToBuckets(buckets, sample, 0);
                                }
                            }
                        } else if (blob.filterMaterials != null) {
                            for (String matName : blob.filterMaterials) {
                                Material mat = Material.matchMaterial(matName);
                                if (mat != null && !mat.isAir() && mat.isItem()) {
                                    addToBuckets(buckets, new ItemStack(mat), 0);
                                }
                            }
                        }
                    }
                }
            }
        }
        List<View> merged = new ArrayList<>();
        for (List<View> bucket : buckets.values()) {
            merged.addAll(bucket);
        }
        return merged;
    }

    public int countActivePurgers() {
        int count = 0;
        synchronized (network.nodes()) {
            for (var entry : network.nodes().entrySet()) {
                if (entry.getValue() == DeviceType.MVN_PURGER) {
                    count++;
                }
            }
        }
        return count;
    }

    public int countActiveGreedyCells() {
        int count = 0;
        synchronized (network.nodes()) {
            for (var entry : network.nodes().entrySet()) {
                if (entry.getValue() == DeviceType.MVN_GREEDY_CELL) {
                    count++;
                }
            }
        }
        return count;
    }

    public synchronized boolean isEmpty() {
        return view().isEmpty();
    }

    private static void addToBuckets(Map<Material, List<View>> buckets, ItemStack sample, long amount) {
        List<View> bucket = buckets.computeIfAbsent(sample.getType(), k -> new ArrayList<>());
        for (int i = 0; i < bucket.size(); i++) {
            View v = bucket.get(i);
            if (StackUtils.itemsMatch(v.sample, sample)) {
                bucket.set(i, new View(v.sample, v.amount + amount));
                return;
            }
        }
        bucket.add(new View(StackUtils.getAsQuantity(sample, 1), amount));
    }
}
