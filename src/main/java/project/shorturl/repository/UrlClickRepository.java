package project.shorturl.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import project.shorturl.entity.UrlClick;

import java.util.UUID;

public interface UrlClickRepository extends JpaRepository<UrlClick, UUID> {
    long countByUrl_Id(UUID urlId);

    long deleteByUrl_Id(UUID urlId);
}
