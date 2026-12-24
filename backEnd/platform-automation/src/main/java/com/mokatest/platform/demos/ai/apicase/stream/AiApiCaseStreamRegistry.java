package com.mokatest.platform.demos.ai.apicase.stream;

import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Component
public class AiApiCaseStreamRegistry {

    private final Map<String, AiApiCaseStreamState> active = new ConcurrentHashMap<>();

    public AiApiCaseStreamState register(AiApiCaseStreamState state) {
        AiApiCaseStreamState prev = active.putIfAbsent(state.getRecordNo(), state);
        return prev == null ? state : null;
    }

    public AiApiCaseStreamState get(String recordNo) {
        return active.get(recordNo);
    }

    public boolean isActive(String recordNo) {
        AiApiCaseStreamState state = active.get(recordNo);
        return state != null && !state.isFinalized();
    }

    public void remove(String recordNo, AiApiCaseStreamState state) {
        active.remove(recordNo, state);
    }
}
