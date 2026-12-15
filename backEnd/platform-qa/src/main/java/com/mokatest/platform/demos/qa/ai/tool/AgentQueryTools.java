package com.mokatest.platform.demos.qa.ai.tool;

import cn.dev33.satoken.stp.StpUtil;
import com.alibaba.fastjson.JSONArray;
import com.alibaba.fastjson.JSONObject;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.mokatest.platform.demos.api.domain.ApiRequest;
import com.mokatest.platform.demos.api.domain.apiEnum.ApiNodeType;
import com.mokatest.platform.demos.api.mapper.ApiRequestMapper;
import com.mokatest.platform.demos.qa.domain.Bug;
import com.mokatest.platform.demos.qa.domain.Requirement;
import com.mokatest.platform.demos.qa.domain.TestCase;
import com.mokatest.platform.demos.qa.mapper.BugMapper;
import com.mokatest.platform.demos.qa.mapper.RequirementMapper;
import com.mokatest.platform.demos.qa.mapper.TestCaseMapper;
import com.mokatest.platform.demos.service.ProjectPermissionChecker;
import io.modelcontextprotocol.common.McpTransportContext;
import io.modelcontextprotocol.server.McpSyncServerExchange;
import lombok.RequiredArgsConstructor;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.mcp.McpToolUtils;
import org.springframework.ai.support.ToolCallbacks;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.ToolCallbackProvider;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.util.List;
import java.util.Optional;

/**
 * 对话查询工具：既供内部 ChatClient 工具调用，也通过 MCP 对外暴露同一批工具。
 *
 * 所有查询都限定在当前项目内，并在执行前校验当前登录用户的项目权限；
 * 内部调用从 {@link AgentToolContext} 获取项目与用户，MCP 调用从请求头上下文获取。
 */
@Component
@RequiredArgsConstructor
public class AgentQueryTools implements ToolCallbackProvider {

    private static final String NO_PERMISSION = "{\"error\":\"无权限调用此工具\"}";
    private static final String REQUIREMENT_ID_REQUIRED = "{\"error\": \"requirementId 必填\"}";
    private static final String REQUIREMENT_NOT_FOUND = "{\"error\": \"需求不存在\"}";
    private static final String KEYWORD_REQUIRED = "{\"error\": \"keyword 必填\"}";

    private final RequirementMapper requirementMapper;
    private final TestCaseMapper testCaseMapper;
    private final BugMapper bugMapper;
    private final ApiRequestMapper apiRequestMapper;
    private final ProjectPermissionChecker projectPermissionChecker;

    @Override
    public ToolCallback[] getToolCallbacks() {
        return ToolCallbacks.from(this);
    }

    /**
     * 搜索当前项目的需求列表。
     *
     * @param keyword 需求标题或需求编号关键词，可为空
     * @param toolContext 工具调用上下文
     * @return 需求列表 JSON；无权限时返回错误 JSON
     */
    @Tool(name = "search_requirements", description = "按关键词搜索当前项目的需求列表，返回需求编号、标题、状态、优先级；未提供关键词时返回最近 20 条需求")
    public String searchRequirements(
            @ToolParam(description = "需求标题或需求编号关键词，可为空", required = false) String keyword,
            ToolContext toolContext) {
        ToolAccess access = requireAccess(toolContext, "qa:requirement:view");
        if (access == null) {
            return NO_PERMISSION;
        }
        QueryWrapper<Requirement> query = new QueryWrapper<>();
        query.eq("project_id", access.projectId())
                .select("id", "req_code", "title", "status", "priority")
                .orderByDesc("create_time")
                .last("limit 20");
        if (StringUtils.hasText(keyword)) {
            String kw = keyword.trim();
            query.and(w -> w.like("title", kw).or().like("req_code", kw));
        }
        List<Requirement> list = requirementMapper.selectList(query);
        JSONArray result = new JSONArray();
        for (Requirement item : list) {
            JSONObject row = new JSONObject(true);
            row.put("id", item.getId());
            row.put("reqCode", item.getReqCode());
            row.put("title", item.getTitle());
            row.put("status", item.getStatus());
            row.put("priority", item.getPriority());
            result.add(row);
        }
        return result.toJSONString();
    }

