package com.chagui68.multiversenets.net;

import com.chagui68.multiversenets.MultiverseNets;
import com.chagui68.multiversenets.compat.ProtectionBridge;
import com.chagui68.multiversenets.compat.SlimefunBridge;
import com.chagui68.multiversenets.craft.Blueprints;
import com.chagui68.multiversenets.craft.CraftingSupport;
import com.chagui68.multiversenets.craft.RecipeData;
import com.chagui68.multiversenets.item.DeviceType;
import com.chagui68.multiversenets.persist.NodeBlob;
import com.chagui68.multiversenets.persist.NodeStore;
import com.chagui68.multiversenets.util.PosUtil;
import com.chagui68.multiversenets.util.Settings;
import com.chagui68.multiversenets.util.StackUtils;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Item;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitTask;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Predicate;

/**
 * [EN] Network Ticking & Processing Loop
 * Central heartbeat running every 5 ticks. Dispatches scheduled tasks based on independent config timers:
 * transfer operations (grabbers/pushers), vacuum pickups, auto-crafting, and topology rescans.
 * - Anti-loss guarantee: Items that cannot be deposited return to source, or drop naturally if full.
 * - Safe purger: Purger nodes without configured filters never discard items.
 * - Chunk safety: Nodes in unloaded chunks are never touched or synchronously loaded.
 *
 * [ES] Bucle de Procesamiento y Ticking de Red
 * Corazón central de todas las redes ejecutado cada 5 ticks. Distribuye el trabajo por temporizadores configurables:
 * transferencias (grabbers/pushers), recolección por vacuum, autocrafteo y reescaneo de topología.
 */
public class NetworkTicker {

    private static final BlockFace[] FACES = {
            BlockFace.NORTH, BlockFace.SOUTH, BlockFace.EAST, BlockFace.WEST, BlockFace.UP, BlockFace.DOWN};

    private final MultiverseNets plugin;
    private final NetworkManager manager;
    private BukkitTask task;

    // Adaptive backoff: counts consecutive empty/idle cycles per node to skip redundant container lookups
    private final it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap backoffCycles =
            new it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap();

    /**
     * Ciclos ociosos a partir de los cuales un nodo solo lo intenta uno de cada {@link #LONG_IDLE_PERIOD}
     * (antes: uno de cada {@link #IDLE_PERIOD}). El contador da la vuelta a este valor, asi nunca
     * crece sin limite ni pierde el ritmo.
     */
    private static final int LONG_IDLE = 30;
    private static final int IDLE_PERIOD = 3;
    private static final int LONG_IDLE_PERIOD = 6;

    /**
     * EN: True when an idle node sits this cycle out. A node that moved nothing tries every third
     * cycle; after {@link #LONG_IDLE} idle cycles, every sixth. The counter used to stop at 30, where
     * {@code 30 % 3 == 0}: from then on a long-idle Grabber or Pusher (an empty chest, a full machine)
     * looked at its containers every cycle again, which is the case the backoff exists for.
     *
     * ES: True si un nodo ocioso se salta este ciclo. Uno que no movió nada lo intenta cada tres
     * ciclos; tras {@link #LONG_IDLE} ciclos ociosos, cada seis. El contador se quedaba en 30, donde
     * {@code 30 % 3 == 0}: desde ahí un Grabber o Pusher ocioso miraba sus contenedores en cada ciclo.
     */
    private boolean sitsOut(long pos) {
        int idle = backoffCycles.get(pos);
        if (idle <= 0) {
            return false;
        }
        int period = idle < LONG_IDLE ? IDLE_PERIOD : LONG_IDLE_PERIOD;
        if (idle % period == 0) {
            return false;
        }
        backoffCycles.put(pos, nextIdle(idle));
        return true;
    }

    /** An attempt that moved nothing / Un intento que no movió nada. */
    private void wasIdle(long pos) {
        backoffCycles.put(pos, nextIdle(backoffCycles.get(pos)));
    }

    private static int nextIdle(int idle) {
        int next = idle + 1;
        // 2 * LONG_IDLE es multiplo de LONG_IDLE_PERIOD: volver a LONG_IDLE conserva el ritmo.
        return next >= 2 * LONG_IDLE ? LONG_IDLE : next;
    }

    /**
     * Purgers que no encontraron nada que borrar, con el estado del almacen en ese momento. Mientras
     * no cambie nada (ni un deposito, ni una retirada, ni un menu, ni la topologia) el purger no
     * vuelve a recorrer todo el almacen. Cada {@link #PURGE_RECHECK_CYCLES} ciclos mira igual: los
     * barriles de Slimefun cambian sin pasar por la red.
     */
    private record IdleStamp(NetworkStorage storage, long change, long epoch, long at) {
    }

    private static final int PURGE_RECHECK_CYCLES = 20;
    private final it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap<IdleStamp> idlePurgers =
            new it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap<>();

    /** Ticks between sweeps of per-node state left by removed nodes / Barrido de estado huérfano. */
    private static final int PRUNE_TICKS = 6000;
    private int pruneIn = PRUNE_TICKS;

    // Cada familia cuenta sus ticks restantes; al llegar a 0 se ejecuta y se rearma.
    private int transferIn;
    private int vacuumIn;
    private int craftIn;
    private int hologramIn;

    /** Ticks advanced by this ticker; scans are stamped with it / Ticks que lleva el ticker. */
    private static long clock;

    /** Ticker time for {@link Network#scan()} stamps / Hora del ticker para sellar escaneos. */
    static long clock() {
        return clock;
    }

    public NetworkTicker(MultiverseNets plugin, NetworkManager manager) {
        this.plugin = plugin;
        this.manager = manager;
    }

    public void start() {
        task = plugin.getServer().getScheduler().runTaskTimer(plugin, this::run, 20L, 5L);
    }

    public void stop() {
        if (task != null) {
            task.cancel();
        }
    }

    public void tick() {
        run();
    }

    private void run() {
        clock += 5;
        transferIn -= 5;
        vacuumIn -= 5;
        craftIn -= 5;
        hologramIn -= 5;
        List<Network> networks = manager.all();
        // Orden estable: decide que red trabaja un nodo compartido (ver assignSharedNodes).
        networks.sort(java.util.Comparator
                .comparing((Network n) -> n.world().getUID())
                .thenComparingLong(Network::controllerPos));
        // Antes cada red se reescaneaba entera (BFS + proteccion + Slimefun por vecino) cada
        // scan-interval-ticks aunque nada hubiera cambiado. Ahora: una red sucia (se coloco o rompio
        // algo suyo) se escanea ya; una "quiza cambiada" (cargo un chunk, se puso un bloque ajeno al
        // lado) espera al menos scan-interval-ticks; y el resto solo cada full-rescan-ticks, que
        // cubre lo que ningun evento avisa (reclamos de tierra, bloques de otros plugins).
        int staleGap = Settings.scanIntervalTicks();
        int fullGap = Settings.fullRescanTicks();
        for (Network net : networks) {
            long since = clock - net.lastScanClock();
            if (net.isDirty()
                    || (net.isStale() && since >= staleGap)
                    || since >= fullGap + net.rescanJitter(fullGap)) {
                net.scan();
            }
        }
        boolean operating = transferIn <= 0 || vacuumIn <= 0 || craftIn <= 0;
        if (operating) {
            assignSharedNodes(networks);
        }
        for (Network net : networks) {
            if (transferIn <= 0) {
                doTransfers(net);
            }
            if (vacuumIn <= 0) {
                doVacuum(net);
            }
            if (craftIn <= 0) {
                doCrafting(net);
            }
            // Cosmetico: una vez por segundo basta; cada 5 ticks rehacia la vista del almacenamiento
            // y reenviaba el texto a todos los jugadores cercanos.
            if (hologramIn <= 0) {
                updateHologramSafely(net);
            }
        }
        if (hologramIn <= 0) {
            hologramIn = 20;
        }
        pruneIn -= 5;
        if (pruneIn <= 0) {
            pruneIn = PRUNE_TICKS;
            pruneRemovedNodes(networks);
        }
        if (transferIn <= 0) {
            transferIn = Settings.transferIntervalTicks();
        }
        if (vacuumIn <= 0) {
            vacuumIn = Settings.vacuumIntervalTicks();
        }
        if (craftIn <= 0) {
            craftIn = Settings.craftIntervalTicks();
        }
    }

