package ac.thorium.mc.plugin.capture;

import ac.thorium.mc.api.events.ThoriumChatLogEvent;
import ac.thorium.mc.plugin.compat.ErrorGate;
import ac.thorium.mc.plugin.config.NetworkSettings;
import ac.thorium.mc.plugin.config.PluginConfig;
import ac.thorium.mc.plugin.enforce.MessageFormat;
import ac.thorium.mc.plugin.enforce.MuteCache;
import ac.thorium.mc.proto.ChatLine;
import ac.thorium.mc.proto.PlayerRef;
import net.minestom.server.entity.Player;
import net.minestom.server.event.Event;
import net.minestom.server.event.EventDispatcher;
import net.minestom.server.event.EventListener;
import net.minestom.server.event.EventNode;
import net.minestom.server.event.player.PlayerChatEvent;
import net.minestom.server.event.player.PlayerCommandEvent;

import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;

public final class ChatEvents {
    private final MuteCache mutes;
    private final NetworkSettings settings;
    private final Supplier<PluginConfig> config;
    private final ChatCapture capture;
    private final Function<Player, PlayerRef> ref;
    private final Predicate<Player> exempt;
    private final ErrorGate gate;

    public ChatEvents(MuteCache mutes, NetworkSettings settings, Supplier<PluginConfig> config, ChatCapture capture,
                      Function<Player, PlayerRef> ref, Predicate<Player> exempt, ErrorGate gate) {
        this.mutes = mutes; this.settings = settings; this.config = config; this.capture = capture; this.ref = ref; this.exempt = exempt; this.gate = gate;
        this.muteChat = EventListener.of(PlayerChatEvent.class, e -> gate.run("chat:mute", () -> {
        Player p = e.getPlayer();
        Optional<MuteCache.Mute> m = mutes.get(p.getUuid());
        if (m.isEmpty() || exempt.test(p)) return;
        e.setCancelled(true);
        if (!m.get().silent()) tellMuted(p, m.get());
    }));
        this.muteCommand = EventListener.of(PlayerCommandEvent.class, e -> gate.run("chat:mute-command", () -> {
        Player p = e.getPlayer();
        if (!blocked(config.get().muteBlockedCommands, e.getCommand())) return;
        Optional<MuteCache.Mute> m = mutes.get(p.getUuid());
        if (m.isEmpty() || exempt.test(p)) return;
        e.setCancelled(true);
        tellMuted(p, m.get());
    }));

    }

    private EventNode<Event> mutedOn;
    private final EventListener<PlayerChatEvent> muteChat;
    private final EventListener<PlayerCommandEvent> muteCommand;

    private void tellMuted(Player p, MuteCache.Mute m) {
        String text = MessageFormat.punishment(settings.muteMessage(config.get().muteMessage), p.getUsername(), m.reason(), m.issuer(), m.expiresAtMs(), System.currentTimeMillis());
        p.sendMessage(MessageFormat.legacy(text));
    }

    public static boolean blocked(Set<String> names, String commandLine) {
        if (commandLine == null) return false;
        String c = commandLine.strip();
        while (c.startsWith("/")) c = c.substring(1);
        int sp = c.indexOf(' ');
        String name = (sp < 0 ? c : c.substring(0, sp)).toLowerCase(Locale.ROOT);
        int colon = name.indexOf(':');
        if (colon >= 0) name = name.substring(colon + 1);
        return names.contains(name);
    }

    public synchronized void registerEarly(EventNode<Event> node) {
        if (mutedOn == node) return;
        unregisterEarly();
        node.addListener(muteChat);
        node.addListener(muteCommand);
        mutedOn = node;
    }

    public synchronized void unregisterEarly() {
        if (mutedOn == null) return;
        mutedOn.removeListener(muteChat);
        mutedOn.removeListener(muteCommand);
        mutedOn = null;
    }

    public void registerLate(EventNode<Event> node) {
        node.addListener(EventListener.builder(PlayerChatEvent.class).ignoreCancelled(false).handler(e -> gate.run("chat:log", () -> log(e))).build());
    }

    void log(PlayerChatEvent e) {
        if (!settings.storeChat()) return;
        Player p = e.getPlayer();
        boolean byThorium = e.isCancelled() && mutes.isMuted(p.getUuid()) && !exempt.test(p);
        boolean byOther = e.isCancelled() && !byThorium;
        ThoriumChatLogEvent event = new ThoriumChatLogEvent(p, e.getRawMessage(), byThorium, byOther);
        EventDispatcher.call(event);
        if (event.isCancelled()) return;
        capture.add(ChatLine.newBuilder().setPlayer(ref.apply(p)).setAtMs(System.currentTimeMillis()).setText(event.message())
                .setCancelled(byThorium).setCancelledByOther(byOther).build());
    }
}