    /**
     * 搜索当前项目的测试用例列表。
     *
     * @param keyword 用例名称关键词，可为空
     * @param toolContext 工具调用上下文
     * @return 用例列表 JSON；无权限时返回错误 JSON
     */
    @Tool(name = "search_cases", description = "按关键词搜索当前项目的测试用例列表，返回用例编号、名称、类型、优先级；未提供关键词时返回最近 20 条用例")
    public String searchCases(
            @ToolParam(description = "用例名称关键词，可为空", required = false) String keyword,
            ToolContext toolContext) {
        ToolAccess access = requireAccess(toolContext, "qa:testcase:view");
        if (access == null) {
            return NO_PERMISSION;
        }
        QueryWrapper<TestCase> query = new QueryWrapper<>();
        query.eq("project_id", access.projectId())
                .select("id", "case_code", "case_name", "case_type", "priority")
                .orderByDesc("create_time")
                .last("limit 20");
        if (StringUtils.hasText(keyword)) {
            query.like("case_name", keyword.trim());
        }
        List<TestCase> list = testCaseMapper.selectList(query);
        JSONArray result = new JSONArray();
        for (TestCase item : list) {
            JSONObject row = new JSONObject(true);
            row.put("id", item.getId());
            row.put("caseCode", item.getCaseCode());
            row.put("caseName", item.getCaseName());
            row.put("caseType", item.getCaseType());
            row.put("priority", item.getPriority());
            result.add(row);
        }
        return result.toJSONString();
    }

    /**
     * 搜索当前项目的 BUG 列表。
     *
     * @param keyword BUG 标题关键词，可为空
     * @param toolContext 工具调用上下文
     * @return BUG 列表 JSON；无权限时返回错误 JSON
     */
    @Tool(name = "search_bugs", description = "按关键词搜索当前项目的 BUG 列表，返回 BUG 编号、标题、严重程度、状态；未提供关键词时返回最近 20 条 BUG")
    public String searchBugs(
            @ToolParam(description = "BUG 标题关键词，可为空", required = false) String keyword,
            ToolContext toolContext) {
        ToolAccess access = requireAccess(toolContext, "qa:bug:view");
        if (access == null) {
            return NO_PERMISSION;
        }
        QueryWrapper<Bug> query = new QueryWrapper<>();
        query.eq("project_id", access.projectId())
                .select("id", "bug_code", "title", "severity", "status")
                .orderByDesc("create_time")
                .last("limit 20");
        if (StringUtils.hasText(keyword)) {
            query.like("title", keyword.trim());
        }
        List<Bug> list = bugMapper.selectList(query);
        JSONArray result = new JSONArray();
        for (Bug item : list) {
            JSONObject row = new JSONObject(true);
            row.put("id", item.getId());
            row.put("bugCode", item.getBugCode());
            row.put("title", item.getTitle());
            row.put("severity", item.getSeverity());
            row.put("status", item.getStatus());
            result.add(row);
        }
        return result.toJSONString();
    }

    /**
     * 查询指定需求的详情以及关联用例数、BUG 数。
     *
     * @param requirementId 需求ID，必填
     * @param toolContext 工具调用上下文
     * @return 需求血缘统计 JSON；参数缺失、需求不存在或无权限时返回错误 JSON
     */
    @Tool(name = "get_requirement_trace", description = "查询需求血缘统计：需求详情 + 关联用例数 + 关联 BUG 数")
    public String getRequirementTrace(
            @ToolParam(description = "需求ID（必填）", required = false) Integer requirementId,
            ToolContext toolContext) {
        ToolAccess access = requireAccess(toolContext, "qa:requirement:view");
        if (access == null) {
            return NO_PERMISSION;
        }
        if (requirementId == null) {
            return REQUIREMENT_ID_REQUIRED;
        }
        Requirement requirement = requirementMapper.selectOne(new QueryWrapper<Requirement>()
                .eq("id", requirementId)
                .eq("project_id", access.projectId())
                .select("id", "req_code", "title", "status", "priority"));
        if (requirement == null) {
            return REQUIREMENT_NOT_FOUND;
        }
        Long caseCount = testCaseMapper.selectCount(new QueryWrapper<TestCase>()
                .eq("project_id", access.projectId())
                .eq("requirement_id", requirementId));
        Long bugCount = bugMapper.selectCount(new QueryWrapper<Bug>()
                .eq("project_id", access.projectId())
                .eq("requirement_id", requirementId));
        JSONObject result = new JSONObject(true);
        result.put("reqCode", requirement.getReqCode());
        result.put("title", requirement.getTitle());
        result.put("status", requirement.getStatus());
        result.put("priority", requirement.getPriority());
        result.put("caseCount", caseCount);
        result.put("bugCount", bugCount);
        return result.toJSONString();
    }

