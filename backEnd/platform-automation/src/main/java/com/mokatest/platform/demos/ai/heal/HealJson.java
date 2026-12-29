package com.mokatest.platform.demos.ai.heal;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.reflect.TypeToken;
import com.mokatest.platform.demos.domain.ui.LocatorCandidate;
import com.mokatest.platform.demos.util.JsonbEnvelopeUtils;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

public final class HealJson {

    public static final Gson GSON = new Gson();

    private HealJson() {
    }

    @SuppressWarnings("unchecked")
    public static Map<String, Object> toMap(Object value) {
        if (value == null) return null;
        try {
            String json = JsonbEnvelopeUtils.toCleanJson(value);
            if (json == null || json.isBlank()) return null;
            return GSON.fromJson(json, new TypeToken<Map<String, Object>>() {
            }.getType());
        } catch (Exception e) {
            if (value instanceof Map<?, ?> raw) {
                Map<String, Object> copy = new LinkedHashMap<>();
                raw.forEach((k, v) -> copy.put(String.valueOf(k), v));
                return copy;
            }
            return null;
        }
    }

    public static List<Map<String, Object>> fromLocatorCandidates(List<LocatorCandidate> chain) {
        List<Map<String, Object>> out = new ArrayList<>();
        if (chain == null) return out;
        for (LocatorCandidate c : chain) {
            if (c == null || isBlank(c.getValue())) continue;
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("type", c.getType() == null ? "" : c.getType().trim().toUpperCase());
            m.put("value", c.getValue());
            if (c.getScore() != null) m.put("score", c.getScore());
            out.add(m);
        }
        return out;
    }

    public static List<LocatorCandidate> toLocatorCandidates(List<Map<String, Object>> chain) {
        List<LocatorCandidate> out = new ArrayList<>();
        for (Map<String, Object> m : normalizeChain(chain)) {
            LocatorCandidate c = new LocatorCandidate();
            c.setType(String.valueOf(m.get("type")).toUpperCase());
            c.setValue(String.valueOf(m.get("value")));
            if (m.get("score") instanceof Number n) c.setScore(n.doubleValue());
            out.add(c);
        }
        return out;
    }

    public static List<Map<String, Object>> normalizeChain(List<Map<String, Object>> chain) {
        List<Map<String, Object>> out = new ArrayList<>();
        if (chain == null) return out;
        for (Map<String, Object> item : chain) {
            if (item == null) continue;
            Object typeObj = item.get("type");
            Object valueObj = item.get("value");
            if (typeObj == null || valueObj == null) continue;
            String type = typeObj.toString().trim().toUpperCase();
            String value = valueObj.toString();
            if (type.isEmpty() || value.isBlank()) continue;
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("type", type);
            m.put("value", value);
            if (item.get("score") instanceof Number n) m.put("score", n.doubleValue());
            out.add(m);
        }
        return out;
    }

    public static List<Map<String, Object>> mergeChains(List<Map<String, Object>> newChain,
                                                        List<Map<String, Object>> oldChain) {
        Map<String, Map<String, Object>> dedup = new LinkedHashMap<>();
        for (Map<String, Object> m : normalizeChain(newChain)) {
            dedup.putIfAbsent(keyOf(m), m);
        }
        for (Map<String, Object> m : normalizeChain(oldChain)) {
            dedup.putIfAbsent(keyOf(m), m);
        }
        return new ArrayList<>(dedup.values());
    }

    public static String keyOf(Map<String, Object> m) {
        return String.valueOf(m.get("type")).toUpperCase() + "|" + m.get("value");
    }

    public static List<Map<String, Object>> toChainMaps(Object chainObj) {
        List<Map<String, Object>> raw = new ArrayList<>();
        if (chainObj instanceof List<?> list) {
            for (Object o : list) {
                Map<String, Object> m = toMap(o);
                if (m != null) raw.add(m);
            }
        }
        return normalizeChain(raw);
    }

