package project.shorturl.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import project.shorturl.entity.ShortUrl;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ShortUrlRepository extends JpaRepository<ShortUrl, UUID> {
    Optional<ShortUrl> findByShortCode(String shortCode);

    List<ShortUrl> findAllByUser_IdOrderByCreatedAtDesc(UUID userId);

    List<ShortUrl> findAllByOrderByCreatedAtDesc();

    Optional<ShortUrl> findByIdAndUser_Id(UUID id, UUID userId);

    boolean existsByShortCode(String shortCode);

    long countByShortCode(String shortCode);

    void deleteAllByUser_Id(UUID userId);
}
