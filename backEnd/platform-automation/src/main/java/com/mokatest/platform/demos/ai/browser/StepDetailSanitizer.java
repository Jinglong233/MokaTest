package com.mokatest.platform.demos.ai.browser;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;

import java.util.List;
import java.util.Map;

/**
 * 步骤草稿 stepDetail 结构兜底清洗，避免非对象类型的 element 字段导致 Gson 反序列化 DTO 报错。
 */
final class StepDetailSanitizer {

    private static final Gson GSON = new Gson();
    private static final List<String> ELEMENT_KEYS = List.of("element", "dragElement", "targetElement");

    private StepDetailSanitizer() {
    }

    static void normalizeElementFields(Map<String, Object> detail) {
        if (detail == null || detail.isEmpty()) return;
        for (String key : ELEMENT_KEYS) {
            Object v = detail.get(key);
            if (!(v instanceof String s)) continue;
            String t = s.trim();
            if (t.isEmpty()) {
                detail.remove(key);
            } else if (t.startsWith("{")) {
                try {
                    Map<String, Object> parsed = GSON.fromJson(t, new TypeToken<Map<String, Object>>() {}.getType());
                    detail.put(key, parsed);
                } catch (Exception e) {
                    detail.put(key, toCustomCssDto(t));
                }
            } else {
                detail.put(key, toCustomCssDto(t));
            }
        }
    }

    private static Map<String, Object> toCustomCssDto(String css) {
        return LocatorParser.elementDto(new LocatorParser.PlatformLocator("CSS", css), css, null);
    }
}
