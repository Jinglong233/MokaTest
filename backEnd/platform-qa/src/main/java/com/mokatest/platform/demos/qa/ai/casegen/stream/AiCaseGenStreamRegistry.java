package com.mokatest.platform.demos.qa.ai.casegen.stream;

import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 进行中的用例生成任务注册表：一个任务同一时间只允许一个生成动作。
 */
@Component
public class AiCaseGenStreamRegistry {

    private final Map<String, AiCaseGenStreamState> active = new ConcurrentHashMap<>();

    public AiCaseGenStreamState register(AiCaseGenStreamState state) {
        AiCaseGenStreamState prev = active.putIfAbsent(state.getRecordNo(), state);
        return prev == null ? state : null;
    }

    public AiCaseGenStreamState get(String recordNo) {
        return active.get(recordNo);
    }

    public boolean isActive(String recordNo) {
        AiCaseGenStreamState state = active.get(recordNo);
        return state != null && !state.isFinalized();
    }

    public void remove(String recordNo, AiCaseGenStreamState state) {
        active.remove(recordNo, state);
    }
}
