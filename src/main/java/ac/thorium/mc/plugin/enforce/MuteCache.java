package ac.thorium.mc.plugin.enforce;

import java.util.Map;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.LongSupplier;

public final class MuteCache {
    public record Mute(long expiresAtMs, String reason, String issuer, boolean silent) {
        public Mute(long expiresAtMs, String reason, String issuer) { this(expiresAtMs, reason, issuer, false); }
    }

    private final Map<UUID, Mute> mutes = new ConcurrentHashMap<>();
    private final LongSupplier clock;

    public MuteCache() { this(System::currentTimeMillis); }

    public MuteCache(LongSupplier clock) { this.clock = clock; }

    public void mute(UUID id, long expiresAtMs, String reason, String issuer) { mute(id, expiresAtMs, reason, issuer, false); }

    public void mute(UUID id, long expiresAtMs, String reason, String issuer, boolean silent) {
        mutes.put(id, new Mute(Math.max(0, expiresAtMs), reason == null ? "" : reason, issuer == null ? "" : issuer, silent));
    }

    public void unmute(UUID id) { mutes.remove(id); }

    public void forget(UUID id) { mutes.remove(id); }

    public Optional<Mute> get(UUID id) {
        if (id == null) return Optional.empty();
        Mute m = mutes.get(id);
        if (m == null) return Optional.empty();
        if (m.expiresAtMs() != 0 && m.expiresAtMs() <= clock.getAsLong()) {
            mutes.remove(id, m);
            return Optional.empty();
        }
        return Optional.of(m);
    }

    public boolean isMuted(UUID id) { return get(id).isPresent(); }

    public OptionalLong expiry(UUID id) { return get(id).map(m -> OptionalLong.of(m.expiresAtMs())).orElse(OptionalLong.empty()); }

    public int size() { return mutes.size(); }
}
