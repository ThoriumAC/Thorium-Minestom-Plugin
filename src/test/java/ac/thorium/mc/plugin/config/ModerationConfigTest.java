package ac.thorium.mc.plugin.config;

import ac.thorium.mc.proto.NetworkConfig;
import org.junit.jupiter.api.Test;

import java.io.StringReader;
import java.util.Properties;

import static org.junit.jupiter.api.Assertions.*;

class ModerationConfigTest {
    private static PluginConfig cfg(String text) throws Exception {
        Properties p = new Properties();
        p.load(new StringReader(text));
        return PluginConfig.from(p);
    }

    @Test
    void parsesTakeOverPunishCommandsAndMessages() throws Exception {
        PluginConfig c = cfg("commands.take-over=never\npunish-commands.tempban=tempban %player% %duration% %reason%\nmessages.mute=&4Shh\\n%reason%\nmessages.timeout=slow\n");
        assertFalse(c.takeOverCommands);
        assertEquals("tempban %player% %duration% %reason%", c.punishTemplate("tempban"));
        assertEquals("&4Shh\n%reason%", c.muteMessage);
        assertEquals("slow", c.timeoutMessage);
        assertTrue(cfg("commands.take-over=ALWAYS").takeOverCommands);
        assertTrue(cfg("commands.take-over=auto").takeOverCommands);
    }

    @Test
    void legacyBanCommandsAreNotPunishCommands() throws Exception {
        PluginConfig c = cfg("ban-command=ban %player%\nunban-command=pardon %player%\n");
        assertEquals("ban %player%", c.banCommand);
        assertEquals("", c.punishTemplate("ban"));
        assertEquals("", c.punishTemplate("unban"));
        assertEquals("lbban %player%", cfg("punish-commands.ban=lbban %player%\n").punishTemplate("ban"));
        assertEquals("tm %player%", cfg("punish-commands.tempmute=tm %player%").punishTemplate("tempmute"));
    }

    @Test
    void muteBlockedCommandsDefaultAndParse() throws Exception {
        assertTrue(cfg("").muteBlockedCommands.containsAll(java.util.List.of("msg", "tell", "w", "whisper", "me", "r", "reply", "m", "pm", "dm")));
        PluginConfig c = cfg("mute-blocked-commands= /Say , me,,");
        assertEquals(java.util.Set.of("say", "me"), c.muteBlockedCommands);
    }

    @Test
    void networkTemplatesOverrideLocalOnes() {
        NetworkSettings s = new NetworkSettings();
        assertFalse(s.storeChat());
        assertEquals("local", s.muteMessage("local"));
        s.apply(NetworkConfig.newBuilder().setStoreChat(true).setMuteMessage("net mute").setBanMessage("net ban").build());
        assertTrue(s.storeChat());
        assertEquals("net mute", s.muteMessage("local"));
        assertEquals("local warn", s.warnMessage("local warn"));
        assertEquals("net ban\n&7Expires: %expires%", s.tempbanMessage("local"));
        s.apply(NetworkConfig.newBuilder().setTempbanMessage("net temp").build());
        assertEquals("net temp", s.tempbanMessage("local"));
        assertFalse(s.storeChat());
    }

    @Test
    void canPushOnlyWithACommand() throws Exception {
        assertFalse(cfg("").canPush());
        assertFalse(cfg("ban-command=ban %player%").canPush());
        assertTrue(cfg("punish-commands.mute=mute %player%").canPush());
        assertTrue(cfg("unban-command=pardon %player%").canPush());
        assertEquals(java.util.List.of("moderation", "chat"), ac.thorium.mc.plugin.telemetry.Telemetry.features(false));
        assertEquals(java.util.List.of("moderation", "chat", "push"), ac.thorium.mc.plugin.telemetry.Telemetry.features(true));
    }
}
