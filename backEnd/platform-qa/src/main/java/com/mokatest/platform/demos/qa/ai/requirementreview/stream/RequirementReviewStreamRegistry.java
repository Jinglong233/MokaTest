package com.mokatest.platform.demos.qa.ai.requirementreview.stream;

import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 进行中的需求评审运行注册表。
 */
@Component
public class RequirementReviewStreamRegistry {

    private final Map<String, RequirementReviewStreamState> active = new ConcurrentHashMap<>();

    public RequirementReviewStreamState register(RequirementReviewStreamState state) {
        RequirementReviewStreamState prev = active.putIfAbsent(state.getReviewNo(), state);
        return prev == null ? state : null;
    }

    public RequirementReviewStreamState get(String reviewNo) {
        return active.get(reviewNo);
    }

    public boolean isActive(String reviewNo) {
        RequirementReviewStreamState state = active.get(reviewNo);
        return state != null && !state.isFinalized();
    }

    public void remove(String reviewNo, RequirementReviewStreamState state) {
        active.remove(reviewNo, state);
    }
}
