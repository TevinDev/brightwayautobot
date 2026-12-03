package za.co.brightway.platform.onboarding.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "onboarding_states")
public class OnboardingState {

    /** Ordered onboarding steps in plain-language sequence. */
    public enum Step {
        BUSINESS_DETAILS, LOGO, TEMPLATE, EDIT, ADDRESS, PLAN, DONE
    }

    @Id
    private UUID id;

    private UUID userId;
    private String currentStep;
    private boolean completed;

    @JdbcTypeCode(SqlTypes.JSON)
    private Map<String, Object> stepData;

    private Instant createdAt;
    private Instant updatedAt;

    protected OnboardingState() {
    }

    public OnboardingState(UUID userId) {
        this.id = UUID.randomUUID();
        this.userId = userId;
        this.currentStep = Step.BUSINESS_DETAILS.name();
        this.stepData = new HashMap<>();
    }

    @PrePersist
    void prePersist() {
        this.createdAt = Instant.now();
        this.updatedAt = this.createdAt;
    }

    @PreUpdate
    void preUpdate() {
        this.updatedAt = Instant.now();
    }

    public UUID getId() {
        return id;
    }

    public UUID getUserId() {
        return userId;
    }

    public Step getCurrentStep() {
        return Step.valueOf(currentStep);
    }

    public void setCurrentStep(Step step) {
        this.currentStep = step.name();
        this.completed = step == Step.DONE;
    }

    public boolean isCompleted() {
        return completed;
    }

    public Map<String, Object> getStepData() {
        return stepData;
    }

    public void saveStep(Step step, Map<String, Object> data) {
        if (data != null) {
            this.stepData.put(step.name().toLowerCase(), data);
        }
    }
}
