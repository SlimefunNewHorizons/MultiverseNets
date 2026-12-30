# 🌌 MultiverseNets (Español)

<div align="center">

<img src="../docs/banner-es.svg" alt="MultiverseNets" width="100%"/>

</div>

**Redes de logística digital y almacenamiento masivo standalone para Paper — sin Slimefun.**

> Índice de la wiki: [README](README.md) · [Recetas y funciones](Recipes.md) · **Zona de desarrollo:** [Estructura](dev/Structure.md) · [Código](dev/Code.md) · [Tests](dev/Tests.md) · [English](../Wiki-en/README.md)

---

## 📖 ¿Qué es MultiverseNets?

**MultiverseNets** implementa una red de logística estilo Networks **100% standalone**: sin Slimefun
ni ninguna otra dependencia. Cada dispositivo es un ítem personalizado (identificado por PDC), cada
dispositivo colocado guarda su estado en archivos de región dentro de la carpeta del mundo
([sin límite por chunk](#almacenamiento)), y el almacenamiento de la red es virtual y persistente.

Una red es **un Controlador de Red más todos los bloques de MultiverseNets conectados a él**, cara
con cara. Los cables son la forma barata de conectar, pero todos los dispositivos conducen: un
grabber pegado a una celda pegada al controlador ya es una red.

## 🎮 Inicio rápido

1. Coloca un **Controlador de Red**. Quien lo coloca pasa a ser el dueño de la red.
2. Conéctale **Cables** y dispositivos. Añade al menos una **Celda Cuántica** (o un Infinity Barrel):
   sin almacenamiento la red no tiene dónde guardar ítems.
3. Clic derecho en un **Terminal** (o en el menú del controlador) para ver y usar el almacenamiento.
4. Pon un **Grabber** junto a un cofre para importar y un **Pusher** junto a otro para exportar.
   Configura sus filtros con clic derecho.
5. Usa `/mvnets doctor` o una **Network Probe** si algo no conecta.

Cada id de dispositivo de abajo se puede dar con `/mvnets give <id>` (pulsa Tab para completar los
ids). Las recetas de todo están en [Recetas y funciones](Recipes.md).

---

## 🧩 Referencia de máquinas

Las cantidades son los valores por defecto de `config.yml`; todas se pueden configurar (ver
[Configuración](#configuracion)). "Ciclo" significa un ciclo de transferencia
(`network.op-interval-ticks.transfer`, 5 ticks por defecto).

### 🖥️ Núcleo y acceso

| Dispositivo | id · bloque | Qué hace | Cómo se usa |
|---|---|---|---|
| **Controlador de Red** | `mvn_controller` · Magnetita | La raíz de la red. Cada escaneo empieza aquí (en anchura por los bloques conectados, hasta `network.max-nodes`). Guarda a su dueño (quien lo colocó) y muestra un holograma con estado, nodos y totales almacenados. Los módulos de memoria ya **no** van en el controlador: van en un **DRAM Bay**. | Clic derecho: estado y estado del router. No acepta módulos. Un módulo que estaba dentro de un controlador antiguo sale solo **con sus ítems** y espera en el **Terminal** como ítem temporal: haz clic en él y instálalo en un DRAM Bay. Al romper el controlador se suelta cualquier módulo que nadie recogió. Un solo controlador por red: un segundo cableado a los mismos cables se reporta como `foreign controller` (ver [Buses compartidos](#buses-compartidos)). |
| **Cable de Red** | `mvn_cable` · Vidrio | Conecta dispositivos. Sin lógica propia. Se puede **camuflar** como cualquier bloque sólido, así una línea de cables desaparece dentro de una pared. También existe en **16 colores** (cristal tintado) para distinguir zonas: 4 cables de cualquier color + un tinte = 4 cables de ese color. Todos los colores conectan como el cable normal; al romperlo sale con su color. | Clic derecho (mano vacía) para ver si llega a un controlador y abrir su menú. Pon un bloque en el **hueco de camuflaje** y el cable tiene exactamente su aspecto: el bloque se guarda dentro del cable, no se gasta. Recupéralo y el cable vuelve a ser de cristal; romper el cable suelta el cable y el bloque. Solo bloques sólidos y completos que no caen, no cambian solos y no tienen inventario. Con un bloque en la mano, el clic derecho coloca el bloque. |
| **Terminal de Red** | `mvn_terminal` · Faro | La cuadrícula de almacenamiento: todos los ítems de la red (caché, celdas, barriles, greedy cells, barriles de Slimefun). La fila superior tiene las **vistas**: Almacenamiento de red, Modo Purga (ítems que destruyen los purgadores), Fluidos y **5 páginas personalizadas** (tus favoritos), más la ranura de entrada. La fila inferior tiene las herramientas: páginas, orden, búsqueda, resumen de la red, Modo Pin, Depositar inventario y un libro de ayuda. | Clic izquierdo saca 1, clic derecho un stack, shift+clic al inventario; clic en la cuadrícula con un ítem en el cursor lo guarda. Shift+clic izquierdo en tus ítems (o déjalos en la ranura de entrada) para guardarlos. **Fija un ítem en una página personalizada** pasando el ratón por encima y pulsando **1-5**, o con el Modo Pin; **Q** sobre un ítem de una página personalizada lo quita. Una página personalizada muestra solo lo fijado (también sin stock), así cada tarea muestra solo lo que necesita. Clic derecho en la pestaña de una página para renombrarla, shift+clic derecho para vaciarla. Las páginas se guardan por jugador y valen en cualquier Terminal. Los cubos y botellas de miel van al almacenamiento de fluidos. Cada ítem muestra su **total en la red** y un desglose de dónde está guardado (DRAM, Celdas Cuánticas, Infinity Barrels, Greedy Buffer, barriles de Slimefun); las partes suman el total, nada se cuenta dos veces. Los módulos recuperados de un controlador antiguo salen primero como ítems temporales. |
| **Terminal Inalámbrico** | `mvn_wireless_terminal` · ítem (Estrella del Nether) | Abre el Terminal de Red a distancia. | Shift+clic derecho en un Controlador o Terminal para vincularlo, luego clic derecho al aire. Sin **Network Router** solo funciona en el mismo mundo y a `wireless.local-range-without-router` (64) bloques. Nunca durante 10 s tras un combate, y solo si puedes acceder al terreno de la red. |
| **Network Router** | `mvn_router` · Pararrayos | Quita los límites del Terminal Inalámbrico para su red: cualquier distancia y cualquier mundo. | Conéctalo en cualquier punto de la red. |
| **Network Monitor** | `mvn_monitor` · Nexo de reaparición | Panel de diagnóstico en vivo: nodos por tipo, uso de almacenamiento, errores. | Clic derecho; se actualiza mientras está abierto. |
| **Network Probe** | `mvn_probe` · ítem (Catalejo) | Responde "¿esto está conectado?": tamaño de la red, posición del controlador, errores del escaneo y cortes por protección del bloque que pulses. | Clic derecho en cualquier bloque. |
| **Network Status Light** | `mvn_status_light` · Cristal tintado lima/rojo | Colocada en cualquier lado de un bloque de red, muestra desde lejos si ese bloque llega a un Controlador: **verde** si está conectado, **roja** si no. No forma parte de la red y nunca une dos redes. | Colócala sobre cualquier bloque de red; se comprueba una vez por segundo. |

### 🧠 Memoria: DRAM Bay y módulos

| Dispositivo | id · bloque | Qué hace | Cómo se usa |
|---|---|---|---|
| **DRAM Bay** | `mvn_dram_bay` · Bombilla de cobre encerada | Bloque de red que aloja **hasta 18 módulos de memoria**, cada uno con su propio stock. Los módulos son el almacenamiento: mientras están instalados, su stock forma parte de la red. Puedes poner tantos bays como quieras. | Clic derecho con un módulo en la mano para instalarlo en el siguiente hueco libre, o clic derecho para abrir su menú: un menú con el resumen del bay arriba, 18 huecos de módulo (cada uno con su barra de llenado) y dos medidores que muestran lo llena que está la memoria de ítems y la de fluidos. Instala desde el cursor o con shift+clic; **haz clic en un módulo instalado para sacarlo** con todo su stock. Romperlo (o el Rake) suelta el bay y todos sus módulos **con todo su stock**. |
| **Módulos de memoria de ítems** | `mvn_cache_l1` · `_l2` · `_l3` · `_dram` · `_quantum` · ítems | Almacenamiento multi-ítem: 2.048 / 8.192 / 32.768 / 131.072 / 524.288 ítems en total (`virtual-cache.tier-1` … `tier-5`), de cualquier mezcla de tipos. | Instálalo en un DRAM Bay. **Al sacarlo se lleva todos sus ítems**: desaparecen de esa red y aparecen en la red del DRAM Bay donde lo instales. Mejorar un módulo cargado en la mesa de crafteo conserva sus ítems. |
| **Fluid DRAM Module** | `mvn_fluid_dram` · ítem (Corazón del mar) | Módulo **exclusivo para fluidos**: guarda varios fluidos a la vez hasta `fluids.dram-capacity-mb` (512.000 mB = 512 cubos) en total. | Igual que los de ítems: va en un DRAM Bay, suma su capacidad al almacenamiento de fluidos de la red y al sacarlo se lleva sus fluidos a otra red. |
| **DRAM Unloader** (Descargador) | `mvn_module_unloader` · Bombilla de cobre expuesto encerada | **Vacía tarjetas** (módulos de memoria) en la red: hasta 9 tarjetas, `transfer.module-items-per-op` ítems (4.096) y `transfer.module-fluid-per-op` mB (64.000) por ciclo. A diferencia del DRAM Bay, las tarjetas de dentro **no** son almacenamiento de la red. Lo que la red no puede guardar se queda en la tarjeta y se prueba el siguiente ítem, así la tarjeta queda lo más vacía posible. Necesita espacio libre en la red. | Clic derecho con una tarjeta en la mano, o abre su menú: 9 huecos con su progreso y **Take empty cards** para recoger todas las terminadas. |
| **DRAM Loader** (Cargador) | `mvn_module_loader` · Bombilla de cobre oxidado encerada | **Llena una tarjeta** con un único ítem (o fluido, en un Fluid DRAM) de la red, hasta la **cantidad** que elijas, y se para. Meter una tarjeta no hace nada por sí solo. | Ábrelo, mete una tarjeta, haz clic en el hueco de objetivo con el ítem (un cubo de fluido para un Fluid DRAM), fija la cantidad (botones ±64/±1k/±10k, shift ×100, o haz clic y escribe `1m`, `500k`, `max`) y pulsa **Start**. Ejemplo: tarjeta Quantum vacía + adoquín + 500k + Start = una tarjeta lista para vender. Su objetivo y cantidad viajan con el bloque al romperlo. |

### 📦 Almacenamiento de ítems

| Dispositivo | id · bloque | Qué hace | Cómo se usa |
|---|---|---|---|
| **Celda Cuántica T1–T6** | `mvn_cell_t1` … `mvn_cell_t6` · Terracota (normal, naranja, amarilla, lima, cian, morada) | Guarda **un tipo de ítem** cada una: 65.536 / 262.144 / 1.048.576 / 16.777.216 / 268.435.456 / 2.000.000.000 ítems. Una celda vacía adopta el primer tipo que no tenga otro sitio. | Conéctala. Clic derecho para ver o gestionar su contenido; **Keep item when empty** deja la celda reservada para su ítem al sacar la última unidad. *Set Item* lo enciende; una celda que adopta un ítem sola empieza con él apagado. Al romperla la carga queda en el ítem. Se mejora un nivel en la Quantum Workbench o en la mesa de crafteo (celda rodeada de 8 diamantes) conservando la carga. |
| **Infinity Barrel** | `mvn_infinity_barrel` · Barril | Igual que una celda — un tipo de ítem — con `barrel.capacity` (2.000.000.000), pero **sigue registrado** a su ítem cuando se vacía. Los ítems con id propio (Slimefun y otros plugins) se reconocen por su id y su texto visible, así un ítem que sacas siempre vuelve a entrar aunque su nombre o lore se hayan guardado de otra forma. | Clic derecho: clic en *Set Item* con un ítem en el cursor para registrarlo; clic derecho en *Set Item* con el cursor vacío borra el registro (solo si está vacío). Las tolvas **no** interactúan con él (ver abajo). |
| **Greedy Cell** | `mvn_greedy_cell` · Bloque de slime | Con filtro: un **sumidero prioritario**. Los ítems que entran y pasan su filtro van a ella antes que a cualquier otro almacenamiento; cada ciclo extrae hasta 512 más de la red y empuja hasta 256 a los contenedores vecinos **que no son de la red** (cofres, máquinas de Slimefun). Guarda varios tipos, hasta `greedy.capacity` (262.144) en total. Sin filtro: almacenamiento de desbordamiento, solo cuando todo lo demás está lleno. | Clic derecho para poner el filtro y ver su búfer. Funciona como **filtro interno**: un ítem definido en su filtro siempre conserva **1 unidad** dentro, lo saque quien lo saque (Pushers, terminal, crafteo, su propio reparto a contenedores). Si un Pusher de la red tiene ese ítem en su **whitelist**, la Greedy Cell suelta **todo** (también la última unidad) a las celdas y deja de tomarlo mientras ese Pusher exista. El puente inalámbrico nunca saca de ella. |
| **Container Connector** (Conector de Contenedores) | `mvn_container_connector` · Luz de rana ocre | Enlaza a su red los **contenedores vanilla que toca** (cofres, cofres trampa y de cobre, barriles, shulkers): el Terminal muestra sus ítems, los depósitos los llenan y las retiradas los vacían. Son el **último** almacenamiento en los dos sentidos (ver el orden abajo). Los ítems se mueven tal cual; un shulker nunca entra en otro. Un cofre doble cuenta una vez. | Conéctalo a la red y pon contenedores en cualquier lado. Los Grabbers, Pushers y Greedy Cells de la **misma** red no tocan los contenedores enlazados (ya son su almacenamiento). En terreno protegido el contenedor debe estar en terreno que la red puede usar. |
| **Quantum Workbench** | `mvn_quantum_workbench` · Bloque de coral cerebro | Sube una Celda Cuántica T1–T5 al siguiente nivel conservando la carga. | Celda en el centro, 8 diamantes alrededor, pulsa *Entangle & Upgrade* y recoge el resultado. |

### 💧 Fluidos

Los fluidos tienen su propio almacenamiento, separado de los ítems: las Celdas Cuánticas de Fluidos y
los Fluid DRAM Modules instalados en DRAM Bays.

| Dispositivo | id · bloque | Qué hace | Cómo se usa |
|---|---|---|---|
| **Quantum Fluid Cell** | `mvn_fluid_cell` · Ladrillos de prismarina | Guarda un fluido — Agua, Lava, Leche, Nieve polvo o Miel — hasta `fluids.cell-capacity-mb` (64.000 mB = 64 cubos). Todas las celdas de fluidos de una red forman su almacenamiento de fluidos. | Clic derecho con un cubo lleno / botella de miel para verter en esa celda; con un cubo vacío para llenarlo (Agua, Lava, Leche, Nieve polvo). O usa la página de fluidos del Terminal: deposita cubos/botellas y retira con un cubo vacío (la miel con botella de vidrio). |
| **Liquid Pump** | `mvn_liquid_pump` · Vidrio tintado de azul | Cada ciclo drena un bloque **fuente** de agua o lava justo **debajo** (1.000 mB). El bloque solo desaparece si los 1.000 mB caben enteros en la red. | Colócala encima del líquido. Clic derecho para elegir ANY / WATER / LAVA. |

### 🔄 Transporte de ítems

| Dispositivo | id · bloque | Qué hace | Cómo se usa |
|---|---|---|---|
| **Simple Grabber** | `mvn_grabber` · Observador | Importa de los contenedores vecinos a la red: hasta 128 ítems de un tipo por ciclo, por **las seis caras**. De un horno solo saca el resultado. Un ítem que la red no admite (sin espacio, cuota alcanzada) vuelve a su ranura y el grabber sigue con el siguiente ítem: un ítem no deseado nunca bloquea un cofre. Junto a una Celda Cuántica o un Infinity Barrel que **no** está conectado a la red también lo vacía (el Grabber no mete ese almacén en la red). | Clic derecho para el filtro (whitelist/blacklist). **Una whitelist vacía no importa nada**; una blacklist vacía lo importa todo. |
| **Advanced Grabber** | `mvn_grabber_ht` · Pistón pegajoso | Igual, ×8 (`transfer.ht-multiplier`): 1.024 por ciclo, y se puede limitar a **una cara**. | Menú de filtro + selector de cara. |
| **Simple Pusher** | `mvn_pusher` · Diana | Exporta de la red a los contenedores vecinos: hasta 128 ítems por ciclo, por **las seis caras** (no tiene selector de cara: si quieres una sola, usa el Advanced Pusher). Nunca mete nada en otro bloque de la red. | El filtro decide **qué ítems** salen, no a dónde. **Whitelist vacía = inactivo** (un pusher recién puesto nunca vacía la red); **blacklist = todo menos lo listado**: lo que pongas en la blacklist se queda en la red. |
| **Advanced Pusher** | `mvn_pusher_ht` · Pistón | Igual, ×8, y con el selector de cara **solo** entrega a ese lado. | Menú de filtro + selector de cara. Para una máquina, elige la cara de la máquina. |
| **Network Vacuum** | `mvn_vacuum` · Esponja | Cada 10 ticks recoge los ítems del suelo en `vacuum.radius` (4 bloques) hacia la red. | Clic derecho para el filtro (whitelist/blacklist). **Una whitelist vacía no recoge nada**; una blacklist vacía lo recoge todo. Lo que no cabe se queda en el suelo. |
| **Network Purger** | `mvn_purger` · Bloque de magma | Borra hasta 128 ítems por ciclo que pasen su filtro. | **Sin filtro no borra nada**, a propósito. |
| **Network Quota Limiter** | `mvn_limiter` · Diana | Limita cuánto de un ítem puede guardar la red. Todo depósito (grabbers, vacuum, terminal, resultados de crafteo, puente inalámbrico) se detiene en el tope. | Clic derecho: ítem objetivo, límite y activado/desactivado. Varios limitadores sobre el mismo ítem: gana el más bajo. |
| **Quota Manager** (Gestor de cuotas) | `mvn_quota_manager` · Luz de rana verde | Una pantalla para **todos los Quota Limiters de su red**: cada ítem limitado con su límite, el stock de la red, una barra de uso y si se aplica, y cuántos limitadores quedan libres. | Clic derecho. **Añade** un ítem con el botón Add (ítem en el cursor), sobre un limitador libre o con Shift+clic en tu inventario: ocupa un Quota Limiter **libre** (el ítem solo se copia); sin ninguno libre no se añade nada, así que coloca más limitadores para limitar más ítems. En un ítem limitado: clic izquierdo escribe el límite (`500`, `64k`, `1m`), Shift+clic derecho lo activa/desactiva, clic derecho **quita** el ítem (el limitador queda libre) y un clic con otro ítem lo sustituye. |
| **Wireless Transmitter** | `mvn_transmitter` · Conducto | Un extremo del puente inalámbrico. Si guarda el enlace a un Receptor, **empuja** hasta 128 ítems por ciclo que pasen **su** filtro a la red del receptor. | Clic derecho: menú de filtro con un botón que abre el terminal de su propia red. Enlace: shift+clic derecho a un Transmisor colocado con un Receptor en la mano, o a un Receptor colocado con un Transmisor en la mano. |
| **Wireless Receiver** | `mvn_receiver` · Lámpara de redstone | El otro extremo. Si guarda el enlace a un Transmisor, **trae** hasta 128 ítems por ciclo que pasen **su** filtro desde la red del transmisor a la suya. Funciona a cualquier distancia y entre mundos mientras el chunk del otro extremo esté cargado. | Clic derecho: menú de filtro con un botón que abre el terminal de la red **remota**. **Whitelist vacía = no cruza nada**, a propósito. |

Contenedores con los que trabajan Grabbers, Pushers y Greedy Cells: cofres, cofres trampa, barriles,
tolvas, dispensadores, soltadores, hornos, altos hornos, ahumadores, soportes de pociones, estanterías
cinceladas, cajas de shulker y — con Slimefun instalado — máquinas de Slimefun (solo las ranuras que
la máquina declara de entrada/salida). Nunca otro bloque de MultiverseNets.

**Cómo entrega un Pusher** (pensado para alimentar máquinas como una Fundición de Slimefun):

* Como mucho **un stack por ranura**. Antes un ciclo de 128 o 1.024 ítems podía acabar en una sola
  ranura y lo que pasaba de un stack se perdía: eso es lo que vaciaba redes enteras.
* Con una **whitelist de varios ítems** (p. ej. los tres ingredientes de una aleación), cada ítem
  recibe su parte de las ranuras del destino (9 ranuras / 3 ingredientes = 3 cada uno) y se sirven por
  turnos en el mismo ciclo. Así el primer ingrediente ya no llena la máquina y bloquea la receta.
* En un **horno**, alto horno o ahumador: desde arriba todo va a la entrada; desde un lado el
  combustible va a su ranura y lo demás a la entrada. Nunca a la ranura de resultado.
* Lo que no cabe vuelve a la red; nada se pierde.

**Consejo para máquinas que reciben y devuelven en el mismo bloque** (la Fundición mete el resultado
en el dispensador si no tiene cofre de salida): pon un cofre de salida, apunta el Advanced Grabber a
ese cofre y el Advanced Pusher al dispensador. Si el grabber mira al dispensador, también sacará los
ingredientes que acabas de meter.

**Tolvas:** las tolvas (y vagonetas con tolva) **no interactúan con ningún bloque de MultiverseNets**,
ni para meter ni para sacar. Antes una tolva encima de un Infinity Barrel podía borrar su stack
entero.

### 🛠️ Crafteo

| Dispositivo | id · bloque | Qué hace | Cómo se usa |
|---|---|---|---|
| **Blueprint** | `mvn_blueprint` · ítem (Libro) | Una receta: cuadrícula 3×3 + resultado en su PDC. Craftear nunca lo consume. | Codifícalo en un Recipe Encoder e instálalo en un crafter. Instalarlo lo mueve al crafter; quitarlo, reemplazarlo o *Clear All* lo devuelve. |
| **Recipe Encoder** | `mvn_encoder` · Mesa de herrería | Monta una receta en una plantilla 3×3 (hacer clic solo marca huecos, no gasta ítems) y la escribe en un Blueprint (en blanco o ya codificado). | Rellena la plantilla, pon un Blueprint en la ranura azul y pulsa *Encode*. Clic en un Blueprint codificado carga su receta en la plantilla. Los Blueprints que dejes en sus ranuras se guardan en el bloque (solo un jugador a la vez los ve). |
| **Slimefun Recipe Encoder** | `mvn_sf_encoder` · Mesa de encantamientos | Igual para recetas de Slimefun. También guarda en el bloque los Blueprints que dejes en sus ranuras, así no hay que traer planos en blanco cada vez. | Necesita Slimefun; se desactiva con `slimefun-machines.encoder` (o todas las máquinas de Slimefun con `slimefun-machines.enabled`). |
| **Auto-Crafter** | `mvn_crafter` · Mesa de crafteo | Cada 20 ticks intenta una vez cada Blueprint vanilla instalado (hasta `crafter.max-recipes`, 18). Todo o nada: si falta un ingrediente no se toca nada, y si el resultado no cabe el crafteo entero se deshace. | Clic derecho y clic en los Blueprints para instalarlos. Rechaza Blueprints de Slimefun. |
| **Slimefun Auto-Crafter** | `mvn_sf_crafter` · Obsidiana llorosa | Igual, y acepta **Blueprints de Slimefun y vanilla**: puedes mezclar ambos en la misma máquina. | `slimefun-machines.crafters: false` o `slimefun-machines.enabled: false` lo desactivan por completo (receta, colocación, menú y crafteo). |
| **Stock Crafter** | `mvn_stock_crafter` · Telar | Igual que el Auto-Crafter, pero salta un Blueprint mientras la red ya tiene 64 de su salida. | Solo Blueprints vanilla. |
| **Slimefun Stock Crafter** | `mvn_sf_stock_crafter` · Bloque de amatista | Igual que el Stock Crafter, con **Blueprints de Slimefun y vanilla**. | Se desactiva igual que el Slimefun Auto-Crafter. |
| **Request Crafter** | `mvn_request_crafter` · Mesa de flechas | Guarda Blueprints vanilla que **solo** se craftean bajo demanda desde un Request Terminal (nunca automáticamente). | Instala Blueprints igual que en un Auto-Crafter. |
| **Slimefun Request Crafter** | `mvn_sf_request_crafter` · Pilar de púrpura | Igual, con Blueprints de Slimefun y vanilla. | — |
| **Request Terminal** | `mvn_request_terminal` · Atril | Lista todo lo que pueden fabricar los Request Crafters de la red y lo craftea bajo demanda, resolviendo cadenas (troncos → tablones → mesa de crafteo) con el stock de la red. | Clic izquierdo 1 lote, shift+clic izquierdo 10, clic derecho 64, shift+clic derecho pide un número por chat. Alterna la entrega a tu inventario o a la red. |
| **Network Crafting Grid** | `mvn_crafting_grid` · Mesa de cartografía | Una mesa de crafteo que saca los ingredientes de la red; la plantilla queda guardada en el bloque. | Clic derecho, monta la plantilla, craftea. |

### 🧰 Herramientas

| Dispositivo | id · bloque | Qué hace | Cómo se usa |
|---|---|---|---|
| **Configuration Wrench** | `mvn_configurator` · ítem (Comparador) | Copia un filtro (plantillas exactas, materiales y modo whitelist/blacklist) de un dispositivo a otro. | Shift+clic derecho en un dispositivo con filtro para copiar, clic derecho en otro para pegar. |
| **Network Rake** | `mvn_rake` · ítem (Arbusto seco) | Desmonta un nodo al instante y te lo devuelve con su estado (filtro, Blueprints, enlace). 250 usos (`rake.uses`). | Clic derecho en un nodo. Rechaza controladores y almacenamientos que aún tengan ítems o fluido. |

### 🔩 Componentes

Piezas intermedias con las que se fabrican los dispositivos base, así ninguna receta de dispositivo
choca con una receta vanilla. Son ítems de mano: no se colocan ni se usan, y ninguna receta vanilla los
acepta. Los Blueprints codificados con las recetas antiguas de los dispositivos ya no valen: vuelve a
codificarlos. Sus recetas están en [Recetas y funciones](Recipes.md).

| Componente | id · ítem | Sirve para fabricar |
|---|---|---|
| **Silicon Wafer** (Oblea de Silicio, ×2) | `mvn_silicon_wafer` · Cristales de prismarina | Network Circuit, Storage Matrix, Blueprint en blanco |
| **Network Circuit** (Circuito de Red, ×2) | `mvn_network_circuit` · Fragmento de prismarina | Controlador, Cable, Terminal, Simple Grabber, Simple Pusher, Vacuum, Purger, Quota Limiter, Monitor, Probe, los dos Recipe Encoders, Configuration Wrench, Container Connector; Logic Processor, Storage Matrix |
| **Logic Processor** (Procesador Lógico) | `mvn_logic_processor` · Caparazón de shulker | Controlador, Auto-Crafter y Slimefun Auto-Crafter, los dos Request Crafters, Request Terminal, Crafting Grid; Quantum Core (×2) |
| **Storage Matrix** (Matriz de Almacenamiento) | `mvn_storage_matrix` · Fragmento de disco | Celda Cuántica T1, Infinity Barrel, Greedy Cell, Quantum Fluid Cell, DRAM Bay, L1 CPU Cache Module |
| **Transfer Coil** (Bobina de Transferencia, ×2) | `mvn_transfer_coil` · Gancho de cuerda | Grabber simple y avanzado, Pusher simple y avanzado, Vacuum, Liquid Pump, Container Connector |
| **Quantum Core** (Núcleo Cuántico) | `mvn_quantum_core` · Fragmento de eco | Terminal Inalámbrico, Wireless Transmitter, Wireless Receiver, Network Router, Quantum Workbench |

### 🐔 GeneticChickengineering

| Dispositivo | id · bloque | Qué hace | Cómo se usa |
|---|---|---|---|
| **Genetic Chicken Sorter** | `mvn_chicken_sorter` · Bala de heno | Máquina dedicada **solo** a los pollos de bolsillo del addon GeneticChickengineering. Lee sus genes y mueve únicamente los pollos que cumplen **todas** sus reglas; cualquier otro ítem se ignora. Hasta 16 pollos por ciclo. | Clic derecho. El menú se lee de arriba abajo: **barra de control** (arrancar/parar, dirección **Push** red → bloque o **Pull** bloque → red, lado, un libro de resumen que dice en palabras simples qué pollos pasan ahora mismo, y ayuda), **productos aceptados** (18 huecos con el ítem propio de cada producto; clic en uno con un pollo de bolsillo en el cursor o shift+clic a un pollo del inventario, clic en un producto para quitarlo; vacía = cualquier producto) y **reglas de genes** agrupadas en nivel (mín/máx; genes recesivos, especies especiales 7-9), genes (fuerza de ADN mínima 0-6, solo genes puros) e identidad (ADN secuenciado/sin secuenciar, adulto/bebé). Cada regla muestra su valor en el nombre y en el tamaño del stack y brilla mientras está activa: izquierdo +1, derecho −1, shift+clic la reinicia. El rango de niveles nunca puede quedar vacío. Fila inferior: vaciar productos, reiniciar reglas, cerrar. **Empieza parado**: actívalo cuando esté configurado. |

Con este addon instalado, cada pollo es un ítem único (lleva su propio ADN). La red ya no fusiona dos
pollos distintos en un solo stack: antes un pollo podía salir con el ADN de otro.

Dispositivos con filtro: Grabbers, Pushers, Vacuum, Purger, Greedy Cell, Transmisor y Receptor.
Todos admiten modo whitelist y blacklist, y en los menús de Grabber/Pusher hacer clic en el botón de
una cara abre el contenedor de esa cara.

---

## 🔀 Cómo se mueven los ítems dentro y entre redes

### 1. Qué pertenece a una red

En cada escaneo el controlador recorre todos los bloques de MultiverseNets conectados, cara con cara.
Una red se escanea justo después de colocar o romper uno de sus nodos; en `network.scan-interval-ticks`
cuando quizá cambió (cargó un chunk suyo, se colocó o rompió a su lado un cable o barril de Slimefun);
y si no, solo cada `network.full-rescan-ticks`. El escaneo:

* nunca carga chunks — los nodos de chunks sin cargar no forman parte de la red hasta que cargan;
* lee cada vecino desde memoria (una búsqueda, sin decodificar nada), así que un escaneo cuesta lo
  mismo en un chunk denso que en uno disperso;
* se detiene en otro controlador (`foreign controller at x,y,z`);
* nunca pasa de un **Grabber** a una Celda Cuántica o un Infinity Barrel: un Grabber que toca uno
  **lo vacía en la red** como a un cofre. Conecta el almacén con cable y será almacenamiento de la red
  (y el Grabber no lo toca);
* se detiene en el terreno que el dueño de la red no puede usar (ver [Protección](#proteccion));
* con Slimefun instalado, también atraviesa bloques de Slimefun cuyo id contiene `CABLE` o `BRIDGE`
  y suma al almacenamiento los **barriles de Slimefun** que toque.

No hay estado por nodo del tipo "en qué red estoy": la topología se reconstruye de cero en cada
escaneo, así que un nodo nunca puede apuntar a una red que ya no existe.

### 2. Los almacenamientos internos y su orden

El almacenamiento de ítems de una red es la suma de cinco almacenamientos internos. Todo depósito —
de un grabber, el vacuum, el terminal, un resultado de crafteo o el puente inalámbrico — primero
consulta los **Quota Limiters** y luego llena en este orden:

| # | A dónde van los ítems | Condición |
|---|---|---|
| 1 | **Greedy Cells** | su filtro coincide, o ya guardan ese ítem |
| 2 | **Módulos de memoria** (DRAM Bays) | ya guardan ese tipo de ítem |
| 3 | **Barriles de Slimefun** | ya guardan ese tipo de ítem |
| 4 | **Celdas Cuánticas / Infinity Barrels** | ya guardan ese tipo de ítem |
| 5 | **Módulos de memoria** (DRAM Bays) | espacio libre, tipo nuevo |
| 6 | **Barriles de Slimefun** | vacíos |
| 7 | **Celdas Cuánticas / Infinity Barrels** | vacías (la celda adopta el tipo) |
| 8 | **Greedy Cells sin filtro** | desbordamiento general |
| 9 | **Contenedores enlazados por un Container Connector** | primero sobre stacks del mismo ítem, luego ranuras vacías |

Lo que no cabe vuelve a quien lo depositó (nunca se borra).

Las retiradas leen en este orden: módulos de memoria → Celdas Cuánticas / Infinity Barrels →
barriles de Slimefun → Greedy Cells → contenedores enlazados. Pushers, terminales, crafteo y la API pueden sacar de las Greedy
Cells, pero una Greedy Cell siempre conserva **1 unidad** de cada ítem definido en su filtro (su
filtro interno). Un Pusher que tiene el ítem en su **whitelist** lo libera: la Greedy Cell pasa todo
al resto del almacenamiento y deja de tomarlo mientras ese Pusher exista. La succión de la propia
Greedy Cell y el puente inalámbrico nunca sacan de Greedy Cells.

Una retirada devuelve siempre **un solo** tipo de ítem (el primero que coincide). Un pusher con una
whitelist de varios ítems hace una retirada por ítem, por turnos, dentro del mismo ciclo.

### 3. Un ciclo, paso a paso

Cada 5 ticks el ticker ejecuta esto por red (cada familia con su intervalo configurable):

| Intervalo | Dispositivo | Por dispositivo |
|---|---|---|
| transfer (5 t) | Grabber / Advanced Grabber | Hasta 128 / 1.024 de un tipo de la primera cara que dé algo. Si la red rechaza parte, primero se ofrece a los Pushers cuyo filtro lo acepta; lo que sigue sobrando **vuelve a las ranuras de donde salió** (solo de salida, nunca a la entrada de una máquina) y el grabber prueba el **siguiente ítem** en el mismo ciclo. Solo si no puede volver espera en el **búfer de tránsito** del grabber (el grabber se pausa hasta vaciarlo; el búfer sobrevive a romper el bloque). |
| transfer | DRAM Unloader | Mueve hasta 4.096 ítems y 64.000 mB de sus tarjetas a la red; lo que no cabe se queda en la tarjeta. |
| transfer | DRAM Loader | Mientras está iniciado, saca hasta 4.096 de su ítem objetivo (o 64.000 mB de su fluido) hacia su tarjeta; se para en la cantidad elegida o cuando la tarjeta está llena. |
| transfer | Pusher / Advanced Pusher | Solo con un contenedor al lado: saca hasta 128 / 1.024 ítems (una whitelist de varios ítems, por turnos) y los mete en los contenedores vecinos con las reglas de arriba; lo que no cabe vuelve a la red, o espera en el búfer de tránsito del pusher si la red se llenó entretanto (se reintenta primero en el siguiente ciclo). |
| transfer | Genetic Chicken Sorter | Hasta 16 pollos que cumplan sus reglas, en el sentido elegido (push/pull). |
| transfer | Greedy Cell | Extrae hasta 512 ítems coincidentes, empuja hasta 256 a contenedores vecinos que no son de la red. |
| transfer | Purger | Borra hasta 128 ítems coincidentes (solo con filtro). |
| transfer | Wireless Receiver / Transmitter | Trae / envía hasta 128 ítems coincidentes por el puente (ver abajo). |
| transfer | Liquid Pump | Drena un bloque fuente (1.000 mB), solo si cabe entero. |
| vacuum (10 t) | Vacuum | Recoge los ítems del suelo dentro del radio. |
| craft (20 t) | Auto-Crafter / Slimefun Auto-Crafter | Intenta una vez cada Blueprint instalado. |
| craft (20 t) | Stock Crafter / Slimefun Stock Crafter | Igual, pero salta un Blueprint mientras la red tiene 64 de su salida. |

Los grabbers y pushers inactivos se relajan: tras no encontrar nada solo comprueban uno de cada tres
ciclos, y tras 30 ciclos inactivos uno de cada seis (1,5 s con el intervalo por defecto), hasta que algo
vuelve a moverse, así mil dispositivos inactivos casi no cuestan. Un Purger que no encontró nada que
borrar no vuelve a mirar hasta que cambie algo en la red (o pasen 5 s), así un ítem nuevo se purga
igual en el siguiente ciclo.

### 4. Entre redes: el puente inalámbrico

Dos redes nunca se fusionan por el aire. La única forma de que los ítems crucen es un enlace
**Transmisor / Receptor**, y mueve ítems el extremo que guarda el enlace:

```
 Red A                                             Red B
 [Controlador]-[Celdas]-[Transmisor]  ~~~~~~~~~~  [Receptor]-[Celdas]-[Controlador]

 Receptor enlazado al Transmisor:  B trae de A lo que pasa el filtro del RECEPTOR
 Transmisor enlazado al Receptor:  A envía a B lo que pasa el filtro del TRANSMISOR
```

* **Enlace**: shift+clic derecho a un Transmisor colocado con un Receptor en la mano (el receptor
  trae), o a un Receptor colocado con un Transmisor en la mano (el transmisor envía). Enlaza ambos
  para un intercambio en los dos sentidos.
* **El filtro está en el extremo que mueve**: whitelist o blacklist, plantillas exactas o materiales.
  **Una whitelist vacía no mueve nada**; una blacklist vacía lo mueve todo.
* **El filtro del otro extremo también cuenta**: si el extremo pasivo tiene filtro (entradas, o modo
  blacklist), un ítem solo cruza si pasa **los dos**. Ningún extremo anula al otro; un extremo pasivo
  sin tocar (whitelist vacía) no restringe.
* Hasta 128 ítems de un tipo por ciclo y por dispositivo enlazado. **Nunca se vacían Greedy Cells.**
* Funciona a cualquier distancia y entre mundos, pero solo mientras el chunk del otro extremo esté
  cargado.
* Ambos extremos pasan la comprobación de protección, cada uno con el dueño de su propia red.
* Si el destino no admite los ítems vuelven al origen; si el origen tampoco los admite caen junto al
  dispositivo que los movió — nunca al vacío.
* El menú del Receptor tiene un botón que abre el terminal de **A**, así puedes usar a mano el
  almacenamiento de A desde la base de B (solo si tienes acceso al terreno de A).

<a id="buses-compartidos"></a>
### 5. Buses compartidos: dos controladores en los mismos cables

Si dos controladores acaban conectados (un cable que toca a ambos), cada uno forma su propia red y
ambas incluyen los cables y dispositivos intermedios. `/mvnets doctor`, la Probe y el holograma lo
reportan como `foreign controller at x,y,z`. Mientras dure:

* **Cada dispositivo compartido trabaja una sola vez por ciclo**: se asigna a la primera de las dos
  redes (orden estable por mundo y posición del controlador). Antes cada grabber, pusher, purgador,
  bomba y crafter compartido trabajaba dos veces por ciclo.
* Las celdas compartidas se ven desde ambos terminales.
* Los DRAM Bays compartidos se ven desde ambas redes, igual que las celdas. Un módulo recuperado de un
  controlador antiguo espera en el Terminal de esa red.

Lo limpio es tener un controlador por red, y usar un par Transmisor/Receptor si de verdad quieres que
dos redes intercambien ítems.

### 6. Fluidos

El almacenamiento de fluidos es aparte: lo forman las Quantum Fluid Cells y los Fluid DRAM Modules
(en DRAM Bays), y solo lo mueven la Liquid Pump, la página de fluidos del Terminal, su ranura de
entrada y los clics directos a una celda de fluidos. Un depósito llena primero las celdas que ya
tienen ese fluido, luego los Fluid DRAM y por último las celdas vacías. Los depósitos son **todo o nada**: un cubo, una botella o un bloque fuente solo
se consume si cabe su volumen entero, así una red casi llena nunca se queda con el fluido y el cubo.

Todos los crafters, el Request Terminal y la Crafting Grid usan el agua, la lava, la leche y la miel
guardadas en recetas que piden un cubo lleno o una botella de miel: primero los reales, luego 1.000 mB
por cubo o 250 mB por botella. Un cubo o una botella real vuelve vacío a la red; si no cabe, cae junto
al controlador (en la Crafting Grid y el Request Terminal va a tu inventario).

### 7. No se pierde nada, no se duplica nada

* Romper un nodo guarda su estado en el ítem (carga de la celda, filtros, cara, búfer de tránsito,
  Blueprints, plantilla, enlace del puente, limitador, fluido, filtro de la bomba, reglas del
  clasificador de pollos) y colocarlo lo restaura. El Rake hace lo mismo. Un DRAM Bay suelta cada uno de
  sus módulos aparte, con todo su stock dentro.
* Los pushers nunca dejan más de un stack en una ranura y nunca meten nada en otro nodo de la red.
* Las tolvas no pueden tocar ningún dispositivo.
* Todos los menús tienen protección anti-dupe y devuelven al cerrar lo que quede en ranuras reales.
* El crafteo es todo o nada, también cuando solo cabe parte del resultado.
* Los nodos son inmunes a pistones y explosiones.

---

<a id="almacenamiento"></a>
## 💾 Almacenamiento y rendimiento

Cada dispositivo colocado guarda su estado (filtros, carga, reglas, enlaces…) en **archivos de región
dentro de la carpeta del mundo**: `<mundo>/multiversenets/r.<rx>.<rz>.mvn`, un archivo por cada
32×32 chunks, como los archivos de región del propio Minecraft. No se escribe nada en el chunk.

* **Sin límite por chunk.** Un chunk admite todos los cables y dispositivos que quepan en él. El
  guardado del propio chunk no cambia, así que una construcción densa nunca hace pesado guardar o
  cargar un chunk.
* **Los cables casi no cuestan nada.** Un nodo en su estado por defecto — todos los cables, todo
  dispositivo que nadie configuró — guarda solo su tipo y su posición (20 bytes). Solo los
  dispositivos configurados guardan su estado completo.
* **Fuera del hilo principal.** Una región se lee en segundo plano en cuanto carga uno de sus chunks.
  Solo se escriben las regiones que cambiaron: cada `storage.autosave-seconds` (30 s), con
  `/save-all`, con `/mvnets save` y al apagar. El autoguardado reparte su trabajo del hilo principal
  en varios ticks (como mucho 2 ms por tick), así un mundo con mucha actividad nunca cuesta un tick
  largo. Cada escritura va a un archivo temporal que reemplaza
  al viejo de un solo movimiento, así un crash deja el archivo viejo o el nuevo, nunca mitad y mitad.
* **En memoria solo mientras se usa.** Una región sigue cargada mientras alguno de sus chunks con
  dispositivos lo esté, y se suelta después de guardarla.
* **Un archivo dañado nunca detiene el servidor.** Un archivo cuya suma de comprobación falla se
  renombra a `.corrupt-<hora>` (se conserva para inspeccionarlo) y esa región empieza vacía.
* **Los datos viajan con el mundo.** Copiar o respaldar la carpeta del mundo conserva sus redes.
* **Migración automática.** Los chunks escritos por la 5.2 o anteriores sacan sus datos del chunk la
  primera vez que cargan tras actualizar; no hay que hacer nada. La migración es de ida: un jar 5.2
  ya no vería esos dispositivos.

---

<a id="proteccion"></a>
## 🛡️ Protección de terrenos

Compatibles: ProtectionStones, WorldGuard, Lands, Towny, GriefPrevention (más islas de BentoBox para
el acceso de jugadores).

* El **Controlador recuerda quién lo colocó**; ese jugador es el dueño de la red. Los controladores
  anteriores a esto adoptan como dueño al primer jugador que tenga permiso para abrirlos.
* El escaneo no extiende la red por terreno que su dueño no pueda usar, y **se comprueba cada bloque
  que una red lee o escribe** — grabbers, pushers, desvío a pushers, greedy cells, vacuum, bomba y
  ambos extremos del puente inalámbrico, en los dos sentidos.
* Los jugadores no pueden abrir dispositivos en terreno protegido ajeno
  (`multiversenets.protection.bypass` y `multiversenets.admin` se lo saltan). Eso incluye abrir una
  red remota desde un Receptor.
* Salidas: `protection.exempt-worlds`, `protection.exempt-locations` y
  `protection.block-network-linking: false`.

## 🍳 Recetas (mesa de crafteo)

Cada dispositivo se fabrica en una mesa de crafteo 3×3 estándar. `·` marca un hueco vacío. La lista
completa con la función de cada ítem está en [Recetas y funciones](Recipes.md).

Los dispositivos base se fabrican con seis **componentes** (Silicon Wafer, Network Circuit, Logic
Processor, Storage Matrix, Transfer Coil, Quantum Core), que van primero. Cuando una receta pide **un
componente u otro dispositivo** (Network Circuit, celda anterior, módulo anterior, cable, celda de
fluidos, DRAM Bay, Advanced Pusher…), tiene que ser ese ítem: el material simple (fragmento de
prismarina, terracota, lingote de cobre, vidrio…) no vale. Las mejoras de celdas y de módulos conservan su carga; cualquier otra receta rechaza
un dispositivo que aún guarde algo, así nada se pierde crafteando. Y ningún dispositivo sirve como
ingrediente de una receta vanilla (un Terminal Inalámbrico ya no se gasta como Estrella del Nether). Los cuatro dispositivos
de Slimefun (Slimefun Recipe Encoder, Slimefun Auto-Crafter, Slimefun Stock Crafter, Slimefun Request Crafter) solo tienen
receta mientras la sección `slimefun-machines` de `config.yml` las tenga activadas (por defecto).

| Dispositivo | Cuadrícula (3×3) | Ingredientes |
|---|---|---|
| Silicon Wafer ×2 | <pre>· Q ·<br/>Q S Q<br/>· Q ·</pre> | Q = Cuarzo · S = Arena |
| Network Circuit ×2 | <pre>R G R<br/>W I W<br/>R G R</pre> | R = Redstone · G = Pepita de oro · W = Silicon Wafer · I = Lingote de hierro |
| Logic Processor | <pre>Q C Q<br/>C R C<br/>Q C Q</pre> | Q = Cuarzo · C = Network Circuit · R = Bloque de redstone |
| Storage Matrix | <pre>I W I<br/>C D C<br/>I W I</pre> | I = Lingote de hierro · W = Silicon Wafer · C = Network Circuit · D = Diamante |
| Transfer Coil ×2 | <pre>K R K<br/>R I R<br/>K R K</pre> | K = Lingote de cobre · R = Redstone · I = Lingote de hierro |
| Quantum Core | <pre>A D A<br/>P E P<br/>A D A</pre> | A = Fragmento de amatista · D = Diamante · P = Logic Processor · E = Perla de ender |
| Controlador | <pre>I P I<br/>C N C<br/>I P I</pre> | I = Bloque de hierro · P = Logic Processor · C = Network Circuit · N = Estrella del Nether |
| Cable ×16 | <pre>G G G<br/>G C G<br/>G G G</pre> | G = Vidrio · C = Network Circuit |
| Cable de color ×4 (16 colores) | <pre>· C ·<br/>C D C<br/>· C ·</pre> | C = Cable de red (de cualquier color) · D = Tinte del color |
| Terminal | <pre>G C G<br/>E B E<br/>G C G</pre> | G = Vidrio · C = Network Circuit · E = Perla de ender · B = Faro |
| Celda T1 | <pre>G G G<br/>G M G<br/>G G G</pre> | G = Vidrio · M = Storage Matrix |
| Celda Tn+1 | <pre>D D D<br/>D P D<br/>D D D</pre> | D = Diamante · P = Celda anterior (con o sin carga; la conserva) |
| Simple Grabber | <pre>I T I<br/>O C O<br/>I T I</pre> | I = Lingote de hierro · T = Transfer Coil · O = Observador · C = Network Circuit |
| Simple Pusher | <pre>I T I<br/>D C D<br/>I T I</pre> | I = Lingote de hierro · T = Transfer Coil · D = Soltador · C = Network Circuit |
| Network Vacuum | <pre>S T S<br/>T H T<br/>S C S</pre> | S = Hilo · T = Transfer Coil · H = Tolva · C = Network Circuit |
| Auto-Crafter | <pre>R C R<br/>I P I<br/>R C R</pre> | R = Redstone · C = Mesa de crafteo · I = Lingote de hierro · P = Logic Processor |
| Stock Crafter | <pre>R K R<br/>K A K<br/>R L R</pre> | R = Redstone · K = Comparador · A = Auto-Crafter · L = Telar |
| Terminal Inalámbrico | <pre>· Q ·<br/>P N P<br/>· C ·</pre> | Q = Quantum Core · P = Perla de ender · N = Estrella del Nether · C = Brújula |
| Network Monitor | <pre>G G G<br/>K C K<br/>G G G</pre> | G = Panel de vidrio · K = Comparador · C = Network Circuit |
| Wireless Transmitter | <pre>I R I<br/>R C R<br/>I Q I</pre> | I = Lingote de hierro · R = Bloque de redstone · C = Conducto · Q = Quantum Core |
| Wireless Receiver | <pre>I P I<br/>P L P<br/>I Q I</pre> | I = Lingote de hierro · P = Perla de ender · L = Lámpara de redstone · Q = Quantum Core |
| Greedy Cell | <pre>G H G<br/>H S H<br/>G M G</pre> | G = Lingote de oro · H = Tolva · S = Bloque de slime · M = Storage Matrix |
| Advanced Grabber | <pre>T P T</pre> | T = Transfer Coil · P = Pistón pegajoso |
| Advanced Pusher | <pre>T P T</pre> | T = Transfer Coil · P = Pistón |
| Recipe Encoder | <pre>K P K<br/>C S C<br/>K P K</pre> | K = Saco de tinta · P = Papel · C = Network Circuit · S = Mesa de herrería |
| Network Crafting Grid | <pre>C R C<br/>R G R<br/>C P C</pre> | C = Mesa de crafteo · R = Redstone · G = Mesa de cartografía · P = Logic Processor |
| Blueprint ×4 | <pre>P P P<br/>P W P<br/>P B P</pre> | P = Papel · W = Silicon Wafer · B = Tinte azul |
| Configuration Wrench | <pre>I · I<br/>· C ·<br/>· I ·</pre> | I = Lingote de hierro · C = Network Circuit |
| Network Rake | <pre>D · D<br/>· S ·<br/>· S ·</pre> | D = Arbusto seco · S = Palo |
| Network Purger | <pre>I L I<br/>L H L<br/>I C I</pre> | I = Lingote de hierro · L = Bloque de magma · H = Tolva · C = Network Circuit |
| Network Probe | <pre>· A ·<br/>A S A<br/>· C ·</pre> | A = Fragmento de amatista · S = Catalejo · C = Network Circuit |
| Quantum Workbench | <pre>D Q D<br/>D C D<br/>D D D</pre> | D = Diamante · Q = Quantum Core · C = Mesa de crafteo |
| Infinity Barrel | <pre>N M N<br/>D B D<br/>N D N</pre> | N = Lingote de netherita · M = Storage Matrix · D = Bloque de diamante · B = Barril |
| Container Connector | <pre>I N I<br/>C T C<br/>I N I</pre> | I = Lingote de hierro · N = Network Circuit · C = Cofre · T = Transfer Coil |
| Network Router | <pre>· L ·<br/>· C ·<br/>· Q ·</pre> | L = Pararrayos · C = Cable de Red · Q = Quantum Core |
| L1 CPU Cache | <pre>C R C<br/>R M R<br/>C R C</pre> | C = Lingote de cobre · R = Redstone · M = Storage Matrix |
| L2 CPU Cache | <pre>G L G<br/>L P L<br/>G L G</pre> | G = Lingote de oro · L = Lapislázuli · P = L1 CPU Cache Module (conserva sus ítems) |
| L3 CPU Cache | <pre>D A D<br/>A P A<br/>D A D</pre> | D = Diamante · A = Fragmento de amatista · P = L2 CPU Cache Module |
| DRAM Module | <pre>N E N<br/>E P E<br/>N E N</pre> | N = Lingote de netherita · E = Ojo de ender · P = L3 CPU Cache Module |
| Quantum Cache Matrix | <pre>N S N<br/>S P S<br/>N S N</pre> | N = Bloque de netherita · S = Estrella del Nether · P = DRAM Memory Module |
| DRAM Bay | <pre>I M I<br/>R C R<br/>I Q I</pre> | I = Lingote de hierro · M = Storage Matrix · R = Redstone · C = Bloque de cobre · Q = Cuarzo |
| Fluid DRAM Module | <pre>D B D<br/>F E F<br/>D B D</pre> | D = Diamante · B = Cubo · F = Quantum Fluid Cell (vacía) · E = Ojo de ender |
| Genetic Chicken Sorter | <pre>F E F<br/>C P C<br/>F E F</pre> | F = Pluma · E = Huevo · C = Comparador · P = Advanced Pusher |
| Slimefun Recipe Encoder | <pre>E P E<br/>C B C<br/>E P E</pre> | E = Perla de ender · P = Papel · C = Network Circuit · B = Mesa de encantamientos |
| Network Quota Limiter | <pre>R K R<br/>T C T<br/>R K R</pre> | R = Redstone · K = Comparador · T = Diana · C = Network Circuit |
| Quantum Fluid Cell | <pre>G B G<br/>G M G<br/>G L G</pre> | G = Vidrio · B = Cubo · M = Storage Matrix · L = Bloque de lapislázuli |
| Liquid Pump | <pre>· G ·<br/>P B P<br/>· T ·</pre> | G = Vidrio tintado de azul · P = Pistón · B = Cubo · T = Transfer Coil |
| Request Terminal | <pre>G L G<br/>C P C<br/>G G G</pre> | G = Vidrio · L = Atril · C = Mesa de crafteo · P = Logic Processor |
| Network Status Light | <pre>R G R<br/>L P D<br/>R C R</pre> | R = Redstone · G = Piedra luminosa · L = Tinte lima · P = Network Probe · D = Tinte rojo · C = Cable de Red |
| DRAM Unloader | <pre>I H I<br/>R B R<br/>I C I</pre> | I = Lingote de hierro · H = Tolva · R = Redstone · B = DRAM Bay · C = Cable de Red |
| DRAM Loader | <pre>I D I<br/>K B K<br/>I R I</pre> | I = Lingote de hierro · D = Soltador · K = Comparador · B = DRAM Bay · R = Bloque de redstone |
| Quota Manager | <pre>R K R<br/>P M P<br/>R L R</pre> | R = Redstone · K = Comparador · P = Papel · M = Network Monitor · L = Network Quota Limiter |
| Request Crafter | <pre>R C R<br/>L P L<br/>R C R</pre> | R = Redstone · C = Mesa de crafteo · L = Atril · P = Logic Processor |
| Slimefun Auto-Crafter | <pre>E C E<br/>I P I<br/>E C E</pre> | E = Perla de ender · C = Obsidiana llorosa · I = Lingote de hierro · P = Logic Processor |
| Slimefun Stock Crafter | <pre>E K E<br/>K A K<br/>E B E</pre> | E = Perla de ender · K = Comparador · A = Slimefun Auto-Crafter · B = Bloque de amatista |
| Slimefun Request Crafter | <pre>E C E<br/>L P L<br/>E C E</pre> | E = Perla de ender · C = Pilar de púrpura · L = Atril · P = Logic Processor |

## ⌨️ Comandos

| Comando | Descripción | Permiso |
|---|---|---|
| `/mvnets help` | Lista de comandos | `multiversenets.use` |
| `/mvnets info` | Versión del plugin | `multiversenets.use` |
| `/mvnets devices` | Lista todos los ids de dispositivo | `multiversenets.use` |
| `/mvnets guide [en\|es]` | Abre el menú de la guía: cada dispositivo con su receta, qué hace y cómo se usa, más cómo funcionan las redes. Botón para cambiar entre inglés y español | `multiversenets.use` |
| `/mvnets give <id> [n]` | Da un dispositivo | `multiversenets.admin` |
| `/mvnets doctor` | Reescanea y diagnostica todas las redes (y dice si la integración con Slimefun está activa) | `multiversenets.admin` |
| `/mvnets stats` | Estadísticas globales, incluido el almacenamiento de nodos (regiones en memoria, en disco y pendientes de guardar) | `multiversenets.admin` |
| `/mvnets inspect` | Inspecciona el bloque que miras (tipo, red, contenido, filtro) | `multiversenets.admin` |
| `/mvnets repair` | Fuerza un reescaneo de la red que miras | `multiversenets.admin` |
| `/mvnets recipes` | Vuelve a registrar y desbloquear todas las recetas | `multiversenets.admin` |
| `/mvnets save` | Guarda ya los archivos de región de nodos en vez de esperar al autoguardado | `multiversenets.admin` |
| `/mvnets reload` | Recarga la configuración, los proveedores de protección y las recetas | `multiversenets.admin` |

<a id="configuracion"></a>
## ⚙️ Configuración

Las claves más relevantes de `config.yml` (cada una está documentada en el propio archivo, en inglés y
español):

| Clave | Por defecto | Efecto |
|---|---|---|
| `network.scan-interval-ticks` | 20 | Separación mínima entre reescaneos de una red que quizá cambió |
| `network.full-rescan-ticks` | 600 | Reescaneo completo periódico de una red intacta |
| `network.max-nodes` | 16384 | Nodos máximos por red |
| `storage.autosave-seconds` | 30 | Intervalo del guardado en segundo plano de los archivos de región de nodos |
| `network.op-interval-ticks.transfer` / `vacuum` / `craft` | 5 / 10 / 20 | Intervalos de cada familia de operaciones |
| `transfer.items-per-op` | 128 | Ítems por operación de Grabber/Pusher/Purger/puente |
| `transfer.ht-multiplier` | 8 | Multiplicador de los Grabbers/Pushers avanzados |
| `transfer.module-items-per-op` | 4096 | Ítems que mueve un DRAM Loader / Unloader por ciclo |
| `transfer.module-fluid-per-op` | 64000 | Fluido (mB) que mueve un DRAM Loader / Unloader por ciclo |
| `cells.capacities` | 65.536 … 2.000.000.000 | Capacidad por nivel de celda |
| `virtual-cache.tier-1` … `tier-5` | 2.048 … 524.288 | Capacidad de cada nivel de módulo de memoria de ítems |
| `greedy.capacity` / `barrel.capacity` | 262.144 / 2.000.000.000 | Capacidad de Greedy Cell / Infinity Barrel |
| `fluids.cell-capacity-mb` | 64.000 | Capacidad de la celda de fluidos |
| `fluids.dram-capacity-mb` | 512.000 | Capacidad total de un Fluid DRAM Module |
| `vacuum.radius` | 4.0 | Radio del vacuum |
| `crafter.max-recipes` | 18 | Blueprints por crafter |
| `wireless.local-range-without-router` | 64 | Alcance del Terminal Inalámbrico sin Router |
| `wireless.combat-cooldown-seconds` | 10 | Bloqueo del Terminal Inalámbrico tras combate |
| `compat.slimefun` | true | Integración con máquinas, cables y barriles de Slimefun |
| `slimefun-machines.enabled` | true | Interruptor general de las máquinas de Slimefun (codificador, Auto-Crafter, Stock Crafter, Request Crafter): apagado = sin receta, no se pueden colocar, sin menú, sin trabajo |
| `slimefun-machines.encoder` / `slimefun-machines.crafters` | true | Cada máquina de Slimefun por separado (las claves antiguas `sf-encoder.enabled` / `sf-crafter.enabled` siguen funcionando) |
| `blocked-worlds` | [] | Mundos donde no se pueden colocar dispositivos |
| `protection.*` | — | Ver [Protección](#proteccion) |

## 🧹 Traído de Networks

Lo que tenían las cuatro variantes de Networks y faltaba aquí, elegido por utilidad real:

* **Network Purger** — descarta de la red lo que pase su filtro. Sin algo así una red se atasca sola
  con los residuos de las máquinas. **Sin filtro no borra nada**, a propósito.
* **Network Probe** — clic derecho en un bloque (sea nodo o no) y te dice a qué red pertenece, cuántos
  nodos tiene y dónde está su controlador.

## 🔗 Integración con Slimefun (opcional)

MultiverseNets **no depende de Slimefun**. Si está instalado se detecta al arrancar (tanto el fork de
DrakesCraft como el original) y, con `compat.slimefun: true`:

* Grabbers, Pushers, Greedy Cells y crafters trabajan con **máquinas de Slimefun** como con un cofre,
  usando solo las ranuras que la máquina declara de entrada y salida.
* Al insertar se sigue la regla de la propia máquina, como en Networks: cada inserción rellena
  las ranuras que ya tienen el ítem y abre **como mucho una ranura nueva**. Máquinas como la
  Electric Smeltery o la Heated Pressure Chamber solo aceptan un ítem en la ranura que ya lo
  tiene, así cada ingrediente queda en **un solo stack** y las demás ranuras quedan libres para
  los otros ingredientes. Las máquinas normales siguen llenando todas sus ranuras, una por ciclo.
* Los bloques de Slimefun cuyo id contiene `CABLE` o `BRIDGE` conducen una red de MultiverseNets, y
  los barriles de Slimefun que la toquen pasan a formar parte de su almacenamiento.
* El codificador y los crafters de Slimefun quedan disponibles.

Sin Slimefun el puente queda inerte y nada más cambia. `/mvnets doctor` dice en su primera línea si la
integración está activa.

## 🤝 Convivencia con Networks

**Ambos plugins pueden estar instalados a la vez.** Sus identificadores nunca chocan:

| | MultiverseNets | NetworksV6-Drake |
|---|---|---|
| Nombre del plugin | `MultiverseNets` | `NetworksV6-Drake` |
| Clase principal | `com.chagui68.multiversenets.…` | `io.github.sefiraat.networks.…` |
| Comando | `/mvnets` | `/networks` |
| Permisos | `multiversenets.*` | `networks.*` |
| Ítems | propios, por PDC, con recetas vanilla | los de Slimefun (`NTW_*`) |

Networks no registra recetas vanilla (las suyas van por la mesa de Slimefun), así que las 66 de aquí
tampoco chocan. Cinco tests en `NetworksCoexistenceTest` fijan los identificadores, porque lo que
rompe la convivencia es un identificador renombrado sin querer, no el código.

**Interacciones a tener en cuenta** con la integración de Slimefun activa: un Grabber de
MultiverseNets puede sacar de un bloque de Networks (es un ítem de Slimefun con su propio menú), y un
bloque de Networks cuyo id contiene `CABLE` o `BRIDGE` (p. ej. `NTW_BRIDGE`) conduce una red de
MultiverseNets. Si prefieres que cada red se quede con lo suyo:

```yaml
compat:
  slimefun: false
```

## 🔍 En qué se diferencia de Networks

| | Networks (addon de Slimefun) | MultiverseNets |
|---|---|---|
| Dependencias | Slimefun + su cadena | Ninguna, solo la API de Paper |
| Pertenencia a la red | Cada nodo guarda su raíz | Se recalcula por BFS desde el controlador |
| Nodos huérfanos | Posibles | **Estructuralmente imposibles**: cada escaneo reconstruye la topología |
| Diagnóstico | Añadido después (`/networks doctor`) | `/mvnets doctor`, Probe, Monitor, holograma |
| Ticker | El ciclo de Slimefun | Propio, con intervalos por operación en la config |
| Datos de nodos | El BlockStorage de Slimefun | Archivos de región propios en la carpeta del mundo, guardados fuera del hilo principal; cables y dispositivos sin configurar solo guardan su tipo |

El precio es que escanear cuesta un BFS sobre hasta `max-nodes` bloques: trabajo predecible y
acotado a cambio de no tener estado que se pueda corromper. Solo corre cuando algo pudo cambiar, más
una vez cada `full-rescan-ticks` para recoger lo que ningún evento avisa (reclamos de tierra, bloques
editados por otros plugins).

## 🛠️ Compilación

```bash
mvn clean package
```

Eso genera el jar de publicación (API 1.21.11, bytecode de Java 21, funciona en 1.21.11, 26.1 y
26.2). Para comprobar el código contra las APIs nuevas (necesita JDK 25):

```bash
mvn -P api-26.1 clean compile
mvn -P api-26.2 clean compile
```

El jar se genera en `target/MultiverseNets-v<versión>.jar`.

## 📋 Compatibilidad

| Parámetro | Requisito |
|---|---|
| **Servidor** | Paper / Purpur **1.21.11**, **26.1** (26.1 – 26.1.2) y **26.2** — el mismo jar para las tres |
| **Java** | El que pida tu servidor: Java 21 en 1.21.11, Java 25 en 26.1 y 26.2 |

Cómo se comprueba cada versión antes de publicar (`.github/workflows/verify.yml`):

| Versión | Comprobación |
|---|---|
| 1.21.11 | El jar se compila contra esta API y toda la suite de tests corre sobre ella. |
| 26.1 | El mismo código compila contra la API de Paper 26.1.2 (`mvn -P api-26.1 clean compile`, JDK 25). |
| 26.2 | El mismo código compila contra la API de Paper 26.2 (`mvn -P api-26.2 clean compile`, JDK 25). |

El servidor de tests (MockBukkit) solo existe para 1.21, así que en 26.x la comprobación es que cada
llamada del plugin existe allí; nada de lo que usa está marcado para borrarse en esas versiones.
| **Dependencias** | Ninguna (Slimefun y los plugins de protección son opcionales) |

> **No es compatible con Folia.** El ticker de red, el escaneo de topología y todos los menús corren
> en el planificador global de Paper y asumen que el hilo principal es dueño de los bloques que
> tocan. Instálalo en Paper o Purpur.

## 📜 Licencia

Este proyecto está licenciado bajo los términos de la **GNU General Public License Version 3 (GPL-3.0)**. Consulta el archivo [LICENSE](../LICENSE) para más detalles.

---
