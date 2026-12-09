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
import ac.thorium.mc.proto.Hello;
import ac.thorium.mc.proto.Outbound;
import ac.thorium.mc.proto.Sample;
import net.minestom.server.coordinate.Pos;
import net.minestom.server.coordinate.Vec;
import net.minestom.server.entity.Entity;
import net.minestom.server.entity.EntityType;
import net.minestom.server.entity.Player;
import net.minestom.server.event.player.PlayerPacketOutEvent;
import net.minestom.server.instance.Instance;
import net.minestom.server.network.packet.server.ServerPacket;
import net.minestom.server.network.packet.server.play.EntityImpulsePacket;
import net.minestom.server.network.packet.server.play.EntityVelocityPacket;
import net.minestom.server.network.packet.server.play.ExplosionPacket;
import net.minestom.server.network.packet.server.play.EntityPositionSyncPacket;
import net.minestom.server.network.packet.server.play.data.PositionPath;
import net.minestom.server.network.packet.server.play.data.VecDelta;
import net.minestom.testing.Env;
import net.minestom.testing.EnvTest;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Properties;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.*;

@EnvTest
class OutboundImpulseTest {
    @Test
    void impulseAndVelocityAreCapturedOnceEachAndApart(Env env) {
        SampleBuffer buffer = new SampleBuffer(400);
        OutboundCapture out = capture(buffer);
        Instance instance = env.createFlatInstance();
        Player p = env.createPlayer(instance, new Pos(0, 42, 0));

        out.onPacket(new PlayerPacketOutEvent(p, new EntityImpulsePacket(p.getEntityId(), new Vec(0.5, 0.25, -1))));
        List<Outbound> got = outbound(buffer);
        assertEquals(1, got.size());
        assertTrue(got.get(0).hasEntityImpulse());
        assertFalse(got.get(0).hasEntityVelocity(), "an impulse adds to velocity, so it must not look like a replacement");
        assertEquals(p.getEntityId(), got.get(0).getEntityImpulse().getId());
        assertEquals(0.5, got.get(0).getEntityImpulse().getDelta().getX());
        assertEquals(0.25, got.get(0).getEntityImpulse().getDelta().getY());
        assertEquals(-1, got.get(0).getEntityImpulse().getDelta().getZ());

        out.onPacket(new PlayerPacketOutEvent(p, new EntityVelocityPacket(p.getEntityId(), new Vec(1, 2, 3))));
        got = outbound(buffer);
        assertEquals(1, got.size());
        assertTrue(got.get(0).hasEntityVelocity());
        assertFalse(got.get(0).hasEntityImpulse());
    }

    @Test
    void impulseForATrackedOtherEntityIsCaptured(Env env) {
        SampleBuffer buffer = new SampleBuffer(400);
        EntityTracker tracker = new EntityTracker(12);
        OutboundCapture out = capture(buffer, tracker);
        Instance instance = env.createFlatInstance();
        Player p = env.createPlayer(instance, new Pos(0, 42, 0));
        Entity zombie = new Entity(EntityType.ZOMBIE);
        zombie.setInstance(instance, new Pos(2, 42, 0)).join();
        tracker.viewerAt(p.getUuid(), 0, 42, 0);
        tracker.spawn(p.getUuid(), zombie.getEntityId(), "minecraft:zombie", true, 2, 42, 0, 0, 0);
        out.onPacket(new PlayerPacketOutEvent(p, new EntityImpulsePacket(zombie.getEntityId(), new Vec(0, 1, 0))));
        List<Outbound> got = outbound(buffer);
        assertEquals(1, got.size());
        assertEquals(zombie.getEntityId(), got.get(0).getEntityImpulse().getId());
        assertEquals(1, got.get(0).getEntityImpulse().getDelta().getY());
    }

