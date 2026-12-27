package com.mokatest.platform.demos.ai.browser;

import java.util.Map;

public interface BrowserToolProgressListener {

    void onStart(String callId, String toolName, Map<String, Object> input);

    void onFinish(String callId, String toolName, Map<String, Object> input,
                  boolean error, String summary, long durationMs);
}
