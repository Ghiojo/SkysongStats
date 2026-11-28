package org.skysongdev.skysongstats.commands.profile;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.command.Command;
import org.bukkit.event.EventHandler;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.command.ConsoleCommandSenderMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;
import org.skysongdev.skysongstats.OfflineSkysongStats;
import org.skysongdev.skysongstats.SkysongStats;
import org.skysongdev.skysongstats.api.CharacterId;
import org.skysongdev.skysongstats.api.event.ProfileDeleteEvent;
import org.skysongdev.skysongstats.Utils.CharacterManager;
import org.skysongdev.skysongstats.Utils.ProfileManager;
import org.skysongdev.skysongstats.database.CharacterProfile;
import org.skysongdev.skysongstats.database.SetupProfile;
import org.skysongdev.skysongstats.storage.ProfileKey;
import org.skysongdev.skysongstats.database.ProfileIndex;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** /profile messages come from messages.yml. Only paths that do not write to the database are run. */
class ProfileCommandTest {
    private ProfileCommand profile;
    private Command command;
    private PlayerMock alice;
    private SkysongStats plugin;

    @BeforeEach
    void setUp() {
        ServerMock server = MockBukkit.mock();
        plugin = OfflineSkysongStats.load();
        HandlerList.unregisterAll(plugin);
        profile = new ProfileCommand();
        command = plugin.getCommand("profile");
        alice = server.addPlayer("Alice");
        String uuid = alice.getUniqueId().toString();
        plugin.getStatService().createCharacter(new ProfileKey(alice.getUniqueId(), "Default"));
        plugin.getStatService().createCharacter(new ProfileKey(alice.getUniqueId(), "Mage"));
        ProfileManager.activeProfiles = new ArrayList<>(List.of(new ProfileIndex(uuid, "Default")));
    }

    @AfterEach
    void tearDown() {
        MockBukkit.unmock();
    }

    private String run(String... args) {
        profile.onCommand(alice, command, "profile", args);
        Component message = alice.nextComponentMessage();
        return message == null ? null : PlainTextComponentSerializer.plainText().serialize(message);
    }

    @Test
    void viewShowsTheCurrentProfile() {
        assertEquals("[SkysongStats] Your current profile is Default", run("view"));
    }

    @Test
    void createRefusesADuplicateName() {
        assertEquals("[SkysongStats] You already have a profile with this name!", run("create", "Mage"));
    }

    @Test
    void createRefusesALongName() {
        assertEquals("[SkysongStats] Profile name is too long! (Max 20 characters)", run("create", "x".repeat(21)));
    }

    @Test
    void switchToAMissingProfile() {
        assertEquals("[SkysongStats] You have no profile with that name!", run("switch", "Rogue"));
    }

    public static final class Deleted implements Listener {
        final List<ProfileDeleteEvent> events = new ArrayList<>();

        @EventHandler
        public void onDelete(ProfileDeleteEvent event) {
            events.add(event);
        }
    }

    private Deleted listenForDeletes() {
        Deleted deleted = new Deleted();
        MockBukkit.getMock().getPluginManager().registerEvents(deleted, plugin);
        return deleted;
    }

    @Test
    void deletingAProfileTellsOtherPlugins() {
        Deleted deleted = listenForDeletes();
        String uuid = alice.getUniqueId().toString();
        ProfileManager.setupProfiles = new ArrayList<>(List.of(new SetupProfile(uuid, "Mage", true)));
        CharacterManager.characterProfiles = new ArrayList<>(List.of(new CharacterProfile(uuid, "Mage")));
        run("delete", "Mage");
        assertEquals(1, deleted.events.size());
        assertEquals(alice, deleted.events.get(0).getPlayer());
        assertEquals(new CharacterId(alice.getUniqueId(), "Mage"), deleted.events.get(0).getCharacter());
    }

    @Test
    void aRefusedDeleteTellsNoOne() {
        Deleted deleted = listenForDeletes();
        run("delete", "Default");
        run("delete", "Rogue");
        assertEquals(List.of(), deleted.events);
    }

    @Test
    void deleteTheActiveProfileIsRefused() {
        assertEquals("[SkysongStats] You cannot delete the profile you are currently on, switch profiles before doing so!", run("delete", "Default"));
    }

    @Test
    void noSubcommandShowsTheUsage() {
        assertEquals("[SkysongStats] Too Little arguments! (Usage: /profile (subcommand))", run());
    }

    @Test
    void consoleIsToldOnlyPlayersHaveProfiles() {
        ConsoleCommandSenderMock console = MockBukkit.getMock().getConsoleSender();
        for (String sub : List.of("view", "create", "switch", "delete")) {
            profile.onCommand(console, command, "profile", new String[]{sub, "Mage"});
            assertEquals("[SkysongStats] Only players can use this command!",
                    PlainTextComponentSerializer.plainText().serialize(console.nextComponentMessage()));
        }
    }

    @Test
    void consoleGetsNoProfileSuggestions() {
        ConsoleCommandSenderMock console = MockBukkit.getMock().getConsoleSender();
        assertEquals(List.of(), profile.onTabComplete(console, command, "profile", new String[]{"switch", ""}));
    }

    @Test
    void usageMessagesNameTheRightSubcommand() {
        assertEquals("[SkysongStats] Too Little arguments! (Usage: /profile switch (name))", run("switch"));
        assertEquals("[SkysongStats] Too Little arguments! (Usage: /profile delete (name))", run("delete"));
        assertEquals("[SkysongStats] Incorrect Arguments! Usage: /profile (create/switch/delete) (profile)", run("nope"));
    }

    @Test
    void profileNamesComeFromTheCharactersWithStats() {
        assertEquals(List.of("Default", "Mage"), profile.onTabComplete(alice, command, "profile", new String[]{"switch", ""}));
    }
}
