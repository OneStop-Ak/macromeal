package in.macromeal.identity.repository;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public interface OtpChallengeRepository extends JpaRepository<OtpChallenge, UUID> {
    long countByPhoneAndCreatedAtAfter(String phone, Instant since);

    /** Locked, so parallel guesses cannot slip past the attempt limit. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from OtpChallenge c where c.id = :id")
    Optional<OtpChallenge> findForUpdate(UUID id);

    void deleteByExpiresAtBefore(Instant cutoff);
}