    /**
     * EN: Drops the backoff, rotation and purge state of positions that no network holds any more.
     * These maps only ever gained entries, one per device that was ever placed.
     *
     * ES: Quita el estado de backoff, rotación y purga de posiciones que ya no son de ninguna red.
     * Estos mapas solo crecían, una entrada por cada dispositivo colocado alguna vez.
     */
    private void pruneRemovedNodes(List<Network> networks) {
        java.util.function.LongPredicate gone = pos -> {
            for (Network net : networks) {
                if (net.contains(pos)) {
                    return false;
                }
            }
            return true;
        };
        for (var it = backoffCycles.keySet().iterator(); it.hasNext(); ) {
            if (gone.test(it.nextLong())) {
                it.remove();
            }
        }
        for (var it = idlePurgers.keySet().iterator(); it.hasNext(); ) {
            if (gone.test(it.nextLong())) {
                it.remove();
            }
        }
        pushRotation.keySet().removeIf(pos -> gone.test(pos));
    }

    private boolean hologramFailureLogged;

    /**
     * EN: The hologram is cosmetic. An exception while spawning or updating it (an entity removed by
     * another plugin, an unsupported server) used to abort the whole cycle, so every network after
     * this one skipped its transfers. It is logged once and the loop goes on.
     *
     * ES: El holograma es cosmético. Una excepción al crearlo o actualizarlo cortaba el ciclo entero
     * y las redes siguientes se quedaban sin transferencias. Se registra una vez y el bucle sigue.
     */
    private void updateHologramSafely(Network net) {
        try {
            NetworkHologramManager.updateHologram(net);
        } catch (RuntimeException error) {
            if (!hologramFailureLogged) {
                hologramFailureLogged = true;
                plugin.getLogger().warning("Controller hologram could not be updated: " + error);
            }
        }
    }

    /**
     * EN: Two Controllers joined by the same cables produce two networks that index the same
     * devices. Without this, every grabber, pusher, purger, pump and crafter on that bus worked
     * twice per cycle (once per network). Each shared node is handed to exactly one network: the
     * first one in the stable order of {@link #run()}. Storage is still visible from both, which is
     * what a player expects from cells that are physically wired to both controllers.
     *
     * ES: Dos Controladores unidos por los mismos cables producen dos redes que indexan los mismos
     * dispositivos. Sin esto, cada grabber, pusher, purgador, bomba y crafter de ese bus trabajaba
     * dos veces por ciclo (una por red). Cada nodo compartido se asigna a una sola red: la primera
     * en el orden estable de {@link #run()}. El almacenamiento sigue visible desde ambas.
     */
    private final java.util.Map<UUID, java.util.Map<Long, Network>> sharedOwners = new java.util.HashMap<>();

    /** Networks (and their topology versions) the current {@link #sharedOwners} were built from. */
    private final List<Network> sharedNets = new ArrayList<>();
    private long[] sharedVersions = new long[0];

    private void assignSharedNodes(List<Network> networks) {
        // Se rehacia cada 5 ticks: un mapa con cada nodo de cada red compartida (hasta max-nodes por
        // red, con un Long por entrada). Solo cambia cuando cambia la topologia de alguna de esas
        // redes, que es cuando cambia su version.
        List<Network> touching = new ArrayList<>();
        for (Network net : networks) {
            if (net.touchesForeignController()) {
                touching.add(net);
            }
        }
        boolean same = touching.size() == sharedNets.size();
        for (int i = 0; same && i < touching.size(); i++) {
            same = touching.get(i) == sharedNets.get(i) && touching.get(i).versionSnapshot() == sharedVersions[i];
        }
        if (same) {
            return;
        }
        sharedNets.clear();
        sharedNets.addAll(touching);
        sharedVersions = new long[touching.size()];
        for (int i = 0; i < touching.size(); i++) {
            sharedVersions[i] = touching.get(i).versionSnapshot();
        }
        sharedOwners.clear();
        for (Network net : touching) {
            java.util.Map<Long, Network> owners =
                    sharedOwners.computeIfAbsent(net.world().getUID(), key -> new java.util.HashMap<>());
            synchronized (net.nodes()) {
                for (Long pos : net.nodes().keySet()) {
                    owners.putIfAbsent(pos, net);
                }
            }
        }
    }

    private boolean worksHere(Network net, long pos) {
        if (!net.touchesForeignController()) {
            return true;
        }
        java.util.Map<Long, Network> owners = sharedOwners.get(net.world().getUID());
        Network owner = owners == null ? null : owners.get(pos);
        return owner == null || owner == net;
    }

    private void forEachWorked(Network net, DeviceType type, java.util.function.LongConsumer action) {
        net.forEach(type, (pos, t) -> {
            if (worksHere(net, pos)) {
                action.accept(pos);
            }
        });
    }

    private void doTransfers(Network net) {
        int base = Settings.itemsPerOp();
        int ht = base * Settings.htMultiplier();
        forEachWorked(net, DeviceType.MVN_GRABBER, pos -> grabOnce(net, pos, base));
        forEachWorked(net, DeviceType.MVN_GRABBER_HT, pos -> grabOnce(net, pos, ht));
        forEachWorked(net, DeviceType.MVN_PUSHER, pos -> pushOnce(net, pos, base));
        forEachWorked(net, DeviceType.MVN_PUSHER_HT, pos -> pushOnce(net, pos, ht));
        forEachWorked(net, DeviceType.MVN_GREEDY_CELL, pos -> greedyTick(net, pos));
        forEachWorked(net, DeviceType.MVN_PURGER, pos -> purgeOnce(net, pos, base));
        forEachWorked(net, DeviceType.MVN_RECEIVER, pos -> bridgeOnce(net, pos, base));
        forEachWorked(net, DeviceType.MVN_TRANSMITTER, pos -> transmitOnce(net, pos, base));
        forEachWorked(net, DeviceType.MVN_LIQUID_PUMP, pos -> pumpTick(net, pos));
        forEachWorked(net, DeviceType.MVN_CHICKEN_SORTER, pos -> chickenSortOnce(net, pos));
        forEachWorked(net, DeviceType.MVN_MODULE_UNLOADER, pos -> moduleIoOnce(net, pos, true));
        forEachWorked(net, DeviceType.MVN_MODULE_LOADER, pos -> moduleIoOnce(net, pos, false));
    }

    /** One DRAM Unloader or DRAM Loader cycle / Un ciclo de DRAM Unloader o DRAM Loader. */
    private void moduleIoOnce(Network net, long pos, boolean unload) {
        NodeBlob blob = liveBlobOf(net, pos);
        if (blob == null || blob.bayModules == null || blob.bayModules.isEmpty()) {
            return;
        }
        if (!unload && !blob.loaderActive) {
            return;
        }
        boolean wasActive = blob.loaderActive;
        long moved = unload ? ModuleIO.unload(net, blob) : ModuleIO.load(net, blob);
        if (moved > 0 || wasActive != blob.loaderActive) {
            NodeStore.put(net.block(pos), blob);
        }
        if (moved > 0) {
            net.throughput().recordFlow(pos, (int) Math.min(Integer.MAX_VALUE, moved));
        }
    }

    /**
     * La instancia viva del nodo para quien solo lee o, si muta, siempre reescribe con
     * {@link NodeStore#put}. {@link NodeStore#get} codificaba y decodificaba el blob entero (GZIP +
     * serializacion de cada ItemStack) en cada ciclo de purgers, puentes, vacuums, crafters y bombas.
     */
    private NodeBlob blobOf(Network net, long pos) {
        return NodeStore.canonical(net.block(pos));
    }

    /**
     * La instancia viva del nodo ({@link NodeStore#canonical}), sin decodificar una copia. Solo
     * para quien lee o, si muta, siempre reescribe con {@link NodeStore#put}: grabOnce, pushOnce y
     * streamToPushers. Decodificar el blob de cada grabber/pusher en cada ciclo era el coste
     * dominante de MultiverseNets en el perfil spark del ticket #83.
     */
    private NodeBlob liveBlobOf(Network net, long pos) {
        return NodeStore.canonical(net.block(pos));
    }

