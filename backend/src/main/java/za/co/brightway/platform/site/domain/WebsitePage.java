package za.co.brightway.platform.site.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.UUID;

@Entity
@Table(name = "website_pages")
public class WebsitePage {

    @Id
    private UUID id;

    private UUID websiteId;
    private String path;
    private String title;
    private int sortOrder;

    protected WebsitePage() {
    }

    public WebsitePage(UUID websiteId, String path, String title, int sortOrder) {
        this.id = UUID.randomUUID();
        this.websiteId = websiteId;
        this.path = path;
        this.title = title;
        this.sortOrder = sortOrder;
    }

    public UUID getId() {
        return id;
    }

    public UUID getWebsiteId() {
        return websiteId;
    }

    public String getPath() {
        return path;
    }

    public String getTitle() {
        return title;
    }

    public int getSortOrder() {
        return sortOrder;
    }
}
