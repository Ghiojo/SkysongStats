package org.skysongdev.skysongstats.api.event;

import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.NotNull;
import org.skysongdev.skysongstats.api.CharacterId;

import java.util.Objects;

/**
 * Fired after a player deleted one of their profiles: today, a {@code /profile delete}. The
 * character's stats, skills, proficiencies, afflictions, ancestry and downtime are already
 * gone when it fires, so a plugin that keeps its own data per character can drop it.
 *
 * <p>The active profile can never be deleted, so the player is always playing another one.
 *
 * <p>Fired on the server's main thread. Not cancellable: the profile is already deleted.
 *
 * @since 1.6.0
 */
public final class ProfileDeleteEvent extends Event {
    private static final HandlerList HANDLERS = new HandlerList();

    private final Player player;
    private final CharacterId character;

    /** Fired by SkysongStats only. */
    @ApiStatus.Internal
    public ProfileDeleteEvent(@NotNull Player player, @NotNull CharacterId character) {
        this.player = Objects.requireNonNull(player, "player");
        this.character = Objects.requireNonNull(character, "character");
    }

    /** The player whose profile was deleted. */
    public @NotNull Player getPlayer() {
        return player;
    }

    /** The character that was deleted. */
    public @NotNull CharacterId getCharacter() {
        return character;
    }

    @Override
    public @NotNull HandlerList getHandlers() {
        return HANDLERS;
    }

    /** The handlers of this event, as every Bukkit event needs. */
    public static @NotNull HandlerList getHandlerList() {
        return HANDLERS;
    }
}