    private BlockFace[] facesFor(NodeBlob blob) {
        if (blob != null && blob.targetFace != null) {
            if ("NONE".equalsIgnoreCase(blob.targetFace)) {
                return new BlockFace[0];
            }
            if (!blob.targetFace.equalsIgnoreCase("ALL")) {
                try {
                    BlockFace single = BlockFace.valueOf(blob.targetFace.toUpperCase(java.util.Locale.ROOT));
                    return new BlockFace[]{single};
                } catch (IllegalArgumentException ignored) {
                }
            }
        }
        return FACES;
    }

    private static boolean isPotentialContainer(Material mat) {
        if (mat == null || mat.isAir()) {
            return false;
        }
        return switch (mat) {
            case CHEST, TRAPPED_CHEST, BARREL, HOPPER, DISPENSER, DROPPER,
                 FURNACE, BLAST_FURNACE, SMOKER, BREWING_STAND, CHISELED_BOOKSHELF,
                 SHULKER_BOX, WHITE_SHULKER_BOX, ORANGE_SHULKER_BOX, MAGENTA_SHULKER_BOX,
                 LIGHT_BLUE_SHULKER_BOX, YELLOW_SHULKER_BOX, LIME_SHULKER_BOX,
                 PINK_SHULKER_BOX, GRAY_SHULKER_BOX, LIGHT_GRAY_SHULKER_BOX,
                 CYAN_SHULKER_BOX, PURPLE_SHULKER_BOX, BLUE_SHULKER_BOX,
                 BROWN_SHULKER_BOX, GREEN_SHULKER_BOX, RED_SHULKER_BOX,
                 BLACK_SHULKER_BOX -> true;
            default -> false;
        };
    }

    /**
     * Saca hasta {@code rate} unidades del contenedor adyacente y las mete en la red. Si la red
     * no las admite todas, el sobrante vuelve al origen; si el origen tampoco lo admite (alguien
     * lo lleno en medio), se suelta en el mundo. Al aire no se va nada.
     */
    private ItemStack streamToPushers(Network net, ItemStack stack) {
        if (stack == null || stack.getAmount() <= 0) return null;
        int[] remaining = {stack.getAmount()};
        for (DeviceType pusherType : List.of(DeviceType.MVN_PUSHER_HT, DeviceType.MVN_PUSHER)) {
            net.forEach(pusherType, (pos, type) -> {
                if (remaining[0] <= 0) return;
                NodeBlob pBlob = liveBlobOf(net, pos);
                if (pBlob == null) return;
                boolean hasItems = pBlob.filterItems != null && !pBlob.filterItems.isEmpty();
                boolean hasMats = pBlob.filterMaterials != null && !pBlob.filterMaterials.isEmpty();
                if (!pBlob.filterBlacklist && !hasItems && !hasMats) {
                    return; // In whitelist mode, empty filter must not push items
                }
                Predicate<ItemStack> pPred = NetworkManager.filterPredicate(pBlob);
                if (!pPred.test(stack)) return;
                Block pBlock = net.block(pos);
                int kinds = filterKinds(pBlob);
                for (BlockFace face : facesFor(pBlob)) {
                    // El desvio de sobrantes es un pusher mas: la misma puerta de proteccion y las
                    // mismas reglas de insercion que pushOnce.
                    remaining[0] = insertToTarget(net, pBlock, face, stack, remaining[0], kinds);
                    if (remaining[0] <= 0) return;
                }
            });
            if (remaining[0] <= 0) return null;
        }
        return StackUtils.getAsQuantity(stack, remaining[0]);
    }

    /**
     * [EN] Land protection gate for every block the network loop is about to touch.
     * <p>
     * A network is an anonymous actor: it carries no player identity, so it cannot be judged
     * "trusted" the way a ProtectionStones member or a GriefPrevention trusted player would be.
     * Any claimed land is therefore off limits in both directions, which is what stops two
     * players from robbing each other through their own devices. Deliberately silent: this runs
     * thousands of times per second, and a denied transfer is the expected outcome, not an event.
     *
     * [ES] Puerta de protección de tierras para cada bloque que va a tocar el bucle de red.
     * <p>
     * Una red es un actor anónimo: no lleva identidad de jugador, así que no se puede juzgar
     * "de confianza" como a un miembro de ProtectionStones o a un jugador de confianza de
     * GriefPrevention. Por eso cualquier tierra reclamada queda intocable en ambos sentidos, que
     * es lo que evita que dos jugadores se roben entre sí a través de sus dispositivos.
     * <p>
     * La única excepción es el dueño de la propia red, tomado del Controlador: si el plugin de
     * protección certifica que ese jugador es dueño o miembro de la tierra, su red sí puede operar
     * ahí. Sin eso, un controlador colocado en el claim de quien lo puso se quedaba en una red
     * vacía. Deliberadamente silencioso: esto corre miles de veces por segundo y una transferencia
     * denegada es el resultado esperado, no un evento.
     */
    private static boolean denied(Network net, Block block) {
        return block != null && !ProtectionBridge.mayActorUse(block, net.ownerUuid());
    }

    private static boolean denied(Network net, org.bukkit.entity.Entity entity) {
        return entity != null && !ProtectionBridge.mayActorUse(entity.getLocation(), net.ownerUuid());
    }

    private void grabOnce(Network net, long pos, int rate) {
        NodeBlob blob = liveBlobOf(net, pos);
        if (blob == null) {
            return;
        }
        // Zero-drop: process any transit buffer leftovers first
        if (blob.hasTransit()) {
            ItemStack pending = blob.transitStack();
            int leftover = net.storage().deposit(pending);
            if (leftover <= 0) {
                blob.setTransit(null);
                NodeStore.put(net.block(pos), blob);
            } else {
                pending.setAmount(leftover);
                blob.setTransit(streamToPushers(net, pending));
                NodeStore.put(net.block(pos), blob);
                return; // Wait until buffer clears before grabbing more
            }
        }
        // Whitelist vacia = no importa nada; para importarlo todo esta la blacklist vacia.
        if (!(blob.filterBlacklist || hasFilter(blob)) || sitsOut(pos)) {
            return;
        }

        Predicate<ItemStack> filter = NetworkManager.filterPredicate(blob);
        // Tipos que la red no admitio en este ciclo (sin espacio o cuota llena). Vuelven a su
        // ranura y el Grabber prueba el siguiente item, en vez de quedarse atascado en el primero.
        List<ItemStack> rejected = new ArrayList<>();
        Predicate<ItemStack> pred = it -> filter.test(it) && !isRejected(rejected, it);
        Block self = net.block(pos);
        for (BlockFace face : facesFor(blob)) {
            Block target = self.getRelative(face);
            Material mat = target.getType();
            // Tierra ajena=intocable: la red es un actor sin identidad de jugador, asi que si un
            // cofre esta dentro de una region protegida aqui no se toca. Se sigue con la siguiente
            // cara, igual que con un bloque que no sea contenedor.
            if (denied(net, target)) {
                continue;
            }

            // 0. Un dispositivo de MultiverseNets. Una celda o un Infinity Barrel que NO es de esta red
            // (el Grabber no conduce hacia ellos, ver Network.scan) se vacia como un cofre. Cualquier
            // otro dispositivo, o un almacen que ya es de la red, nunca es un contenedor del que sacar.
            DeviceType targetType = NodeStore.getType(target);
            if (targetType != null) {
                if ((targetType.isCell() || targetType.isBarrel())
                        && !net.contains(PosUtil.pack(target.getX(), target.getY(), target.getZ()))) {
                    long moved = grabFromStorageNode(net, target, targetType, pred, rate);
                    if (moved > 0) {
                        recordGrab(net, pos, (int) moved);
                        return;
                    }
                }
                continue;
            }
            // Un cofre enlazado por un Container Connector ya es almacenamiento de esta red: sacar de
            // el solo lo devolveria a la red, como con una celda.
            if (net.linksContainer(target)) {
                continue;
            }

            // 1. Slimefun machine compatibility FIRST (machines like Dispensers must not be hijacked by raw container logic)
            boolean machine = Settings.compatSlimefun() && SlimefunBridge.isAvailable() && SlimefunBridge.isMachine(target);
            Inventory inv = null;
            if (!machine) {
                // 2. Vanilla container fallback
                if (!isPotentialContainer(mat) || !(target.getState(false) instanceof InventoryHolder holder)) {
                    continue;
                }
                inv = holder.getInventory();
            }

            while (true) {
                ItemStack extracted = machine
                        ? SlimefunBridge.extract(target, pred, rate)
                        : NetworkManager.extractMatching(inv, pred, rate);
                if (extracted == null) {
                    // Nada mas que sacar con este filtro: se mira la siguiente cara.
                    break;
                }
                int moved = extracted.getAmount();
                int leftover = net.storage().deposit(extracted);
                if (leftover > 0) {
                    extracted.setAmount(leftover);
                    ItemStack unrouted = streamToPushers(net, extracted);
                    if (unrouted != null && unrouted.getAmount() > 0) {
                        moved -= unrouted.getAmount();
                        // De vuelta a las ranuras de SALIDA de donde salio, nunca a las de entrada
                        // (en una maquina o un horno el producto se volveria a procesar).
                        int stuck = machine
                                ? SlimefunBridge.returnToOutput(target, unrouted)
                                : NetworkManager.returnToSlots(inv, unrouted);
                        if (stuck > 0) {
                            // No cupo de vuelta: al bufer de transito, nunca al suelo.
                            blob.setTransit(StackUtils.getAsQuantity(unrouted, stuck));
                            NodeStore.put(self, blob);
                            recordGrab(net, pos, moved);
                            return;
                        }
                        if (moved <= 0) {
                            rejected.add(StackUtils.getAsQuantity(unrouted, 1));
                            continue;
                        }
                    }
                }
                recordGrab(net, pos, moved);
                return;
            }
        }
        // Nada entro en la red (inventarios vacios o todo rechazado): se espacian los intentos.
        wasIdle(pos);
    }