    @Test
    void positionSyncUsesThePathEnd(Env env) {
        SampleBuffer buffer = new SampleBuffer(400);
        EntityTracker tracker = new EntityTracker(12);
        OutboundCapture out = capture(buffer, tracker);
        Instance instance = env.createFlatInstance();
        Player p = env.createPlayer(instance, new Pos(0, 42, 0));
        Entity zombie = new Entity(EntityType.ZOMBIE);
        zombie.setInstance(instance, new Pos(2, 42, 0)).join();
        tracker.viewerAt(p.getUuid(), 0, 42, 0);
        tracker.spawn(p.getUuid(), zombie.getEntityId(), "minecraft:zombie", true, 2, 42, 0, 0, 0);
        PositionPath path = new PositionPath.Stepped(List.of(new PositionPath.Step(new Vec(3, 42, 0), 1), new PositionPath.Step(new Vec(5, 43, 1), 2)), true);
        out.onPacket(new PlayerPacketOutEvent(p, new EntityPositionSyncPacket(zombie.getEntityId(), path, 10f, 20f, 30f, true)));
        EntityTracker.Known k = tracker.get(p.getUuid(), zombie.getEntityId());
        assertEquals(5, k.x);
        assertEquals(43, k.y);
        assertEquals(1, k.z);
        assertEquals(10f, k.yaw);
    }

    @Test
    void impulseForAnUnseenEntityIsDropped(Env env) {
        SampleBuffer buffer = new SampleBuffer(400);
        OutboundCapture out = capture(buffer);
        Player p = env.createPlayer(env.createFlatInstance(), new Pos(0, 42, 0));
        out.onPacket(new PlayerPacketOutEvent(p, new EntityImpulsePacket(p.getEntityId() + 1000, new Vec(1, 0, 0))));
        assertEquals(List.of(), outbound(buffer));
    }

    @Test
    void explosionKeepsPositionAndStrengthWithoutMotion(Env env) {
        SampleBuffer buffer = new SampleBuffer(400);
        OutboundCapture out = capture(buffer);
        Player p = env.createPlayer(env.createFlatInstance(), new Pos(0, 42, 0));
        ServerPacket packet = new ExplosionPacket(new Vec(1, 2, 3), 4f, 0, null, null, null);
        out.onPacket(new PlayerPacketOutEvent(p, packet));
        List<Outbound> got = outbound(buffer);
        assertEquals(1, got.size());
        assertTrue(got.get(0).hasExplosion());
        assertEquals(1, got.get(0).getExplosion().getPosition().getX());
        assertEquals(3, got.get(0).getExplosion().getPosition().getZ());
        assertEquals(4f, got.get(0).getExplosion().getStrength());
        assertFalse(got.get(0).getExplosion().hasMotion());
    }

    @Test
    void deltaPacketsSumTheirSteps() {
        assertEquals(new Vec(1, -0.5, 0), OutboundCapture.delta(new VecDelta.Linear((short) 4096, (short) -2048, (short) 0)));
        VecDelta stepped = new VecDelta.Stepped(List.of(new VecDelta.Step(1, (short) 4096, (short) 0, (short) 0), new VecDelta.Step(2, (short) 2048, (short) 0, (short) 4096)), true);
        assertEquals(new Vec(1.5, 0, 1), OutboundCapture.delta(stepped));
    }

    private static OutboundCapture capture(SampleBuffer buffer) { return capture(buffer, new EntityTracker(12)); }

    private static OutboundCapture capture(SampleBuffer buffer, EntityTracker tracker) {
        Logger log = Logger.getLogger("test");
        ErrorGate gate = new ErrorGate(log, 60_000, System::currentTimeMillis);
        EngineConnection conn = new EngineConnection(new ConnectionConfig("https://127.0.0.1:1", "", "t"), () -> "", Hello::getDefaultInstance, null, log);
        Telemetry telemetry = new Telemetry(conn, buffer, new WorldMirror(), new ServerCompat(), gate, PluginConfig.from(new Properties()), "t", false, log);
        return new OutboundCapture(telemetry, tracker, gate);
    }

    private static List<Outbound> outbound(SampleBuffer buffer) {
        List<Outbound> out = new ArrayList<>();
        Batch b = buffer.drain(0, 0, 20, 0);
        if (b == null) return out;
        b.getPlayersList().forEach(pb -> {
            for (Sample s : pb.getSamplesList()) if (s.hasOutbound()) out.add(s.getOutbound());
        });
        return out;
    }
}
