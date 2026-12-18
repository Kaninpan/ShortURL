package project.shorturl.repository;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import project.shorturl.entity.EmailVerificationToken;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface EmailVerificationTokenRepository extends JpaRepository<EmailVerificationToken, UUID> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select token from EmailVerificationToken token where token.tokenHash = :tokenHash")
    Optional<EmailVerificationToken> findByTokenHashForUpdate(@Param("tokenHash") String tokenHash);

    List<EmailVerificationToken> findAllByUser_IdAndUsedAtIsNull(UUID userId);

    Optional<EmailVerificationToken> findFirstByUser_IdOrderByCreatedAtDesc(UUID userId);

    void deleteAllByUser_Id(UUID userId);

}
