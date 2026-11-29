package com.chagui68.multiversenets;

import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.PluginCommand;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * [EN] DrakesMultiverse (Drakes-Suites 26.x) declares /mvnets too and, in older builds, leaves it
 * without an executor when this plugin is installed: it only prints its usage line. Whichever
 * plugin enabled first owned the label, so on a 26.2 server /mvnets "did nothing". There is only
 * one label: no /mvn or other alias.
 *
 * [ES] DrakesMultiverse (Drakes-Suites 26.x) tambien declara /mvnets y, en versiones viejas, lo deja
 * sin ejecutor si este plugin esta instalado: solo imprime su uso. El que se habilitaba primero se
 * quedaba la etiqueta, asi que en un servidor 26.2 /mvnets "no hacia nada". Hay una sola etiqueta:
 * ni /mvn ni otro alias.
 */
class CommandLabelsTest {

    private ServerMock server;

    @AfterEach
    void tearDown() {
        MockBukkit.unmock();
    }

    @Test
    void takesBackLabelsAnotherPluginRegisteredFirst() {
        server = MockBukkit.mock();
        Command suite = new Command("mvnets") {
            @Override
            public boolean execute(CommandSender sender, String label, String[] args) {
                return false;
            }
        };
        Map<String, Command> known = server.getCommandMap().getKnownCommands();
        known.put("mvnets", suite);

        MultiverseNets plugin = MockBukkit.load(MultiverseNets.class);
        PluginCommand ours = plugin.getCommand("mvnets");

        assertNotNull(ours);
        assertSame(ours, known.get("mvnets"));
        assertTrue(ours.getAliases().isEmpty());
        assertNull(known.get("mvn"));
    }

    @Test
    void answersTheSuiteSubcommandsInfoAndDevices() {
        server = MockBukkit.mock();
        MockBukkit.load(MultiverseNets.class);
        PlayerMock player = server.addPlayer();

        assertTrue(server.dispatchCommand(player, "mvnets info"));
        assertTrue(player.nextMessage().contains("MultiverseNets v"));
        assertTrue(server.dispatchCommand(player, "mvnets devices"));
        assertTrue(player.nextMessage().contains("mvn_controller"));
    }
}
