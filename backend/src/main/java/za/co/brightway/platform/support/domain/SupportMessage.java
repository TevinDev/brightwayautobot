package za.co.brightway.platform.support.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

/** One message in a support request, from the customer or from staff. */
@Entity
@Table(name = "support_messages")
public class SupportMessage {

    @Id
    private UUID id;
    private UUID requestId;
    private UUID authorId;
    private boolean fromStaff;
    private boolean ai;
    private String body;
    private Instant createdAt;

    protected SupportMessage() {
    }

    public SupportMessage(UUID requestId, UUID authorId, boolean fromStaff, String body) {
        this.id = UUID.randomUUID();
        this.requestId = requestId;
        this.authorId = authorId;
        this.fromStaff = fromStaff;
        this.body = body;
        this.createdAt = Instant.now();
    }

    /** A reply written by the AI support assistant. It has no author account and counts as coming from Brightway. */
    public static SupportMessage fromAi(UUID requestId, String body) {
        SupportMessage m = new SupportMessage(requestId, null, true, body);
        m.ai = true;
        return m;
    }

    public boolean isAi() {
        return ai;
    }

    public UUID getId() {
        return id;
    }

    public UUID getRequestId() {
        return requestId;
    }

    public UUID getAuthorId() {
        return authorId;
    }

    public boolean isFromStaff() {
        return fromStaff;
    }

    public String getBody() {
        return body;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
