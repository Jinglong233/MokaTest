package com.mokatest.platform.demos.api.util;

import com.mokatest.platform.demos.api.domain.ApiRequest;

import java.net.URI;

/**
 * 试跑/调试前的目标 URL 安全校验：仅允许 http(s) 且能解析出主机名。
 * 测试平台允许访问内网/localhost 被测服务，不拦截内网地址。
 */
public final class ApiUrlSafetyChecker {

    private ApiUrlSafetyChecker() {
    }

    public static String resolveEffectiveUrl(ApiRequest request) {
        if (request == null || request.getRequestPath() == null) {
            return null;
        }
        String path = request.getRequestPath().trim();
        if (path.startsWith("http://") || path.startsWith("https://")) {
            return path;
        }
        String baseUrl = request.getEnvInfo() != null ? request.getEnvInfo().getBaseUrl() : null;
        if (baseUrl == null || baseUrl.trim().isEmpty()) {
            return path;
        }
        String base = baseUrl.trim();
        if (base.endsWith("/") && path.startsWith("/")) {
            return base + path.substring(1);
        }
        if (!base.endsWith("/") && !path.startsWith("/")) {
            return base + "/" + path;
        }
        return base + path;
    }

    /** @return null 表示通过，否则返回错误原因 */
    public static String check(ApiRequest request) {
        if (request == null) {
            return "请求配置为空";
        }
        String url = resolveEffectiveUrl(request);
        if (url == null || url.trim().isEmpty()) {
            return "请求地址不能为空";
        }
        String checkTarget = url.replaceAll("(\\$\\{|\\{\\{)[^}]+\\}\\}", "1");
        try {
            URI uri = new URI(checkTarget.trim());
            String scheme = uri.getScheme();
            if (!"http".equalsIgnoreCase(scheme) && !"https".equalsIgnoreCase(scheme)) {
                return "只允许 http:// 或 https:// 协议的请求地址";
            }
            if (uri.getHost() == null || uri.getHost().isEmpty()) {
                return "请求地址缺少有效主机名";
            }
            return null;
        } catch (Exception e) {
            return "请求地址格式不正确：" + e.getMessage();
        }
    }
}
