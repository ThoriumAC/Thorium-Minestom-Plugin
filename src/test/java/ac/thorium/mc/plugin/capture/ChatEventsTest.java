package ac.thorium.mc.plugin.capture;

import ac.thorium.mc.api.events.ThoriumChatLogEvent;
import ac.thorium.mc.plugin.compat.ErrorGate;
import ac.thorium.mc.plugin.config.NetworkSettings;
import ac.thorium.mc.plugin.config.PluginConfig;
import ac.thorium.mc.plugin.enforce.MuteCache;
import ac.thorium.mc.plugin.telemetry.Names;
import ac.thorium.mc.proto.ChatLine;
import ac.thorium.mc.proto.NetworkConfig;
import net.minestom.server.coordinate.Pos;
import net.minestom.server.entity.Player;
import net.minestom.server.event.Event;
import net.minestom.server.event.EventNode;
import net.minestom.server.event.EventListener;
import net.minestom.server.event.player.PlayerChatEvent;
import net.minestom.server.event.player.PlayerCommandEvent;
import net.minestom.testing.Env;
import net.minestom.testing.EnvTest;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Properties;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.*;

@EnvTest
class ChatEventsTest {
    private final MuteCache mutes = new MuteCache();
    private final NetworkSettings settings = new NetworkSettings();
    private final ErrorGate gate = new ErrorGate(Logger.getLogger("test"), 60_000, System::currentTimeMillis);
    private final ChatCapture capture = new ChatCapture(() -> null, gate);

    private PlayerChatEvent chat(Env env, ChatEvents chat, Player p, String text, boolean otherCancels) {
        EventNode<Event> early = EventNode.all("early").setPriority(Integer.MIN_VALUE);
        EventNode<Event> mid = EventNode.all("mid").setPriority(0);
        EventNode<Event> late = EventNode.all("late").setPriority(Integer.MAX_VALUE);
        chat.registerEarly(early);
        chat.registerLate(late);
        if (otherCancels) mid.addListener(PlayerChatEvent.class, e -> e.setCancelled(true));
        env.process().eventHandler().addChild(early);
        env.process().eventHandler().addChild(mid);
        env.process().eventHandler().addChild(late);
        PlayerChatEvent e = new PlayerChatEvent(p, List.of(p), text);
        env.process().eventHandler().call(e);
        env.process().eventHandler().removeChild(early);
        env.process().eventHandler().removeChild(mid);
        env.process().eventHandler().removeChild(late);
        return e;
    }

    private ChatEvents events(boolean exempt) {
        return new ChatEvents(mutes, settings, () -> PluginConfig.from(new Properties()), capture, p -> Names.ref(p.getUuid(), p.getUsername(), false), p -> exempt, gate);
    }

    @Test
    void mutedChatIsCancelledAndLogged(Env env) {
        Player p = env.createPlayer(env.createFlatInstance(), new Pos(0, 40, 0));
        settings.apply(NetworkConfig.newBuilder().setStoreChat(true).build());
        mutes.mute(p.getUuid(), 0, "spam", "Alex");
        PlayerChatEvent e = chat(env, events(false), p, "buy gold", false);
        assertTrue(e.isCancelled());
        List<ChatLine> lines = capture.drain(10);
        assertEquals(1, lines.size());
        assertEquals("buy gold", lines.get(0).getText());
        assertTrue(lines.get(0).getCancelled());
        assertFalse(lines.get(0).getCancelledByOther());
    }

    @Test
    void unmutedChatIsQueued(Env env) {
        Player p = env.createPlayer(env.createFlatInstance(), new Pos(0, 40, 0));
        settings.apply(NetworkConfig.newBuilder().setStoreChat(true).build());
        PlayerChatEvent e = chat(env, events(false), p, "hello", false);
        assertFalse(e.isCancelled());
        List<ChatLine> lines = capture.drain(10);
        assertEquals(1, lines.size());
        assertEquals("hello", lines.get(0).getText());
        assertFalse(lines.get(0).getCancelled());
        assertEquals(p.getUsername(), lines.get(0).getPlayer().getUsername());
    }

    @Test
    void exemptPlayersChatWhileMuted(Env env) {
        Player p = env.createPlayer(env.createFlatInstance(), new Pos(0, 40, 0));
        settings.apply(NetworkConfig.newBuilder().setStoreChat(true).build());
        mutes.mute(p.getUuid(), 0, "x", "y");
        assertFalse(chat(env, events(true), p, "staff talk", false).isCancelled());
        assertFalse(capture.drain(10).get(0).getCancelled());
    }

    @Test
    void otherListenersCancellationIsFlagged(Env env) {
        Player p = env.createPlayer(env.createFlatInstance(), new Pos(0, 40, 0));
        settings.apply(NetworkConfig.newBuilder().setStoreChat(true).build());
        chat(env, events(false), p, "filtered", true);
        ChatLine l = capture.drain(10).get(0);
        assertTrue(l.getCancelledByOther());
        assertFalse(l.getCancelled());
    }

