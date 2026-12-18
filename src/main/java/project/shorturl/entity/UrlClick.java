package project.shorturl.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import org.hibernate.annotations.UuidGenerator;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "url_clicks")
public class UrlClick {

    @Id
    @UuidGenerator
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "url_id", nullable = false)
    private ShortUrl url;

    @Column(name = "clicked_at", nullable = false, updatable = false)
    private Instant clickedAt;

    @Column(name = "user_agent", columnDefinition = "text")
    private String userAgent;

    @Column(name = "referer", columnDefinition = "text")
    private String referer;

    protected UrlClick() {
    }

    public UrlClick(ShortUrl url, String userAgent, String referer) {
        this.url = url;
        this.userAgent = userAgent;
        this.referer = referer;
    }

    @PrePersist
    void onCreate() {
        clickedAt = Instant.now();
    }
}