    public static String locatorFingerprint(Object elementDto) {
        Map<String, Object> m = toMap(elementDto);
        if (m == null) return "";
        Map<String, Object> norm = new LinkedHashMap<>();
        Object src = m.get("locatorSource");
        if (src != null && !src.toString().isBlank()) {
            norm.put("source", src.toString().toUpperCase());
        }
        norm.put("custom", locatorCore(m.get("customLocator")));
        norm.put("locator", locatorCore(m.get("locator")));
        return canonical(norm);
    }

    private static Map<String, Object> locatorCore(Object obj) {
        Map<String, Object> m = toMap(obj);
        Map<String, Object> out = new LinkedHashMap<>();
        if (m == null || m.isEmpty()) return out;
        if (m.get("id") != null && !m.get("id").toString().isBlank()) {
            out.put("id", m.get("id").toString());
        }
        if (m.get("locatorType") != null && !m.get("locatorType").toString().isBlank()) {
            out.put("type", m.get("locatorType").toString().toUpperCase());
        }
        if (m.get("locatorValue") != null) {
            out.put("value", m.get("locatorValue").toString());
        }
        List<Map<String, Object>> chain = new ArrayList<>();
        for (Map<String, Object> item : toChainMaps(m.get("locatorChain"))) {
            Map<String, Object> pair = new LinkedHashMap<>();
            pair.put("type", item.get("type"));
            pair.put("value", item.get("value"));
            chain.add(pair);
        }
        if (!chain.isEmpty()) out.put("chain", chain);
        return out;
    }

    public static String canonical(Object value) {
        return GSON.toJson(sortElement(GSON.toJsonTree(value)));
    }

    private static JsonElement sortElement(JsonElement element) {
        if (element == null || element.isJsonNull() || element.isJsonPrimitive()) return element;
        if (element.isJsonArray()) {
            List<JsonElement> sortedItems = new ArrayList<>();
            element.getAsJsonArray().forEach(e -> sortedItems.add(sortElement(e)));
            com.google.gson.JsonArray arr = new com.google.gson.JsonArray();
            sortedItems.forEach(arr::add);
            return arr;
        }
        JsonObject src = element.getAsJsonObject();
        TreeMap<String, JsonElement> tree = new TreeMap<>(Comparator.naturalOrder());
        for (Map.Entry<String, JsonElement> entry : src.entrySet()) {
            tree.put(entry.getKey(), sortElement(entry.getValue()));
        }
        JsonObject sorted = new JsonObject();
        for (Map.Entry<String, JsonElement> entry : tree.entrySet()) {
            sorted.add(entry.getKey(), entry.getValue());
        }
        return sorted;
    }

    public static JsonObject parseObjectTolerant(String text) {
        if (text == null || text.isBlank()) return null;
        String cleaned = text.replaceAll("(?s)<think>.*?</think>", "")
                .replaceAll("(?s)```(?:json|JSON)?", "").trim();
        int start = cleaned.indexOf('{');
        if (start >= 0) {
            int end = matchingBracket(cleaned, start, '{', '}');
            if (end < 0) end = cleaned.lastIndexOf('}');
            if (end > start) {
                String sub = cleaned.substring(start, end + 1);
                JsonObject obj = tryParseObj(sub);
                if (obj != null) return obj;
            }
        }
        return null;
    }

    private static JsonObject tryParseObj(String json) {
        try {
            return JsonParser.parseString(json).getAsJsonObject();
        } catch (Exception e) {
            try {
                return JsonParser.parseString(json.replaceAll(",\\s*([}\\]])", "$1")).getAsJsonObject();
            } catch (Exception ignored) {
                return null;
            }
        }
    }

    public static int matchingBracket(String text, int start, char open, char close) {
        int depth = 0;
        char quote = 0;
        for (int i = start; i < text.length(); i++) {
            char c = text.charAt(i);
            if (quote != 0) {
                if (c == '\\') i++;
                else if (c == quote) quote = 0;
                continue;
            }
            if (c == '\'' || c == '"') quote = c;
            else if (c == open) depth++;
            else if (c == close && --depth == 0) return i;
        }
        return -1;
    }

    public static boolean isBlank(String s) {
        return s == null || s.isBlank();
    }

    public static String abbreviate(String s, int max) {
        if (s == null) return "";
        return s.length() <= max ? s : s.substring(0, max) + "...";
    }
}
