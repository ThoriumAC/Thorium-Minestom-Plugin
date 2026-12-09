package ac.thorium.mc.plugin.enforce;

import ac.thorium.mc.plugin.config.PluginConfig;
import ac.thorium.mc.proto.Action;
import ac.thorium.mc.proto.PlayerRef;
import ac.thorium.mc.proto.Verdict;
import com.google.protobuf.ByteString;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.junit.jupiter.api.Test;

import java.util.Properties;

import static org.junit.jupiter.api.Assertions.*;

class EnforcerStaffLineTest {
    private static Enforcer enforcer() {
        return new Enforcer(null, null, PluginConfig.from(new Properties()), null, null, null);
    }

    private static Verdict staff(Action a, String issuer, String pid) {
        Verdict.Builder b = Verdict.newBuilder().setAction(a).setStaff(true).setIssuer(issuer).setReason("x-ray").setAlertType("Staff")
                .setPlayer(PlayerRef.newBuilder().setUsername("Victim2"));
        if (!pid.isEmpty()) b.setPunishmentId(ByteString.copyFromUtf8(pid));
        return b.build();
    }

    private static String plain(Component c) { return c == null ? null : PlainTextComponentSerializer.plainText().serialize(c); }

    private static Outcome decide(Verdict v) { return EnforcementDecision.decide(v, true, false, false); }

    @Test
    void joinReBanIsAStaffLineNotAnAlert() {
        Enforcer e = enforcer();
        Verdict v = staff(Action.ACTION_BAN, "", "p1");
        assertEquals("[Thorium] Victim2 tried to join while banned (x-ray)", plain(e.staffLine(v, decide(v))));
        assertNull(e.staffLine(v, decide(v)), "once per punishment id");
    }

    @Test
    void issuerLessMuteIsSilent() {
        Verdict v = staff(Action.ACTION_MUTE, "", "p2");
        assertNull(enforcer().staffLine(v, decide(v)));
    }

    @Test
    void staffNoticeOncePerPunishment() {
        Enforcer e = enforcer();
        Verdict v = staff(Action.ACTION_BAN, "Mod", "p3");
        assertEquals("[Thorium] Mod banned Victim2: x-ray", plain(e.staffLine(v, decide(v))));
        assertNull(e.staffLine(v, decide(v)));
        Verdict join = staff(Action.ACTION_BAN, "", "p3");
        assertNotNull(e.staffLine(join, decide(join)));
    }
}