    /**
     * EN: Empties up to {@code rate} items of a Quantum Cell or Infinity Barrel that is not part of
     * this network into it. What the network refuses stays in the storage. Returns the units moved.
     * ES: Vacía en la red hasta {@code rate} ítems de una Celda Cuántica o un Infinity Barrel que no
     * es de esta red. Lo que la red rechaza se queda en el almacén. Devuelve las unidades movidas.
     */
    private long grabFromStorageNode(Network net, Block target, DeviceType type, Predicate<ItemStack> pred, int rate) {
        NodeBlob blob = NodeStore.get(target);
        if (blob == null || blob.cellSample == null || blob.cellAmount <= 0 || !pred.test(blob.cellSample)) {
            return 0;
        }
        int take = (int) Math.min(rate, blob.cellAmount);
        ItemStack stack = StackUtils.getAsQuantity(blob.cellSample, take);
        int leftover = net.storage().deposit(stack);
        long moved = take - Math.max(0, leftover);
        if (moved <= 0) {
            return 0;
        }
        blob.cellAmount -= moved;
        if (blob.cellAmount <= 0) {
            blob.cellAmount = 0;
            // Barrels and explicitly registered cells retain their configured item when emptied.
            if (!type.isBarrel() && !blob.cellLocked) {
                blob.cellSample = null;
            }
        }
        NodeStore.put(target, blob);
        // Si el almacen es de otra red, su vista de stock deja de ser valida.
        Network owner = plugin.networks().networkAt(target);
        if (owner != null && owner != net) {
            owner.storage().invalidate();
        }
        return moved;
    }

    private void recordGrab(Network net, long pos, int moved) {
        if (moved > 0) {
            backoffCycles.remove(pos);
            net.throughput().recordFlow(pos, moved);
        }
    }

    private static boolean isRejected(List<ItemStack> rejected, ItemStack item) {
        for (ItemStack r : rejected) {
            if (StackUtils.itemsMatch(r, item)) {
                return true;
            }
        }
        return false;
    }

    /**
     * EN: Exports items from the network into adjacent inventories.
     *
     * ES: Exporta ítems desde la red hacia los contenedores adyacentes.
     */
    private void pushOnce(Network net, long pos, int rate) {
        NodeBlob blob = liveBlobOf(net, pos);
        if (blob == null) {
            return;
        }

        // Lo que un ciclo anterior no pudo devolver a la red espera aqui. Se reintenta primero y,
        // mientras no se vacie, el pusher no saca nada mas: si no, ese buffer nunca se procesaba y
        // los items quedaban atrapados en el bloque.
        if (blob.hasTransit()) {
            ItemStack pending = blob.transitStack();
            int stuck = net.storage().deposit(pending);
            if (stuck > 0) {
                pending.setAmount(stuck);
                blob.setTransit(pending);
                NodeStore.put(net.block(pos), blob);
                return;
            }
            blob.setTransit(null);
            NodeStore.put(net.block(pos), blob);
        }

        boolean hasItems = blob.filterItems != null && !blob.filterItems.isEmpty();
        boolean hasMats = blob.filterMaterials != null && !blob.filterMaterials.isEmpty();
        // In whitelist mode (filterBlacklist == false), an empty filter must never export anything
        if (!blob.filterBlacklist && !hasItems && !hasMats) {
            return;
        }

        if (sitsOut(pos)) {
            return;
        }

        Block self = net.block(pos);
        // Solo las caras con un contenedor real: nunca otro nodo de la red (un Infinity Barrel es un
        // barril vanilla por dentro y lo que se metia ahi quedaba oculto), nunca tierra ajena.
        List<PushTarget> targets = new ArrayList<>();
        boolean anyRoom = false;
        for (BlockFace face : facesFor(blob)) {
            PushTarget pt = resolvePushTarget(net, self, face);
            if (pt != null) {
                targets.add(pt);
                if (!anyRoom && pt.hasAnyRoom()) {
                    anyRoom = true;
                }
            }
        }
        if (targets.isEmpty() || !anyRoom) {
            wasIdle(pos);
            return;
        }

        int kinds = filterKinds(blob);
        int budget = rate;
        int deliveredTotal = 0;
        List<ItemStack> tried = new ArrayList<>();
        for (PushFilter filter : pushPredicates(pos, blob)) {
            Predicate<ItemStack> base = filter.test();
            // Una whitelist de varias entradas se recorre entrada a entrada (empezando cada ciclo
            // por la siguiente) para que todos los ingredientes lleguen a la maquina. Un filtro
            // unico prueba hasta 4 tipos distintos: si el primero no cabe, otro aun puede entrar.
            int attempts = kinds > 1 ? 1 : 4;
            for (int attempt = 0; attempt < attempts && budget > 0; attempt++) {
                Predicate<ItemStack> pred = base.and(item -> notTried(tried, item));

                // Inspección sin mutar estado: ¿hay ítem disponible en almacenamiento?
                ItemStack peekSample = net.storage().peek(pred, filter.materials(), -1L, true);
                if (peekSample == null) {
                    break;
                }

                // Verificar si algún destino tiene espacio para este ítem antes de extraerlo
                boolean canAccept = false;
                for (PushTarget pt : targets) {
                    if (pt.canAccept(peekSample)) {
                        canAccept = true;
                        break;
                    }
                }
                if (!canAccept) {
                    tried.add(StackUtils.getAsQuantity(peekSample, 1));
                    continue;
                }

                // Extracción real hacia los contenedores
                ItemStack stack = net.storage().withdraw(pred, filter.materials(), budget, -1L, true);
                if (stack == null) {
                    break;
                }
                tried.add(StackUtils.getAsQuantity(stack, 1));
                int initialAmount = stack.getAmount();
                int left = initialAmount;
                for (PushTarget pt : targets) {
                    left = pt.insert(stack, left, kinds);
                    if (left <= 0) {
                        break;
                    }
                }
                int delivered = initialAmount - left;
                deliveredTotal += delivered;
                budget -= delivered;
                if (left > 0) {
                    returnToNetwork(net, self, StackUtils.getAsQuantity(stack, left));
                }
            }
            if (budget <= 0) {
                break;
            }
        }
        if (deliveredTotal > 0) {
            backoffCycles.remove(pos);
            net.throughput().recordFlow(pos, deliveredTotal);
        } else {
            wasIdle(pos);
        }
    }

