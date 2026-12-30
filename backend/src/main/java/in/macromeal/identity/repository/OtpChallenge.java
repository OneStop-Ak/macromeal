package in.macromeal.identity.repository;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import org.springframework.data.domain.Persistable;

import java.time.Instant;
import java.util.UUID;

@Entity
public class OtpChallenge implements Persistable<UUID> {
    @Id
    private UUID id;
    private String phone;
    private String codeHash;
    private int attempts;
    private Instant createdAt;
    private Instant expiresAt;
    private Instant consumedAt;

    protected OtpChallenge() {}

    public OtpChallenge(UUID id, String phone, String codeHash, Instant createdAt, Instant expiresAt) {
        this.id = id;
        this.phone = phone;
        this.codeHash = codeHash;
        this.createdAt = createdAt;
        this.expiresAt = expiresAt;
    }

    public boolean isUsable(Instant now, int maxAttempts) {
        return consumedAt == null && now.isBefore(expiresAt) && attempts < maxAttempts;
    }

    public void recordAttempt() { attempts++; }
    public void consume(Instant now) { consumedAt = now; }

    @Override public UUID getId() { return id; }
    /** Only new challenges are ever passed to save(). */
    @Override public boolean isNew() { return true; }
    public String getPhone() { return phone; }
    public String getCodeHash() { return codeHash; }
}
