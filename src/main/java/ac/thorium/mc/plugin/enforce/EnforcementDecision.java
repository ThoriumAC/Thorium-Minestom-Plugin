package ac.thorium.mc.plugin.enforce;

import ac.thorium.mc.proto.Verdict;

public final class EnforcementDecision {
    private EnforcementDecision() {}

    public static Outcome decide(Verdict v, boolean enforce, boolean banCommandConfigured, boolean unbanCommandConfigured) {
        if (v.getShadow()) return Outcome.LOG_ONLY;
        // A person chose this kick or ban; the enforce setting only governs automatic ones.
        if (v.getStaff()) enforce = true;
        switch (v.getAction()) {
            case ACTION_FLAG: return Outcome.STAFF_ALERT;
            case ACTION_KICK: return enforce ? Outcome.KICK : Outcome.STAFF_ALERT;
            case ACTION_BAN:
                if (!enforce) return Outcome.STAFF_ALERT;
                return banCommandConfigured && v.getExpiresAtMs() <= 0 && v.getPunishmentId().isEmpty() ? Outcome.BAN_COMMAND : Outcome.BAN_BUKKIT;
            case ACTION_UNBAN:
                if (!v.getStaff()) return Outcome.LOG_ONLY;
                return unbanCommandConfigured ? Outcome.UNBAN_COMMAND : Outcome.UNBAN_BUKKIT;
            case ACTION_MUTE: return v.getStaff() ? Outcome.MUTE : Outcome.LOG_ONLY;
            case ACTION_UNMUTE: return v.getStaff() ? Outcome.UNMUTE : Outcome.LOG_ONLY;
            case ACTION_WARN: return v.getStaff() ? Outcome.WARN_PLAYER : Outcome.LOG_ONLY;
            default: return Outcome.LOG_ONLY;
        }
    }
}
