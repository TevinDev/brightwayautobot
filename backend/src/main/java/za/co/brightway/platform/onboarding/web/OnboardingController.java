package za.co.brightway.platform.onboarding.web;

import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import za.co.brightway.platform.onboarding.domain.OnboardingState;
import za.co.brightway.platform.onboarding.service.OnboardingService;

@RestController
@RequestMapping("/api/v1/onboarding")
public class OnboardingController {

    private final OnboardingService onboarding;

    public OnboardingController(OnboardingService onboarding) {
        this.onboarding = onboarding;
    }

    @GetMapping("/state")
    public ResponseEntity<Map<String, Object>> state() {
        OnboardingState s = onboarding.stateForCurrentUser();
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("currentStep", s.getCurrentStep().name());
        body.put("completed", s.isCompleted());
        body.put("savedSteps", s.getStepData());
        return ResponseEntity.ok(body);
    }

    @PutMapping("/step/{step}")
    public ResponseEntity<Map<String, Object>> saveStep(@PathVariable String step,
                                                        @RequestBody(required = false) Map<String, Object> data) {
        OnboardingState s = onboarding.saveStep(step, data);
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("currentStep", s.getCurrentStep().name());
        body.put("completed", s.isCompleted());
        return ResponseEntity.ok(body);
    }
}
