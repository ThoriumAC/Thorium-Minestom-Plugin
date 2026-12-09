package ac.thorium.mc.plugin.command;

import ac.thorium.mc.proto.HistoryEntry;
import ac.thorium.mc.proto.ModAction;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class HistoryRendererTest {
    private static final long NOW = 1_800_000_000_000L;

    private static List<HistoryEntry> entries(int n) {
        List<HistoryEntry> l = new ArrayList<>();
        for (int i = 0; i < n; i++) l.add(HistoryEntry.newBuilder().setAction(ModAction.MOD_ACTION_WARN).setReason("r" + i).setIssuer("Alex").setAtMs(NOW - 3_600_000).build());
        return l;
    }

    @Test
    void pagesAndClamps() {
        assertEquals(1, HistoryRenderer.pages(0));
        assertEquals(2, HistoryRenderer.pages(9));
        List<String> p2 = HistoryRenderer.render("Steve", entries(9), 2, NOW);
        assertEquals(2, p2.size());
        assertTrue(p2.get(0).contains("page 2/2"));
        assertTrue(p2.get(1).startsWith("&8#9 "));
        assertEquals(HistoryRenderer.render("Steve", entries(9), 2, NOW), HistoryRenderer.render("Steve", entries(9), 99, NOW));
        assertTrue(HistoryRenderer.render("Steve", entries(9), 1, NOW).getLast().contains("/history Steve 2"));
    }

    @Test
    void replyHasOneHeaderWhetherOrNotTheEngineSendsOne() {
        List<String> l = HistoryRenderer.reply(List.of("&7History of &fSteve&7 (2):"), "Steve", entries(2), 1, NOW);
        assertEquals(3, l.size());
        assertEquals(1, l.stream().filter(s -> s.contains("History of")).count());
        assertEquals(l, HistoryRenderer.reply(List.of(), "Steve", entries(2), 1, NOW));
    }

    @Test
    void replyUsesTheEngineNoHistoryLineAlone() {
        assertEquals(List.of("&fSteve&7 has no punishments."), HistoryRenderer.reply(List.of("&fSteve&7 has no punishments."), "Steve", List.of(), 1, NOW));
        assertEquals(HistoryRenderer.render("Steve", List.of(), 1, NOW), HistoryRenderer.reply(List.of(), "Steve", List.of(), 1, NOW));
    }
}
