package ac.thorium.mc.plugin.enforce;

import ac.thorium.mc.plugin.compat.ErrorGate;
import ac.thorium.mc.plugin.compat.ServerCompat;
import ac.thorium.mc.plugin.config.PluginConfig;
import net.minestom.server.coordinate.Pos;
import net.minestom.server.entity.Player;
import net.minestom.server.event.player.PlayerPacketEvent;
import net.minestom.server.network.packet.client.play.ClientTeleportConfirmPacket;
import net.minestom.testing.Env;
import net.minestom.testing.EnvTest;
import org.junit.jupiter.api.Test;

import java.util.Properties;
import java.util.UUID;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.*;

class MitigatorTest {
    @Test
    void cancelWindowCountsTicksAndClearsOnConfirm() {
        Mitigator.Windows w = new Mitigator.Windows();
        UUID p = UUID.randomUUID();
        w.open(p, 100, 3);
        assertTrue(w.shouldCancel(p, 100));
        assertTrue(w.shouldCancel(p, 103));
        assertFalse(w.shouldCancel(p, 104));
        w.open(p, 200, 3);
        w.teleportConfirmed(p);
        assertFalse(w.shouldCancel(p, 201));
    }

    @EnvTest
    static class Confirms {
        @Test
        void replayDoesNotCloseTheWindowAndIsCancelled(Env env) {
            Logger log = Logger.getLogger("test");
            Mitigator m = new Mitigator(new ServerCompat(), new ErrorGate(log, 60_000, System::currentTimeMillis), PluginConfig.from(new Properties()), () -> 100L);
            Player p = env.createPlayer(env.createFlatInstance(), new Pos(0, 42, 0));
            int id = p.getNextTeleportId();
            m.windows.open(p.getUuid(), 100, 10);

            p.refreshReceivedTeleportId(id);
            PlayerPacketEvent replay = new PlayerPacketEvent(p, new ClientTeleportConfirmPacket(id, new Pos(5, 5, 5)));
            m.onPacket(replay);
            assertTrue(replay.isCancelled());
            assertTrue(m.windows.shouldCancel(p.getUuid(), 100));

            PlayerPacketEvent stale = new PlayerPacketEvent(p, new ClientTeleportConfirmPacket(id - 1, new Pos(5, 5, 5)));
            m.onPacket(stale);
            assertTrue(stale.isCancelled());
            assertTrue(m.windows.shouldCancel(p.getUuid(), 100));
        }

        @Test
        void cancelledOutstandingConfirmKeepsTheWindowOpen(Env env) {
            Logger log = Logger.getLogger("test");
            Mitigator m = new Mitigator(new ServerCompat(), new ErrorGate(log, 60_000, System::currentTimeMillis), PluginConfig.from(new Properties()), () -> 100L);
            Player p = env.createPlayer(env.createFlatInstance(), new Pos(0, 42, 0));
            int id = p.getNextTeleportId();
            m.windows.open(p.getUuid(), 100, 10);
            PlayerPacketEvent e = new PlayerPacketEvent(p, new ClientTeleportConfirmPacket(id, new Pos(5, 5, 5)));
            e.setCancelled(true);
            m.onPacket(e);
            assertTrue(m.windows.shouldCancel(p.getUuid(), 100));
        }

        @Test
        void negativeConfirmIsCancelledAndNeitherClosesTheWindowNorCountsAsReplay(Env env) {
            Logger log = Logger.getLogger("test");
            Mitigator m = new Mitigator(new ServerCompat(), new ErrorGate(log, 60_000, System::currentTimeMillis), PluginConfig.from(new Properties()), () -> 100L);
            Player p = env.createPlayer(env.createFlatInstance(), new Pos(0, 42, 0));
            int id = p.getNextTeleportId();
            m.windows.open(p.getUuid(), 100, 10);
            PlayerPacketEvent neg = new PlayerPacketEvent(p, new ClientTeleportConfirmPacket(-1500, new Pos(5, 5, 5)));
            m.onPacket(neg);
            assertTrue(neg.isCancelled());
            assertTrue(m.windows.shouldCancel(p.getUuid(), 100));
            assertEquals(id, p.getLastSentTeleportId());
        }

        @Test
        void staleConfirmsAreCancelledEvenWithoutAWindow(Env env) {
            Logger log = Logger.getLogger("test");
            Mitigator m = new Mitigator(new ServerCompat(), new ErrorGate(log, 60_000, System::currentTimeMillis), PluginConfig.from(new Properties()), () -> 100L);
            Player p = env.createPlayer(env.createFlatInstance(), new Pos(0, 42, 0));
            int id = p.getNextTeleportId();
            PlayerPacketEvent stale = new PlayerPacketEvent(p, new ClientTeleportConfirmPacket(id + 3, new Pos(5, 5, 5)));
            m.onPacket(stale);
            assertTrue(stale.isCancelled());
        }

        @Test
        void genuineConfirmClosesTheWindowAndIsNotCancelled(Env env) {
            Logger log = Logger.getLogger("test");
            Mitigator m = new Mitigator(new ServerCompat(), new ErrorGate(log, 60_000, System::currentTimeMillis), PluginConfig.from(new Properties()), () -> 100L);
            Player p = env.createPlayer(env.createFlatInstance(), new Pos(0, 42, 0));
            int id = p.getNextTeleportId();
            m.windows.open(p.getUuid(), 100, 10);
            PlayerPacketEvent e = new PlayerPacketEvent(p, new ClientTeleportConfirmPacket(id, new Pos(5, 5, 5)));
            m.onPacket(e);
            assertFalse(e.isCancelled());
            assertFalse(m.windows.shouldCancel(p.getUuid(), 100));
        }
    }

    @Test
    void setbackRateLimitIsFiveTicks() {
        Mitigator.Windows w = new Mitigator.Windows();
        UUID p = UUID.randomUUID();
        assertTrue(w.allowSetback(p, 100));
        assertFalse(w.allowSetback(p, 104));
        assertTrue(w.allowSetback(p, 105));
    }
}
