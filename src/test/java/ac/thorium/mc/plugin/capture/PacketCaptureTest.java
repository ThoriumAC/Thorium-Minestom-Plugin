package ac.thorium.mc.plugin.capture;

import ac.thorium.mc.plugin.compat.ErrorGate;
import ac.thorium.mc.plugin.compat.ServerCompat;
import ac.thorium.mc.plugin.config.PluginConfig;
import ac.thorium.mc.plugin.telemetry.SampleBuffer;
import ac.thorium.mc.plugin.telemetry.Telemetry;
import ac.thorium.mc.plugin.transport.ConnectionConfig;
import ac.thorium.mc.plugin.transport.EngineConnection;
import ac.thorium.mc.plugin.world.WorldMirror;
import ac.thorium.mc.proto.Batch;
import ac.thorium.mc.proto.BlockAction;
import ac.thorium.mc.proto.CombatAction;
import ac.thorium.mc.proto.Hello;
import ac.thorium.mc.proto.MovementSample;
import ac.thorium.mc.proto.Sample;
import net.minestom.server.coordinate.Pos;
import net.minestom.server.entity.Player;
import net.minestom.server.event.player.PlayerPacketEvent;
import net.minestom.server.instance.Instance;
import net.minestom.server.network.packet.client.play.ClientPlayerActionPacket.Status;
import net.minestom.server.network.packet.client.play.ClientPunchPacket;
import net.minestom.server.network.packet.client.play.ClientTeleportConfirmPacket;
import net.minestom.testing.Env;
import net.minestom.testing.EnvTest;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Properties;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.*;

@EnvTest
class PacketCaptureTest {
    @Test
    void releaseUseItemCoversCancelUseItem() {
        assertEquals(BlockAction.BLOCK_ACTION_RELEASE_USE_ITEM, PacketCapture.diggingAction(Status.CANCEL_USE_ITEM));
        assertEquals(BlockAction.BLOCK_ACTION_RELEASE_USE_ITEM, PacketCapture.diggingAction(Status.UPDATE_ITEM_STATE));
        assertEquals(BlockAction.BLOCK_ACTION_DIG_ABORT, PacketCapture.diggingAction(Status.CANCELLED_DIGGING));
    }

    @Test
    void directionChangeAndStabHaveNoBlockAction() {
        assertEquals(BlockAction.BLOCK_ACTION_UNSPECIFIED, PacketCapture.diggingAction(Status.CHANGED_DIGGING_DIRECTION));
        assertEquals(BlockAction.BLOCK_ACTION_UNSPECIFIED, PacketCapture.diggingAction(Status.STAB));
    }

    @Test
    void punchIsAMainHandSwing(Env env) {
        SampleBuffer buffer = new SampleBuffer(400);
        Telemetry telemetry = telemetry(buffer);
        PacketCapture cap = new PacketCapture(telemetry, gate(), new EntityTracker(12));
        Player p = env.createPlayer(env.createFlatInstance(), new Pos(0, 42, 0));
        cap.onPacket(new PlayerPacketEvent(p, new ClientPunchPacket()));
        List<Sample> got = samples(buffer);
        assertEquals(1, got.size());
        assertEquals(CombatAction.COMBAT_ACTION_SWING, got.get(0).getCombat().getAction());
        assertEquals(0, got.get(0).getCombat().getHand());
    }

    @Test
    void teleportConfirmAcksAndMovesWithTheTeleportId(Env env) {
        Rig r = new Rig(env);
        int id = r.p.getNextTeleportId();
        r.cap.onPacket(new PlayerPacketEvent(r.p, new ClientTeleportConfirmPacket(id, new Pos(10, 64, -3, 90, 15))));
        List<Sample> got = r.samples();
        assertEquals(2, got.size());
        assertTrue(got.get(0).hasTransaction());
        assertEquals(id, got.get(0).getTransaction().getId());
        MovementSample m = got.get(1).getMovement();
        assertEquals(id, m.getTeleportId());
        assertTrue(m.getHasPosition());
        assertTrue(m.getHasLook());
        assertEquals(10, m.getPosition().getX());
        assertEquals(64, m.getPosition().getY());
        assertEquals(-3, m.getPosition().getZ());
        assertEquals(90f, m.getLook().getYaw());
        assertEquals(15f, m.getLook().getPitch());
        assertFalse(m.getOnGround());
        assertFalse(m.getCancelled());
    }

    @Test
    void cancelledOutstandingConfirmAcksButDoesNotMove(Env env) {
        Rig r = new Rig(env);
        int id = r.p.getNextTeleportId();
        PlayerPacketEvent e = new PlayerPacketEvent(r.p, new ClientTeleportConfirmPacket(id, new Pos(1, 2, 3)));
        e.setCancelled(true);
        r.cap.onPacket(e);
        List<Sample> got = r.samples();
        assertEquals(1, got.size());
        assertTrue(got.get(0).hasTransaction());
        assertEquals(id, got.get(0).getTransaction().getId());
    }

    @Test
    void cancelledReplayDoesNotMove(Env env) {
        Rig r = new Rig(env);
        int id = r.p.getNextTeleportId();
        r.p.refreshReceivedTeleportId(id);
        PlayerPacketEvent e = new PlayerPacketEvent(r.p, new ClientTeleportConfirmPacket(id, new Pos(9, 9, 9)));
        e.setCancelled(true);
        r.cap.onPacket(e);
        List<Sample> got = r.samples();
        assertEquals(1, got.size());
        assertTrue(got.get(0).hasTransaction());
    }

