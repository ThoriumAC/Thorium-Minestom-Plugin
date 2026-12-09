package ac.thorium.mc.api.events;

import ac.thorium.mc.api.ThoriumApi;
import net.minestom.server.event.Event;

import java.util.UUID;

public record ThoriumPunishedEvent(UUID player, String username, ThoriumApi.Action action, String reason, String issuer, long expiresAtMs) implements Event {}
