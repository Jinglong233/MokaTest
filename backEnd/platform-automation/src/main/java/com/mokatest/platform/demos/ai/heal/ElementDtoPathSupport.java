package com.mokatest.platform.demos.ai.heal;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class ElementDtoPathSupport {

    private ElementDtoPathSupport() {
    }

    /**
     * 在已转成可变 Java Map 的 stepDetail 中返回目标 ElementDTO Map（保持对 detail 的原地引用，供写回修改）。
     */
    @SuppressWarnings("unchecked")
    public static Map<String, Object> findTargetElementMap(Map<String, Object> detail,
                                                           String targetType,
                                                           String elementField,
                                                           String assertLocation,
                                                           Integer assertIndex) {
        if (detail == null) return null;
        if ("ASSERT_ELEMENT".equals(targetType) && "POST_ASSERT".equals(assertLocation)) {
            Object listObj = detail.get("assertList");
            if (!(listObj instanceof List<?> list) || assertIndex == null
                    || assertIndex < 0 || assertIndex >= list.size()) {
                return null;
            }
            Object item = list.get(assertIndex);
            if (!(item instanceof Map<?, ?>)) return null;
            Object el = ((Map<?, ?>) item).get(HealJson.isBlank(elementField) ? "element" : elementField);
            return el instanceof Map<?, ?> ? (Map<String, Object>) el : null;
        }
        String key = HealJson.isBlank(elementField) ? "element" : elementField;
        Object el = detail.get(key);
        return el instanceof Map<?, ?> ? (Map<String, Object>) el : null;
    }

    public static Map<String, Object> applyCustomChainToTarget(Map<String, Object> detail,
                                                               String targetType,
                                                               String elementField,
                                                               String assertLocation,
                                                               Integer assertIndex,
                                                               List<Map<String, Object>> newChain,
                                                               String fallbackName) {
        Map<String, Object> target = findTargetElementMap(detail, targetType, elementField, assertLocation, assertIndex);
        if (target == null) {
            throw new IllegalArgumentException("未找到目标元素定位字段");
        }
        List<Map<String, Object>> chain = HealJson.normalizeChain(newChain);
        if (chain.isEmpty()) {
            throw new IllegalArgumentException("新定位链不能为空");
        }
        Map<String, Object> custom = target.get("customLocator") instanceof Map<?, ?>
                ? new LinkedHashMap<>(HealJson.toMap(target.get("customLocator"))) : new LinkedHashMap<>();
        Map<String, Object> first = chain.get(0);
        custom.put("locatorType", first.get("type"));
        custom.put("locatorValue", first.get("value"));
        custom.put("locatorChain", chain);
        if (custom.get("elementName") == null || custom.get("elementName").toString().isBlank()) {
            if (!HealJson.isBlank(fallbackName)) custom.put("elementName", fallbackName);
        }
        target.put("customLocator", custom);
        target.put("locatorSource", "CUSTOM");
        return target;
    }
}
