package com.mokatest.platform.demos.qa.ai.tool;

/**
 * 内部对话调用查询工具时传入的当前用户与项目上下文。
 *
 * @param projectId 当前项目ID
 * @param loginId 当前登录用户ID
 */
public record AgentToolContext(Integer projectId, String loginId) {

    public static final String KEY = "agentToolContext";
}
