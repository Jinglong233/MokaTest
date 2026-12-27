package com.mokatest.platform.demos.ai.browser;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class BrowserExploreModels {

    private BrowserExploreModels() {
    }

    public record ExploreRequest(String goal, String startUrl, String storageStatePath,
                                 int maxRounds, int replayRounds) {
        public ExploreRequest {
            if (goal == null || goal.isBlank()) {
                throw new IllegalArgumentException("goal 不能为空");
            }
            if (startUrl == null || !(startUrl.startsWith("http://") || startUrl.startsWith("https://"))) {
                throw new IllegalArgumentException("startUrl 必须是 http/https 地址");
            }
            if (maxRounds <= 0) maxRounds = 30;
            if (replayRounds <= 0) replayRounds = 2;
        }
    }

    public record DraftStep(String stepType, String stepName, Map<String, Object> stepDetail,
                            String mcpTool, Map<String, Object> mcpArguments) {
    }

    public record JournalEntry(int seq, String tool, String intent, boolean success, String summary) {
    }

    public record ReplayRound(int round, boolean passed, int completedSteps, long durationMs,
                              String failedStepName, String errorMessage) {
    }

    public record ReplayReport(boolean passed, List<ReplayRound> rounds, long totalDurationMs) {
    }

    public record ExploreResult(String status, String goal, String finishSummary,
                                int verifiedAssertions, int modelRounds, long durationMs,
                                long inputTokens, long outputTokens,
                                List<DraftStep> steps, List<JournalEntry> journal,
                                ReplayReport replayReport, String message) {
    }

    public static Map<String, Object> mapOf(Object... kv) {
        Map<String, Object> map = new LinkedHashMap<>();
        for (int i = 0; i + 1 < kv.length; i += 2) {
            map.put(String.valueOf(kv[i]), kv[i + 1]);
        }
        return map;
    }

    public static Map<String, Object> defaultSetting() {
        return mapOf("isSetting", 1,
                "preExecuteWaitingTime", 0,
                "waitingTimeAfterExecution", 0,
                "timeout", 15,
                "pauseTimeout", 30,
                "errorHandlingStrategy", "STOP",
                "screenshotConfiguration", "SCREENSHOT",
                "pageInformation", "");
    }

    public static DraftStep openPage(String url) {
        return new DraftStep("OPEN_PAGE", "打开页面 " + abbreviate(url, 40),
                mapOf("stepType", "OPEN_PAGE", "url", url, "recover", 1, "setting", defaultSetting()),
                "browser_navigate", mapOf("url", url));
    }

    static String abbreviate(String s, int max) {
        if (s == null) return "";
        return s.length() <= max ? s : s.substring(0, max) + "...";
    }
}