    /**
     * 搜索当前项目的 API 接口候选。
     *
     * @param keyword 接口名称或请求路径关键词，必填
     * @param toolContext 工具调用上下文
     * @return 接口候选列表 JSON；参数缺失或无权限时返回错误 JSON
     */
    @Tool(name = "search_apis", description = "搜索当前项目中的 API 接口，按接口名称或请求路径模糊匹配，返回候选接口列表（最多 10 条，含 id、名称、请求方法、路径）；用户想为接口生成测试用例但未指明具体接口，或提供了接口关键词时调用")
    public String searchApis(
            @ToolParam(description = "接口名称或请求路径关键词（必填）", required = false) String keyword,
            ToolContext toolContext) {
        ToolAccess access = requireAccess(toolContext, "auto:api:view");
        if (access == null) {
            return NO_PERMISSION;
        }
        if (!StringUtils.hasText(keyword)) {
            return KEYWORD_REQUIRED;
        }
        String kw = keyword.trim();
        List<ApiRequest> apis = apiRequestMapper.selectList(new QueryWrapper<ApiRequest>()
                .eq("project_id", access.projectId())
                .eq("api_node", ApiNodeType.INTERFACE)
                .and(w -> w.like("api_name", kw).or().like("request_path", kw))
                .select("id", "api_name", "request_method", "request_path")
                .last("limit 10"));
        JSONArray result = new JSONArray();
        for (ApiRequest api : apis) {
            JSONObject row = new JSONObject(true);
            row.put("id", api.getId());
            row.put("name", api.getApiName());
            row.put("method", api.getRequestMethod() != null ? api.getRequestMethod().name() : null);
            row.put("path", api.getRequestPath());
            result.add(row);
        }
        return result.toJSONString();
    }

    /**
     * 查询指定需求的生成用例入口摘要，不执行用例生成。
     *
     * @param requirementId 需求ID，必填
     * @param toolContext 工具调用上下文
     * @return 入口卡片摘要 JSON；参数缺失、需求不存在或无权限时返回错误 JSON
     */
    @Tool(name = "start_case_generation", description = "为用户指定需求打开 AI 生成用例入口卡片，只返回入口摘要供前端展示跳转卡片，不直接生成用例或返回用例正文。调用前需先通过 search_requirements 确定需求 ID；用户未指明需求或匹配到多个需求时先与用户确认")
    public String startCaseGeneration(
            @ToolParam(description = "需求ID（必填）", required = false) Integer requirementId,
            ToolContext toolContext) {
        ToolAccess access = requireAccess(toolContext, "qa:requirement:view");
        if (access == null) {
            return NO_PERMISSION;
        }
        if (requirementId == null) {
            return REQUIREMENT_ID_REQUIRED;
        }
        Requirement requirement = requirementMapper.selectOne(new QueryWrapper<Requirement>()
                .eq("id", requirementId)
                .eq("project_id", access.projectId())
                .select("id", "req_code", "title"));
        if (requirement == null) {
            return REQUIREMENT_NOT_FOUND;
        }
        Long caseCount = testCaseMapper.selectCount(new QueryWrapper<TestCase>()
                .eq("project_id", access.projectId())
                .eq("requirement_id", requirementId));
        JSONObject result = new JSONObject(true);
        result.put("mode", "casegen");
        result.put("requirementId", requirement.getId());
        result.put("reqCode", requirement.getReqCode());
        result.put("title", requirement.getTitle());
        result.put("caseCount", caseCount);
        return result.toJSONString();
    }

    private ToolAccess requireAccess(ToolContext toolContext, String permissionCode) {
        ToolAccess access = resolveAccess(toolContext);
        if (access == null) {
            return null;
        }
        if (!projectPermissionChecker.hasPermissionByProjectId(
                access.projectId(), access.loginId(), permissionCode)) {
            return null;
        }
        return access;
    }

    private ToolAccess resolveAccess(ToolContext toolContext) {
        if (toolContext == null) {
            return null;
        }
        Object internal = toolContext.getContext().get(AgentToolContext.KEY);
        if (internal instanceof AgentToolContext context) {
            if (context.projectId() == null || !StringUtils.hasText(context.loginId())) {
                return null;
            }
            return new ToolAccess(context.projectId(), context.loginId());
        }
        Optional<McpSyncServerExchange> exchange = McpToolUtils.getMcpExchange(toolContext);
        if (exchange.isEmpty()) {
            return null;
        }
        McpTransportContext transportContext = exchange.get().transportContext();
        if (transportContext == null) {
            return null;
        }
        Integer projectId = parseInteger(asString(transportContext.get("x-project-id")));
        String loginId = resolveLoginId(asString(transportContext.get("authorization")));
        if (projectId == null || !StringUtils.hasText(loginId)) {
            return null;
        }
        return new ToolAccess(projectId, loginId);
    }

    private static String resolveLoginId(String token) {
        if (!StringUtils.hasText(token)) {
            return null;
        }
        String raw = token.trim();
        if (raw.regionMatches(true, 0, "Bearer ", 0, 7)) {
            raw = raw.substring(7).trim();
        }
        if (!StringUtils.hasText(raw)) {
            return null;
        }
        try {
            Object loginId = StpUtil.getLoginIdByToken(raw);
            return loginId == null ? null : String.valueOf(loginId);
        } catch (Exception e) {
            return null;
        }
    }

    private static String asString(Object value) {
        return value == null ? null : String.valueOf(value);
    }

    private static Integer parseInteger(String value) {
        if (!StringUtils.hasText(value)) {
            return null;
        }
        try {
            return Integer.valueOf(value.trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private record ToolAccess(Integer projectId, String loginId) {
    }
}