    @Test
    void nothingIsQueuedUnlessTheNetworkStoresChat(Env env) {
        Player p = env.createPlayer(env.createFlatInstance(), new Pos(0, 40, 0));
        chat(env, events(false), p, "private", false);
        assertEquals(0, capture.pending());
        settings.apply(NetworkConfig.newBuilder().setStoreChat(false).build());
        chat(env, events(false), p, "private", false);
        assertEquals(0, capture.pending());
    }

    @Test
    void chatLogEventCanRedactOrDrop(Env env) {
        Player p = env.createPlayer(env.createFlatInstance(), new Pos(0, 40, 0));
        settings.apply(NetworkConfig.newBuilder().setStoreChat(true).build());
        var hook = EventNode.all("hook");
        hook.addListener(ThoriumChatLogEvent.class, e -> { if (e.message().contains("secret")) e.setCancelled(true); else e.setMessage(e.message().replace("pw", "**")); });
        env.process().eventHandler().addChild(hook);
        chat(env, events(false), p, "my secret", false);
        chat(env, events(false), p, "the pw is", false);
        env.process().eventHandler().removeChild(hook);
        List<ChatLine> lines = capture.drain(10);
        assertEquals(1, lines.size());
        assertEquals("the ** is", lines.get(0).getText());
    }

    @Test
    void muteOnTheGlobalHandlerBeatsListenersAddedAfterIt(Env env) {
        Player p = env.createPlayer(env.createFlatInstance(), new Pos(0, 40, 0));
        mutes.mute(p.getUuid(), 0, "spam", "Alex");
        ChatEvents chat = events(false);
        var handler = env.process().eventHandler();
        chat.registerEarly(handler);
        chat.registerEarly(handler);
        boolean[] serverSaw = {false};
        EventListener<PlayerChatEvent> server = EventListener.of(PlayerChatEvent.class, e -> serverSaw[0] = true);
        handler.addListener(server);
        PlayerChatEvent e = new PlayerChatEvent(p, List.of(p), "hi");
        handler.call(e);
        assertTrue(e.isCancelled());
        assertFalse(serverSaw[0]);
        chat.unregisterEarly();
        PlayerChatEvent again = new PlayerChatEvent(p, List.of(p), "hi");
        handler.call(again);
        assertFalse(again.isCancelled());
        assertTrue(serverSaw[0]);
        handler.removeListener(server);
    }

    @Test
    void mutedPlayersCannotRunBlockedCommands(Env env) {
        Player p = env.createPlayer(env.createFlatInstance(), new Pos(0, 40, 0));
        ChatEvents chat = events(false);
        var handler = env.process().eventHandler();
        chat.registerEarly(handler);
        PlayerCommandEvent open = new PlayerCommandEvent(p, "msg Bob hi");
        handler.call(open);
        assertFalse(open.isCancelled());
        mutes.mute(p.getUuid(), 0, "spam", "Alex");
        PlayerCommandEvent msg = new PlayerCommandEvent(p, "msg Bob hi");
        handler.call(msg);
        assertTrue(msg.isCancelled());
        PlayerCommandEvent other = new PlayerCommandEvent(p, "spawn");
        handler.call(other);
        assertFalse(other.isCancelled());
        chat.unregisterEarly();
    }

    @Test
    void blockedCommandMatching() {
        var names = java.util.Set.of("msg", "me");
        assertTrue(ChatEvents.blocked(names, "msg Bob hi"));
        assertTrue(ChatEvents.blocked(names, "/ME waves"));
        assertTrue(ChatEvents.blocked(names, "minecraft:msg Bob"));
        assertTrue(ChatEvents.blocked(names, "me"));
        assertFalse(ChatEvents.blocked(names, "message Bob"));
        assertFalse(ChatEvents.blocked(names, ""));
    }

    @Test
    void failedFlushRequeuesAtTheHeadWithinTheCap() {
        ChatCapture c = new ChatCapture(() -> null, gate);
        for (int i = 0; i < 5; i++) c.add(ChatLine.newBuilder().setText("l" + i).build());
        List<ChatLine> batch = c.drain(3);
        c.add(ChatLine.newBuilder().setText("l5").build());
        c.requeue(batch);
        List<ChatLine> all = c.drain(100);
        assertEquals(List.of("l0", "l1", "l2", "l3", "l4", "l5"), all.stream().map(ChatLine::getText).toList());
        assertEquals(0, c.pending());
        for (int i = 0; i < 5_000; i++) c.add(ChatLine.newBuilder().setText("x").build());
        List<ChatLine> big = c.drain(200);
        c.add(ChatLine.newBuilder().setText("n").build());
        c.add(ChatLine.newBuilder().setText("n").build());
        c.requeue(big);
        assertEquals(5_000, c.pending());
    }
}