    /** Lo que un pusher saco y no pudo entregar vuelve a la red; si no cabe, a su bufer de transito. */
    private void returnToNetwork(Network net, Block self, ItemStack stack) {
        int leftover = net.storage().deposit(stack);
        if (leftover <= 0) {
            return;
        }
        ItemStack rest = StackUtils.getAsQuantity(stack, leftover);
        // Safe buffer: do not drop items on ground if transitBuffer can hold them
        NodeBlob blob = NodeStore.canonical(self);
        if (blob != null && blob.addTransit(rest)) {
            NodeStore.put(self, blob);
        } else {
            dropAt(self, rest);
        }
    }

    private static boolean notTried(List<ItemStack> tried, ItemStack item) {
        for (ItemStack t : tried) {
            if (StackUtils.itemsMatch(t, item)) {
                return false;
            }
        }
        return true;
    }

    /**
     * EN: Entries of a whitelist (0 for a blacklist). With more than one, a Pusher hands each entry
     * its share of the target's slots and serves them in turn.
     *
     * ES: Entradas de una whitelist (0 para una blacklist). Con más de una, el Pusher reparte las
     * ranuras del destino entre ellas y las sirve por turnos.
     */
    static int filterKinds(NodeBlob blob) {
        if (blob == null || blob.filterBlacklist) {
            return 0;
        }
        if (blob.filterItems != null && !blob.filterItems.isEmpty()) {
            int n = 0;
            for (ItemStack t : blob.filterItems) {
                if (t != null && !t.getType().isAir()) {
                    n++;
                }
            }
            return n;
        }
        return blob.filterMaterials == null ? 0 : blob.filterMaterials.size();
    }

    private final java.util.Map<Long, Integer> pushRotation = new java.util.HashMap<>();

    /** One filter a Pusher serves, with the Materials it can let through (null: any). */
    private record PushFilter(Predicate<ItemStack> test, java.util.Set<Material> materials) {
    }

    /**
     * Las entradas de una whitelist, analizadas una vez por instancia de blob: se rehacian (con la
     * lectura del PDC y la copia de ItemMeta de cada plantilla) en cada ciclo de cada Pusher.
     */
    private final java.util.Map<NodeBlob, PushEntries> pushEntries = new java.util.WeakHashMap<>();

    /** Same guard as NetworkManager's filter cache: lists and sizes / Misma guarda que esa caché. */
    private record PushEntries(List<ItemStack> items, int itemCount, List<String> materials, int materialCount,
                               List<PushFilter> filters) {
        boolean matches(NodeBlob blob) {
            return blob.filterItems == items && sizeOf(items) == itemCount
                    && blob.filterMaterials == materials && sizeOf(materials) == materialCount;
        }

        private static int sizeOf(List<?> list) {
            return list == null ? -1 : list.size();
        }
    }

    /**
     * Una whitelist de varias entradas da un predicado por entrada, empezando cada ciclo por la
     * siguiente; cualquier otro filtro es un unico predicado.
     */
    private List<PushFilter> pushPredicates(long pos, NodeBlob blob) {
        if (filterKinds(blob) > 1) {
            PushEntries cached = pushEntries.get(blob);
            List<PushFilter> entries;
            if (cached != null && cached.matches(blob)) {
                entries = cached.filters();
            } else {
                entries = new ArrayList<>();
                if (blob.filterItems != null && !blob.filterItems.isEmpty()) {
                    for (ItemStack t : blob.filterItems) {
                        if (t != null && !t.getType().isAir()) {
                            Material only = NetworkManager.filterEntryMaterial(t);
                            entries.add(new PushFilter(NetworkManager.filterEntry(t),
                                    only == null ? null : NetworkStorage.only(only)));
                        }
                    }
                } else {
                    for (String entry : blob.filterMaterials) {
                        entries.add(new PushFilter(NetworkManager.materialEntry(entry),
                                NetworkManager.materialEntryMaterials(entry)));
                    }
                }
                pushEntries.put(blob, new PushEntries(blob.filterItems, PushEntries.sizeOf(blob.filterItems),
                        blob.filterMaterials, PushEntries.sizeOf(blob.filterMaterials), entries));
            }
            List<PushFilter> preds = new ArrayList<>(entries);
            int start = Math.floorMod(pushRotation.merge(pos, 1, Integer::sum), preds.size());
            java.util.Collections.rotate(preds, -start);
            return preds;
        }
        return List.of(new PushFilter(NetworkManager.filterPredicate(blob), NetworkManager.filterMaterials(blob)));
    }

    private record PushTarget(Block block, BlockFace face, boolean isSlimefun, Inventory inventory) {
        boolean canAccept(ItemStack sample) {
            if (isSlimefun) {
                return true;
            }
            if (inventory == null) {
                return false;
            }
            if (inventory.firstEmpty() != -1) {
                return true;
            }
            for (ItemStack is : inventory.getStorageContents()) {
                if (is != null && StackUtils.itemsMatch(is, sample) && is.getAmount() < is.getMaxStackSize()) {
                    return true;
                }
            }
            return false;
        }

        boolean hasAnyRoom() {
            if (isSlimefun) {
                return true;
            }
            if (inventory == null) {
                return false;
            }
            if (inventory.firstEmpty() != -1) {
                return true;
            }
            for (ItemStack is : inventory.getStorageContents()) {
                if (is != null && is.getAmount() < is.getMaxStackSize()) {
                    return true;
                }
            }
            return false;
        }

        int insert(ItemStack sample, int amount, int kinds) {
            if (amount <= 0) {
                return 0;
            }
            if (isSlimefun) {
                int left = SlimefunBridge.insert(block, StackUtils.getAsQuantity(sample, amount), kinds);
                return Math.max(0, Math.min(amount, left));
            }
            if (inventory != null) {
                return NetworkManager.insertSmart(inventory, sample, amount, face, kinds);
            }
            return amount;
        }
    }

    private static PushTarget resolvePushTarget(Network net, Block self, BlockFace face) {
        Block target = self.getRelative(face);
        if (NodeStore.hasNode(target) || denied(net, target) || net.linksContainer(target)) {
            return null;
        }
        if (Settings.compatSlimefun() && SlimefunBridge.isAvailable() && SlimefunBridge.isMachine(target)) {
            return new PushTarget(target, face, true, null);
        }
        if (isPotentialContainer(target.getType())) {
            org.bukkit.block.BlockState state = target.getState(false);
            if (state instanceof InventoryHolder holder) {
                return new PushTarget(target, face, false, holder.getInventory());
            }
        }
        return null;
    }

    /** Un bloque al que un pusher puede entregar: contenedor o maquina, no un nodo, no ajeno. */
    private static boolean isPushTarget(Network net, Block target) {
        if (NodeStore.hasNode(target) || denied(net, target) || net.linksContainer(target)) {
            return false;
        }
        if (Settings.compatSlimefun() && SlimefunBridge.isAvailable() && SlimefunBridge.isMachine(target)) {
            return true;
        }
        return isPotentialContainer(target.getType()) && target.getState(false) instanceof InventoryHolder;
    }

    /**
     * Entrega {@code amount} unidades de {@code sample} al bloque en {@code face} y devuelve lo que
     * no cupo. Maquinas de Slimefun primero, luego contenedores vanilla.
     */
    private static int insertToTarget(Network net, Block self, BlockFace face, ItemStack sample,
                                      int amount, int kinds) {
        if (amount <= 0) {
            return 0;
        }
        PushTarget pt = resolvePushTarget(net, self, face);
        if (pt == null) {
            return amount;
        }
        return pt.insert(sample, amount, kinds);
    }

    /** Pocket chickens are one of a kind (each carries its own DNA): this many per cycle at most. */
    private static final int CHICKENS_PER_CYCLE = 16;