    @Test
    void negativeConfirmIsIgnoredEntirely(Env env) {
        Rig r = new Rig(env);
        r.p.getNextTeleportId();
        r.cap.onPacket(new PlayerPacketEvent(r.p, new ClientTeleportConfirmPacket(-1500, new Pos(1, 2, 3))));
        assertEquals(List.of(), r.samples());
    }

    @Test
    void confirmWithAWrongIdOnlyAcks(Env env) {
        Rig r = new Rig(env);
        int id = r.p.getNextTeleportId();
        r.cap.onPacket(new PlayerPacketEvent(r.p, new ClientTeleportConfirmPacket(id + 5, new Pos(10, 64, -3))));
        List<Sample> got = r.samples();
        assertEquals(1, got.size());
        assertTrue(got.get(0).hasTransaction());
    }

    @Test
    void cancelledStaleConfirmStillAcks(Env env) {
        Rig r = new Rig(env);
        int id = r.p.getNextTeleportId();
        PlayerPacketEvent e = new PlayerPacketEvent(r.p, new ClientTeleportConfirmPacket(id + 5, new Pos(10, 64, -3)));
        e.setCancelled(true);
        r.cap.onPacket(e);
        List<Sample> got = r.samples();
        assertEquals(1, got.size());
        assertEquals(id + 5, got.get(0).getTransaction().getId());
    }

    @Test
    void confirmWithNothingPendingIsUntaggedOrIgnored(Env env) {
        Rig r = new Rig(env);
        int cur = r.p.getLastSentTeleportId();
        r.cap.onPacket(new PlayerPacketEvent(r.p, new ClientTeleportConfirmPacket(cur + 1, new Pos(1, 2, 3))));
        assertEquals(1, r.samples().size());
    }

    @Test
    void relativeTeleportConfirmIsTaggedByIdNotPosition(Env env) {
        Rig r = new Rig(env);
        r.p.setView(45f, 10f);
        int id = r.p.getLastSentTeleportId();
        r.cap.onPacket(new PlayerPacketEvent(r.p, new ClientTeleportConfirmPacket(id, new Pos(0, 42, 0, 45, 10))));
        List<Sample> got = r.samples();
        assertEquals(2, got.size());
        assertEquals(id, got.get(1).getMovement().getTeleportId());
        assertEquals(42, got.get(1).getMovement().getPosition().getY());
    }

    @Test
    void onlyTheLatestOfTwoTeleportsInFlightIsApplied(Env env) {
        Rig r = new Rig(env);
        int first = r.p.getNextTeleportId();
        int second = r.p.getNextTeleportId();
        r.cap.onPacket(new PlayerPacketEvent(r.p, new ClientTeleportConfirmPacket(first, new Pos(1, 1, 1))));
        List<Sample> got = r.samples();
        assertEquals(1, got.size(), "the older id is ignored by Minestom");
        r.cap.onPacket(new PlayerPacketEvent(r.p, new ClientTeleportConfirmPacket(second, new Pos(2, 2, 2))));
        got = r.samples();
        assertEquals(2, got.size());
        assertEquals(second, got.get(1).getMovement().getTeleportId());
    }

    @Test
    void replayedLastSentConfirmIsAnUntaggedMove(Env env) {
        Rig r = new Rig(env);
        int id = r.p.getNextTeleportId();
        r.p.refreshReceivedTeleportId(id);
        r.cap.onPacket(new PlayerPacketEvent(r.p, new ClientTeleportConfirmPacket(id, new Pos(9, 9, 9))));
        List<Sample> got = r.samples();
        assertEquals(2, got.size());
        assertTrue(got.get(1).hasMovement());
        assertEquals(0, got.get(1).getMovement().getTeleportId());
        assertEquals(9, got.get(1).getMovement().getPosition().getX());
    }

    private static final class Rig {
        final SampleBuffer buffer = new SampleBuffer(400);
        final PacketCapture cap = new PacketCapture(telemetry(buffer), gate(), new EntityTracker(12));
        final Player p;

        Rig(Env env) { p = env.createPlayer(env.createFlatInstance(), new Pos(0, 42, 0)); }

        List<Sample> samples() { return PacketCaptureTest.samples(buffer); }
    }

    private static ErrorGate gate() { return new ErrorGate(Logger.getLogger("test"), 60_000, System::currentTimeMillis); }

    private static Telemetry telemetry(SampleBuffer buffer) {
        Logger log = Logger.getLogger("test");
        EngineConnection conn = new EngineConnection(new ConnectionConfig("https://127.0.0.1:1", "", "t"), () -> "", Hello::getDefaultInstance, null, log);
        return new Telemetry(conn, buffer, new WorldMirror(), new ServerCompat(), gate(), PluginConfig.from(new Properties()), "t", false, log);
    }

    private static List<Sample> samples(SampleBuffer buffer) {
        List<Sample> out = new ArrayList<>();
        Batch b = buffer.drain(0, 0, 20, 0);
        if (b != null) b.getPlayersList().forEach(pb -> out.addAll(pb.getSamplesList()));
        return out;
    }
}
