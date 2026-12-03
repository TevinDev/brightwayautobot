package za.co.brightway.platform.site.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "page_sections")
public class PageSection {

    @Id
    private UUID id;

    private UUID pageId;
    private String sectionType;

    @JdbcTypeCode(SqlTypes.JSON)
    private Map<String, Object> content;

    private int sortOrder;
    private boolean visible;
    private Instant updatedAt;

    protected PageSection() {
    }

    public PageSection(UUID pageId, String sectionType, Map<String, Object> content, int sortOrder, boolean visible) {
        this.id = UUID.randomUUID();
        this.pageId = pageId;
        this.sectionType = sectionType;
        this.content = new LinkedHashMap<>(content);
        this.sortOrder = sortOrder;
        this.visible = visible;
        this.updatedAt = Instant.now();
    }

    public void replaceContent(Map<String, Object> newContent) {
        this.content = new LinkedHashMap<>(newContent);
        touch();
    }

    public void changeVisibility(boolean newVisible) {
        this.visible = newVisible;
        touch();
    }

    public void changeSortOrder(int newSortOrder) {
        this.sortOrder = newSortOrder;
        touch();
    }

    private void touch() {
        this.updatedAt = Instant.now();
    }

    public UUID getId() {
        return id;
    }

    public UUID getPageId() {
        return pageId;
    }

    public String getSectionType() {
        return sectionType;
    }

    public Map<String, Object> getContent() {
        return content;
    }

    public int getSortOrder() {
        return sortOrder;
    }

    public boolean isVisible() {
        return visible;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