    /**
     * EN: Genetic Chicken Sorter. Only GeneticChickengineering pocket chickens that meet every rule
     * of the sorter move. Push: from the network into the faced block (never another network node).
     * Pull: from the faced block into the network; what the network cannot take waits in the
     * sorter's transit buffer. A stopped sorter does nothing, so a fresh one cannot empty a
     * network before it is configured.
     *
     * ES: Genetic Chicken Sorter. Solo se mueven los pollos de bolsillo de GeneticChickengineering
     * que cumplen todas las reglas. Push: de la red al bloque al que mira (nunca a otro nodo).
     * Pull: de ese bloque a la red; lo que la red no admite espera en el búfer de tránsito. Parado
     * no hace nada, así uno recién colocado no vacía la red antes de configurarlo.
     */
    private void chickenSortOnce(Network net, long pos) {
        NodeBlob blob = blobOf(net, pos);
        if (blob == null || !blob.chickenActive) {
            return;
        }
        Block self = net.block(pos);
        if (blob.hasTransit()) {
            int stuck = net.storage().deposit(blob.transitStack());
            if (stuck > 0) {
                ItemStack pending = blob.transitStack();
                pending.setAmount(stuck);
                blob.setTransit(pending);
                NodeStore.put(self, blob);
                return;
            }
            blob.setTransit(null);
            NodeStore.put(self, blob);
        }
        if (sitsOut(pos)) {
            return;
        }
        Predicate<ItemStack> rules = item -> com.chagui68.multiversenets.compat.ChickenGenetics.matches(blob, item);
        int moved = blob.chickenPull ? pullChickens(net, self, blob, rules) : pushChickens(net, self, blob, rules);
        if (moved > 0) {
            backoffCycles.remove(pos);
            net.throughput().recordFlow(pos, moved);
        } else {
            wasIdle(pos);
        }
    }

    private int pushChickens(Network net, Block self, NodeBlob blob, Predicate<ItemStack> rules) {
        List<BlockFace> targets = new ArrayList<>();
        for (BlockFace face : facesFor(blob)) {
            if (isPushTarget(net, self.getRelative(face))) {
                targets.add(face);
            }
        }
        if (targets.isEmpty()) {
            return 0;
        }
        int moved = 0;
        List<ItemStack> tried = new ArrayList<>();
        for (int i = 0; i < CHICKENS_PER_CYCLE && moved < CHICKENS_PER_CYCLE; i++) {
            ItemStack chicken = net.storage().withdraw(rules.and(item -> notTried(tried, item)),
                    CHICKENS_PER_CYCLE - moved, -1L, false);
            if (chicken == null) {
                break;
            }
            tried.add(StackUtils.getAsQuantity(chicken, 1));
            int left = chicken.getAmount();
            for (BlockFace face : targets) {
                left = insertToTarget(net, self, face, chicken, left, 0);
                if (left <= 0) {
                    break;
                }
            }
            moved += chicken.getAmount() - left;
            if (left > 0) {
                returnToNetwork(net, self, StackUtils.getAsQuantity(chicken, left));
            }
        }
        return moved;
    }

    private int pullChickens(Network net, Block self, NodeBlob blob, Predicate<ItemStack> rules) {
        int moved = 0;
        for (BlockFace face : facesFor(blob)) {
            Block target = self.getRelative(face);
            if (NodeStore.hasNode(target) || denied(net, target) || net.linksContainer(target)) {
                continue;
            }
            boolean slimefun =Settings.compatSlimefun() && SlimefunBridge.isAvailable() && SlimefunBridge.isMachine(target);
            Inventory inv = null;
            if (!slimefun) {
                if (!isPotentialContainer(target.getType()) || !(target.getState(false) instanceof InventoryHolder holder)) {
                    continue;
                }
                inv = holder.getInventory();
            }
            while (moved < CHICKENS_PER_CYCLE) {
                ItemStack chicken = slimefun
                        ? SlimefunBridge.extract(target, rules, CHICKENS_PER_CYCLE - moved)
                        : NetworkManager.extractMatching(inv, rules, CHICKENS_PER_CYCLE - moved);
                if (chicken == null) {
                    break;
                }
                moved += chicken.getAmount();
                int leftover = net.storage().deposit(chicken);
                if (leftover > 0) {
                    // La red esta llena: el pollo espera en el bufer y el clasificador se detiene
                    // hasta poder entregarlo (se reintenta al principio del siguiente ciclo).
                    NodeBlob fresh = NodeStore.canonical(self);
                    ItemStack rest = StackUtils.getAsQuantity(chicken, leftover);
                    if (fresh != null && fresh.addTransit(rest)) {
                        NodeStore.put(self, fresh);
                    } else {
                        dropAt(self, rest);
                    }
                    return moved - leftover;
                }
            }
        }
        return moved;
    }

    /**
     * EN: Discards matching items from the network storage. Does nothing if no filters are configured.
 *
     * ES: Descarta ítems coincidentes del almacenamiento de la red. No hace nada si no hay filtros configurados.
     */
    private void purgeOnce(Network net, long pos, int rate) {
        NodeBlob blob = blobOf(net, pos);
        if (blob == null) {
            return;
        }
        boolean hasItems = blob.filterItems != null && !blob.filterItems.isEmpty();
        boolean hasMats = blob.filterMaterials != null && !blob.filterMaterials.isEmpty();
        if (!hasItems && !hasMats) {
            return;
        }
        NetworkStorage storage = net.storage();
        IdleStamp idle = idlePurgers.get(pos);
        long change = storage.changeStamp();
        long epoch = NodeStore.liveEpoch();
        if (idle != null && idle.storage() == storage && idle.change() == change && idle.epoch() == epoch
                && clock - idle.at() < (long) PURGE_RECHECK_CYCLES * 5) {
            return;
        }
        Predicate<ItemStack> pred = NetworkManager.filterPredicate(blob);
        ItemStack purged = storage.withdraw(pred, NetworkManager.filterMaterials(blob), rate, -1L, false);
        if (purged == null) {
            idlePurgers.put(pos, new IdleStamp(storage, change, epoch, clock));
            return;
        }
        idlePurgers.remove(pos);
        if (Settings.debug()) {
            plugin.getLogger().info("[Purger] Discarded " + purged.getAmount() + "x "
                    + purged.getType() + " at " + PosUtil.unpackX(pos) + ","
                    + PosUtil.unpackY(pos) + "," + PosUtil.unpackZ(pos));
        }
    }

    /**
     * EN: Ticks a Greedy Cell: claims its configured item from the network and distributes it to adjacent containers.
     *
     * ES: Procesa una Greedy Cell: solicita su ítem a la red hasta llenarse y lo sirve a contenedores vecinos.
     */
    private void greedyTick(Network net, long pos) {
        Block block = net.block(pos);
        // Instancia viva: la Greedy Cell se reescribe casi cada ciclo, y get() pagaba una
        // codificacion y una decodificacion completas cada vez (tres en total con releaseToPushers).
        NodeBlob blob = NodeStore.canonical(block);
        if (blob == null) {
            return;
        }
        long cap = Settings.greedyCapacity();
        long currentTotal = blob.totalGreedyAmount();
        boolean changed = false;

        // 1. Suction: pull matching items from network into greedy storage up to shared cap
        if (currentTotal < cap) {
            boolean hasFilter = (blob.filterMaterials != null && !blob.filterMaterials.isEmpty())
                    || (blob.filterItems != null && !blob.filterItems.isEmpty());
            if (hasFilter) {
                Predicate<ItemStack> pred = NetworkManager.filterPredicate(blob)
                        .and(item -> !net.storage().releasedByPushers(item));
                long space = cap - currentTotal;
                int want = (int) Math.min(space, (long) Settings.itemsPerOp() * 4);
                ItemStack got = net.storage().withdraw(pred, NetworkManager.filterMaterials(blob), want, pos, false);
                if (got != null && got.getAmount() > 0) {
                    blob.addGreedyItem(got, got.getAmount());
                    changed = true;
                }
            }
        }

        // 2. Distribution: push stored items into adjacent containers (NOT other network nodes!)
        if (blob.totalGreedyAmount() > 0 && blob.greedySamples != null && !blob.greedySamples.isEmpty()) {
            int maxTake = (int) Math.min(blob.totalGreedyAmount(), Settings.itemsPerOp() * 2L);
            int movedTotal = 0;
            for (int i = 0; i < blob.greedySamples.size() && movedTotal < maxTake; i++) {
                ItemStack sample = blob.greedySamples.get(i);
                long amount = blob.greedyAmounts.get(i);
                if (sample == null || amount <= 0) {
                    continue;
                }
                int want = (int) Math.min(amount - NetworkStorage.greedyReserve(blob, sample), (long) (maxTake - movedTotal));
                if (want <= 0) {
                    continue;
                }
                int roundMoved = 0;
                for (BlockFace face : facesFor(blob)) {
                    Block target = block.getRelative(face);
                    // Critical: Do NOT dump into other network nodes (e.g. Infinity Barrel, Crafter, etc.)
                    // nor into a container this network already links (it is network storage).
                    if (NodeStore.hasNode(target) || net.linksContainer(target)) {
                        continue;
                    }
                    if (denied(net, target)) {
                        continue;
                    }
                    Material targetMat = target.getType();
                    if (Settings.compatSlimefun() && SlimefunBridge.isAvailable() && SlimefunBridge.isMachine(target)) {
                        ItemStack out = sample.clone();
                        out.setAmount(want);
                        int unhoused = SlimefunBridge.insert(target, out);
                        int moved = want - unhoused;
                        if (moved > 0) {
                            roundMoved += moved;
                            want = unhoused;
                        }
                    } else if (isPotentialContainer(targetMat) && target.getState(false) instanceof InventoryHolder holder) {
                        // getState(false): el inventario vivo, sin copiar el bloque entero. La copia y
                        // el update() posterior solo reescribian lo que ya estaba en el bloque.
                        ItemStack out = sample.clone();
                        out.setAmount(want);
                        int leftover = NetworkManager.insertInto(holder.getInventory(), out);
                        int moved = want - leftover;
                        if (moved > 0) {
                            roundMoved += moved;
                            want = leftover;
                        }
                    }
                    if (want <= 0) {
                        break;
                    }
                }
                if (roundMoved > 0) {
                    blob.removeGreedyItem(i, roundMoved);
                    movedTotal += roundMoved;
                    changed = true;
                    if (roundMoved >= amount) {
                        i--;
                    }
                }
            }
        }

        if (changed) {
            NodeStore.put(block, blob);
        }
        releaseToPushers(net, block);
    }

    /**
     * EN: Items a Pusher of the network whitelists leave the Greedy Cell completely (the reserved
     * unit included) and go to the other storages, where the Pusher exports them. What the network
     * cannot take stays in the Greedy Cell.
     *
     * ES: Los ítems que un Pusher de la red tiene en su whitelist salen enteros de la Greedy Cell (la
     * unidad reservada incluida) y van al resto del almacenamiento, de donde el Pusher los exporta.
     * Lo que la red no admite se queda en la Greedy Cell.
     */
    private void releaseToPushers(Network net, Block block) {
        NodeBlob blob = NodeStore.canonical(block);
        if (blob == null || blob.greedySamples == null || blob.greedySamples.isEmpty()) {
            return;
        }
        for (int i = blob.greedySamples.size() - 1; i >= 0; i--) {
            ItemStack sample = blob.greedySamples.get(i);
            long amount = blob.greedyAmounts.get(i);
            if (sample == null || amount <= 0 || !net.storage().releasedByPushers(sample)) {
                continue;
            }
            blob.removeGreedyItem(i, amount);
            NodeStore.put(block, blob);
            long left = 0;
            long toMove = amount;
            while (toMove > 0) {
                int chunk = (int) Math.min(Integer.MAX_VALUE, toMove);
                left += net.storage().deposit(StackUtils.getAsQuantity(sample, chunk));
                toMove -= chunk;
            }
            blob = NodeStore.canonical(block);
            if (left > 0 && blob != null) {
                blob.addGreedyItem(sample, left);
                NodeStore.put(block, blob);
            }
            if (blob == null) {
                return;
            }
        }
    }

    /**
     * EN: Wireless Bridge: pulls matching filtered items from the linked Transmitter network into
     * this Receiver's network. Only what passes the RECEIVER's filter crosses, and the Transmitter's
     * too when it has one ({@link #bridgePredicate}). An empty whitelist
     * moves nothing (opening a bridge without deciding what crosses would merge two whole networks
     * by accident); an empty blacklist is the explicit "everything". Greedy Cells of the remote
     * network are not drained, the same rule Pushers follow, because their stock is reserved for
     * the machines next to them.
     *
     * ES: Puente inalámbrico: el Receptor extrae ítems filtrados de la red del Transmisor vinculado
     * hacia la suya. Solo cruza lo que pase el filtro DEL RECEPTOR, y el del Transmisor si tiene
     * uno. Una whitelist vacía no mueve
     * nada; una blacklist vacía es el "todo" explícito. Las Greedy Cells de la red remota no se
     * vacían, igual que con los Pushers, porque su stock está reservado.
     */
    private void bridgeOnce(Network net, long pos, int rate) {
        NodeBlob blob = blobOf(net, pos);
        if (blob == null || blob.txWorld == null || !bridgeFilterSet(blob)) {
            return;
        }
        UUID worldId;
        try {
            worldId = UUID.fromString(blob.txWorld);
        } catch (IllegalArgumentException e) {
            return;
        }
        World world = plugin.getServer().getWorld(worldId);
        if (world == null || !world.isChunkLoaded(blob.txX >> 4, blob.txZ >> 4)) {
            return;
        }
        Block txBlock = world.getBlockAt(blob.txX, blob.txY, blob.txZ);
        // El enlace es el unico punto donde dos redes se tocan aunque no sean la misma, asi que
        // se comprueban los dos extremos, cada uno con el dueño de SU red: el receptor con el de
        // esta red y el transmisor con el de la red remota.
        if (denied(net, net.block(pos))) {
            return;
        }
        NodeBlob txBlob = NodeStore.canonical(txBlock);
        if (txBlob == null || DeviceType.parse(txBlob.typeName) != DeviceType.MVN_TRANSMITTER) {
            return;
        }
        Network remote = manager.networkAt(txBlock);
        if (remote == null || remote == net) {
            return;
        }
        if (denied(remote, txBlock)) {
            return;
        }
        Predicate<ItemStack> pred = bridgePredicate(blob, txBlob);
        ItemStack stack = remote.storage().withdraw(pred, NetworkManager.filterMaterials(blob), rate, -1L, false);
        if (stack == null) {
            return;
        }
        int moved = stack.getAmount();
        int leftover = net.storage().deposit(stack);
        if (leftover > 0) {
            moved -= leftover;
            stack.setAmount(leftover);
            int unreturned = remote.storage().deposit(stack);
            if (unreturned > 0) {
                // Ni la red local ni la remota lo admiten: al suelo junto al receptor, nunca al aire.
                stack.setAmount(unreturned);
                dropAt(net.block(pos), stack);
            }
        }
        if (moved > 0) {
            net.throughput().recordFlow(pos, moved);
        }
    }

    private static boolean hasFilter(NodeBlob blob) {
        return (blob.filterMaterials != null && !blob.filterMaterials.isEmpty())
                || (blob.filterItems != null && !blob.filterItems.isEmpty());
    }

    /** Whitelist con algo dentro, o blacklist (vacia = todo). Whitelist vacia = puente cerrado. */
    private static boolean bridgeFilterSet(NodeBlob blob) {
        return blob.filterBlacklist || hasFilter(blob);
    }

    /**
     * EN: What crosses the bridge: what passes the filter of the end that moves and, when the other
     * end has a filter of its own, that one too. Neither end overrides the other; an untouched end
     * (empty whitelist) does not restrict, so a bridge configured on one side keeps working.
     * ES: Lo que cruza el puente: lo que pasa el filtro del extremo que mueve y, si el otro extremo
     * tiene filtro propio, también ese. Ningún extremo anula al otro; uno sin tocar no restringe.
     */
    private static Predicate<ItemStack> bridgePredicate(NodeBlob mover, NodeBlob other) {
        Predicate<ItemStack> own = NetworkManager.filterPredicate(mover);
        return bridgeFilterSet(other) ? own.and(NetworkManager.filterPredicate(other)) : own;
    }

    /**
     * EN: Wireless Transmitter: pushes matching filtered items from this network into the linked Receiver's network.
     *
     * ES: Transmisor inalámbrico: envía ítems filtrados desde esta red hacia la red del Receptor vinculado.
     */
    private void transmitOnce(Network net, long pos, int rate) {
        NodeBlob blob = blobOf(net, pos);
        if (blob == null || blob.txWorld == null || !bridgeFilterSet(blob)) {
            return;
        }
        UUID worldId;
        try {
            worldId = UUID.fromString(blob.txWorld);
        } catch (IllegalArgumentException e) {
            return;
        }
        World world = plugin.getServer().getWorld(worldId);
        if (world == null || !world.isChunkLoaded(blob.txX >> 4, blob.txZ >> 4)) {
            return;
        }
        Block rxBlock = world.getBlockAt(blob.txX, blob.txY, blob.txZ);
        if (denied(net, net.block(pos))) {
            return;
        }
        NodeBlob rxBlob = NodeStore.canonical(rxBlock);
        if (rxBlob == null || DeviceType.parse(rxBlob.typeName) != DeviceType.MVN_RECEIVER) {
            return;
        }
        Network remote = manager.networkAt(rxBlock);
        if (remote == null || remote == net) {
            return;
        }
        if (denied(remote, rxBlock)) {
            return;
        }
        Predicate<ItemStack> pred = bridgePredicate(blob, rxBlob);
        // Mismas reglas que bridgeOnce en sentido contrario: el filtro del receptor tambien cuenta,
        // sin vaciar Greedy Cells y sin perder nada si ninguna de las dos redes acepta la vuelta.
        ItemStack stack = net.storage().withdraw(pred, NetworkManager.filterMaterials(blob), rate, -1L, false);
        if (stack == null) {
            return;
        }
        int moved = stack.getAmount();
        int leftover = remote.storage().deposit(stack);
        if (leftover > 0) {
            moved -= leftover;
            stack.setAmount(leftover);
            int unreturned = net.storage().deposit(stack);
            if (unreturned > 0) {
                stack.setAmount(unreturned);
                dropAt(net.block(pos), stack);
            }
        }
        if (moved > 0) {
            net.throughput().recordFlow(pos, moved);
        }
    }

    /**
     * EN: Collects matching dropped items from the ground within the vacuum radius.
 *
     * ES: Recoge ítems del suelo que cumplan el filtro dentro del radio del vacuum.
     */
    private void doVacuum(Network net) {
        double radius = Settings.vacuumRadius();
        forEachWorked(net, DeviceType.MVN_VACUUM, pos -> {
            NodeBlob blob = blobOf(net, pos);
            // Whitelist vacia = no recoge nada, igual que Pusher, Transmisor y Receptor.
            if (blob == null || !(blob.filterBlacklist || hasFilter(blob))) {
                return;
            }
            Predicate<ItemStack> pred = NetworkManager.filterPredicate(blob);
            Location center = net.block(pos).getLocation().add(0.5, 0.5, 0.5);
            // Solo items: el servidor descarta el resto (mobs, jugadores, marcos...) al buscar, en vez
            // de crear la lista con todas las entidades del radio en cada ciclo de cada vacuum.
            for (org.bukkit.entity.Entity entity : center.getWorld()
                    .getNearbyEntities(center, radius, radius, radius, e -> e instanceof Item)) {
                if (!(entity instanceof Item item)) {
                    continue;
                }
                if (item.getPickupDelay() > 0) {
                    continue;
                }
                ItemStack stack = item.getItemStack();
                if (!pred.test(stack)) {
                    continue;
                }
                // Suctionar el suelo de una region ajena tambien es robar: los drops de un
                // segundo no salen de su base.
                if (denied(net, item)) {
                    continue;
                }
                int leftover = net.storage().deposit(stack);
                if (leftover <= 0) {
                    item.remove();
                } else if (leftover < stack.getAmount()) {
                    stack.setAmount(leftover);
                    item.setItemStack(stack);
                }
            }
        });
    }

    /**
     * EN: Executes auto-crafting attempts for installed blueprints and recipes.
 *
     * ES: Ejecuta intentos de autocrafteo para los blueprints y recetas instaladas.
     */
    public void doCrafting(Network net) {
        forEachWorked(net, DeviceType.MVN_CRAFTER, pos -> craftAt(net, pos, -1L));
        forEachWorked(net, DeviceType.MVN_STOCK_CRAFTER, pos -> craftAt(net, pos, STOCK_CRAFTER_LIMIT));
        // slimefun-machines (crafters/enabled) en false ya impedia abrir el menu; ahora tambien detiene el autocrafteo
        // de los que quedaron colocados, que era lo que el ajuste prometia.
        if (Settings.sfCrafterEnabled()) {
            forEachWorked(net, DeviceType.MVN_SF_CRAFTER, pos -> craftAt(net, pos, -1L));
            forEachWorked(net, DeviceType.MVN_SF_STOCK_CRAFTER, pos -> craftAt(net, pos, STOCK_CRAFTER_LIMIT));
        }
    }

    /** Stock Crafters stop crafting an output once the network holds this many / Tope de los Stock Crafters. */
    public static final long STOCK_CRAFTER_LIMIT = 64L;

    /** Crafts every Blueprint of one crafter; {@code limit} below 0 means no stock cap / Sin tope si limit es negativo. */
    private void craftAt(Network net, long pos, long limit) {
        NodeBlob blob = blobOf(net, pos);
        if (blob == null) {
            return;
        }
        for (String b64 : new ArrayList<>(blob.blueprintData)) {
            // Decodificado una vez y reutilizado: deserializar cada plano en cada ciclo de cada
            // crafter era trabajo repetido sobre los mismos bytes.
            RecipeData data = Blueprints.decodeCached(b64);
            if (data == null) {
                continue;
            }
            if (limit >= 0 && data.output != null && net.storage().countOf(data.output, true) >= limit) {
                continue;
            }
            CraftingSupport.tryCraftBlueprint(net, data);
        }
        if (!blob.recipes.isEmpty()) {
            CraftingSupport.tryCraftAll(net, blob, limit);
        }
    }

    /**
     * EN: Ticks a Liquid Pump node: drains one water or lava SOURCE block directly below the pump
     * into the network's fluid cells (1 source = 1,000 mB). The block is only removed if the whole
     * 1,000 mB fit; {@link NetworkFluidStorage#deposit} is all-or-nothing, so a nearly full network
     * can never keep part of the fluid and the source block at the same time.
     *
     * ES: Procesa una Bomba de Líquidos: drena un bloque FUENTE de agua o lava justo debajo hacia
     * las celdas de fluidos de la red (1 fuente = 1.000 mB). El bloque solo desaparece si cupieron
     * los 1.000 mB enteros.
     */
    private void pumpTick(Network net, long pos) {
        Block pumpBlock = net.block(pos);
        if (pumpBlock == null) return;
        NodeBlob blob = blobOf(net, pos);
        if (blob == null) return;

        Block target = pumpBlock.getRelative(BlockFace.DOWN);
        if (target == null) return;
        // Drenar la lava o el agua de otro es lo mismo que vaciarle la base: ademas deja el
        // bloque en aire, asi que el grief es visible y no recuperable.
        if (denied(net, target)) return;

        String filter = blob.pumpFluid != null ? blob.pumpFluid.toUpperCase(java.util.Locale.ROOT) : null;

        // 1. Water source
        if (target.getType() == Material.WATER && (filter == null || "ANY".equals(filter) || "WATER".equals(filter))) {
            if (target.getBlockData() instanceof org.bukkit.block.data.Levelled l && l.getLevel() == 0) {
                if (net.fluidStorage().deposit("WATER", 1000) == 0) {
                    target.setType(Material.AIR);
                }
            }
        }
        // 2. Lava source
        else if (target.getType() == Material.LAVA && (filter == null || "ANY".equals(filter) || "LAVA".equals(filter))) {
            if (target.getBlockData() instanceof org.bukkit.block.data.Levelled l && l.getLevel() == 0) {
                if (net.fluidStorage().deposit("LAVA", 1000) == 0) {
                    target.setType(Material.AIR);
                }
            }
        }
    }

    /**
     * EN: Safety fallback: drops item safely at the block location if no container can accept it.
 *
     * ES: Red de seguridad: suelta el ítem en el bloque si ningún contenedor puede aceptarlo.
     */
    private static void dropAt(Block block, ItemStack stack) {
        if (stack == null || stack.getAmount() <= 0) {
            return;
        }
        block.getWorld().dropItemNaturally(block.getLocation().add(0.5, 0.5, 0.5), stack);
    }
}
