package com.mokatest.platform.demos.qa.ai.tool;

import cn.dev33.satoken.stp.StpUtil;
import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONArray;
import com.alibaba.fastjson.JSONObject;
import com.alibaba.fastjson.serializer.SerializerFeature;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.mokatest.platform.demos.api.domain.ApiRequest;
import com.mokatest.platform.demos.api.domain.apiEnum.ApiNodeType;
import com.mokatest.platform.demos.api.mapper.ApiRequestMapper;
import com.mokatest.platform.demos.exception.BusinessException;
import com.mokatest.platform.demos.qa.domain.Bug;
import com.mokatest.platform.demos.qa.domain.Requirement;
import com.mokatest.platform.demos.qa.domain.TestCase;
import com.mokatest.platform.demos.qa.knowledge.service.KnowledgeRetrievalService;
import com.mokatest.platform.demos.qa.mapper.BugMapper;
import com.mokatest.platform.demos.qa.mapper.RequirementMapper;
import com.mokatest.platform.demos.qa.mapper.TestCaseMapper;
import com.mokatest.platform.demos.service.ProjectPermissionChecker;
import io.modelcontextprotocol.common.McpTransportContext;
import io.modelcontextprotocol.server.McpSyncServerExchange;
import lombok.Data;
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
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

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
    private static final String API_ID_REQUIRED = "{\"error\": \"apiId 必填\"}";
    private static final String API_NOT_FOUND = "{\"error\": \"接口不存在或无权限\"}";
    private static final String CASE_NAME_REQUIRED = "{\"error\": \"caseName 必填\"}";
    private static final String CASE_DRAFT_NOTICE = "此为草稿，用户可在卡片中编辑后确认入库";
    private static final Set<String> CASE_TYPES =
            Set.of("FUNCTION", "API", "PERFORMANCE", "COMPATIBILITY", "SMOKE");
    private static final Set<String> PRIORITIES = Set.of("P0", "P1", "P2");

    private final RequirementMapper requirementMapper;
    private final TestCaseMapper testCaseMapper;
    private final BugMapper bugMapper;
    private final ApiRequestMapper apiRequestMapper;
    private final ProjectPermissionChecker projectPermissionChecker;
    private final KnowledgeRetrievalService knowledgeRetrievalService;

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
                .and(w -> w.isNull("source_drat_id").or().eq("source_drat_id", 0))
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
     * 检索当前项目知识库，返回命中的文档片段。
     *
     * @param query 检索问题或关键词，必填
     * @param toolContext 工具调用上下文
     * @return 命中片段列表 JSON；参数缺失或无权限时返回错误 JSON
     */
    @Tool(name = "search_knowledge", description = "从当前项目知识库检索与问题相关的文档片段，返回文档标题、片段内容与相似度；用户询问业务规则、领域知识或平台使用说明时调用")
    public String searchKnowledge(
            @ToolParam(description = "检索问题或关键词（必填）", required = false) String query,
            ToolContext toolContext) {
        ToolAccess access = requireAccess(toolContext, "knowledge:view");
        if (access == null) {
            return NO_PERMISSION;
        }
        if (!StringUtils.hasText(query)) {
            return "{\"error\": \"query 必填\"}";
        }
        try {
            List<Map<String, Object>> hits =
                    knowledgeRetrievalService.search(access.projectId(), query.trim(), 5);
            return JSON.toJSONString(hits);
        } catch (BusinessException e) {
            JSONObject error = new JSONObject(true);
            error.put("error", e.getMessage());
            return error.toJSONString();
        }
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
                .select("id", "req_code", "title", "description"));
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
        putKnowledge(result, retrieveRequirementKnowledge(access, requirement));
        return result.toJSONString();
    }

    /**
     * 返回指定需求的 AI 评审入口摘要，不执行评审。
     *
     * @param requirementId 需求ID，必填
     * @param toolContext 工具调用上下文
     * @return 评审入口摘要 JSON；参数缺失、需求不存在或无权限时返回错误 JSON
     */
    @Tool(name = "start_requirement_review", description = "当用户想对某个明确指定的需求进行 AI 评审时调用，传入需求ID，返回需求摘要和最近评审状态供前端展示评审入口卡片。用户未指明具体需求时先通过 search_requirements 列出候选请用户选择")
    public String startRequirementReview(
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
                .select("id", "req_code", "title", "description"));
        if (requirement == null) {
            return REQUIREMENT_NOT_FOUND;
        }
        JSONObject result = new JSONObject(true);
        result.put("mode", "review");
        result.put("requirementId", requirement.getId());
        result.put("reqCode", requirement.getReqCode());
        result.put("title", requirement.getTitle());
        result.put("lastScore", null);
        result.put("lastTime", null);
        result.put("lastStatus", null);
        putKnowledge(result, retrieveRequirementKnowledge(access, requirement));
        return JSONObject.toJSONString(result, SerializerFeature.WriteMapNullValue);
    }

    /**
     * 返回指定接口的摘要，供前端打开接口用例生成入口。
     *
     * @param apiId 接口ID，必填
     * @param toolContext 工具调用上下文
     * @return 接口摘要 JSON；参数缺失、接口不存在或无权限时返回错误 JSON
     */
    @Tool(name = "start_api_case_generation", description = "当用户已明确要为某个具体接口生成测试用例时调用，传入接口ID，系统会打开该接口的生成入口。一次只能为一个接口生成，用户尚未指明具体接口时先用 search_apis 列出候选")
    public String startApiCaseGeneration(
            @ToolParam(description = "接口ID（必填）", required = false) Integer apiId,
            ToolContext toolContext) {
        ToolAccess access = requireAccess(toolContext, "auto:api:view");
        if (access == null) {
            return NO_PERMISSION;
        }
        if (apiId == null) {
            return API_ID_REQUIRED;
        }
        ApiRequest api = apiRequestMapper.selectOne(new QueryWrapper<ApiRequest>()
                .eq("id", apiId)
                .eq("project_id", access.projectId())
                .eq("api_node", ApiNodeType.INTERFACE)
                .and(w -> w.isNull("source_drat_id").or().eq("source_drat_id", 0))
                .select("id", "api_name", "request_method", "request_path"));
        if (api == null) {
            return API_NOT_FOUND;
        }
        JSONObject result = new JSONObject(true);
        result.put("apiId", api.getId());
        result.put("name", api.getApiName());
        String method = api.getRequestMethod() != null ? api.getRequestMethod().name() : null;
        result.put("method", method);
        result.put("path", api.getRequestPath());
        putKnowledge(result, retrieveApiKnowledge(access, api, method));
        return JSONObject.toJSONString(result, SerializerFeature.WriteMapNullValue);
    }

    /**
     * 生成一条测试用例草稿，不写入数据库。
     *
     * @param caseName 用例名称，必填
     * @param caseType 用例类型，可选，默认 FUNCTION
     * @param priority 优先级，可选，默认 P2
     * @param requirementId 关联需求ID，可选
     * @param preCondition 前置条件，可选
     * @param testSteps 测试步骤列表，可选
     * @param toolContext 工具调用上下文
     * @return 用例草稿 JSON；参数缺失、需求不存在或无权限时返回错误 JSON
     */
    @Tool(name = "create_test_case", description = "生成一条步骤型测试用例草稿，返回可编辑的草稿摘要供前端展示确认卡片，不直接保存入库。仅用于功能/手工类用例；用户要为接口生成接口用例时不要调用本工具，应调用 search_apis")
    public String createTestCase(
            @ToolParam(description = "用例名称（必填）", required = false) String caseName,
            @ToolParam(description = "用例类型：FUNCTION/API/PERFORMANCE/COMPATIBILITY/SMOKE，默认 FUNCTION", required = false) String caseType,
            @ToolParam(description = "优先级：P0/P1/P2，默认 P2", required = false) String priority,
            @ToolParam(description = "关联需求ID（可选）", required = false) Integer requirementId,
            @ToolParam(description = "前置条件（可选）", required = false) String preCondition,
            @ToolParam(description = "测试步骤列表，每项包含 step 与 expected", required = false) List<TestCaseStepParam> testSteps,
            ToolContext toolContext) {
        ToolAccess access = requireAccess(toolContext, "qa:testcase:view");
        if (access == null) {
            return NO_PERMISSION;
        }
        if (!StringUtils.hasText(caseName)) {
            return CASE_NAME_REQUIRED;
        }
        if (requirementId != null) {
            Requirement requirement = requirementMapper.selectOne(new QueryWrapper<Requirement>()
                    .eq("id", requirementId)
                    .eq("project_id", access.projectId())
                    .select("id"));
            if (requirement == null) {
                return REQUIREMENT_NOT_FOUND;
            }
        }
        JSONObject draft = new JSONObject(true);
        draft.put("caseName", caseName.trim());
        draft.put("caseType", normalizeEnum(caseType, CASE_TYPES, "FUNCTION"));
        draft.put("priority", normalizeEnum(priority, PRIORITIES, "P2"));
        if (requirementId != null) {
            draft.put("requirementId", requirementId);
        }
        if (StringUtils.hasText(preCondition)) {
            draft.put("preCondition", preCondition);
        }
        JSONArray steps = new JSONArray();
        if (testSteps != null) {
            for (TestCaseStepParam item : testSteps) {
                if (item == null) {
                    continue;
                }
                JSONObject step = new JSONObject(true);
                step.put("step", item.getStep() == null ? "" : item.getStep());
                step.put("expected", item.getExpected() == null ? "" : item.getExpected());
                steps.add(step);
            }
        }
        draft.put("testSteps", steps);
        draft.put("notice", CASE_DRAFT_NOTICE);
        return draft.toJSONString();
    }

    private List<Map<String, Object>> retrieveRequirementKnowledge(ToolAccess access, Requirement requirement) {
        if (!projectPermissionChecker.hasPermissionByProjectId(
                access.projectId(), access.loginId(), "knowledge:view")) {
            return List.of();
        }
        return knowledgeRetrievalService.retrieveForRequirement(
                access.projectId(), requirement.getTitle(), requirement.getDescription());
    }

    private List<Map<String, Object>> retrieveApiKnowledge(ToolAccess access, ApiRequest api, String method) {
        if (!projectPermissionChecker.hasPermissionByProjectId(
                access.projectId(), access.loginId(), "knowledge:view")) {
            return List.of();
        }
        return knowledgeRetrievalService.retrieveForApi(
                access.projectId(), api.getApiName(), method, api.getRequestPath());
    }

    private static void putKnowledge(JSONObject result, List<Map<String, Object>> hits) {
        if (hits != null && !hits.isEmpty()) {
            result.put("knowledge", hits);
        }
    }

    private static String normalizeEnum(String value, Set<String> allowed, String fallback) {
        if (!StringUtils.hasText(value)) {
            return fallback;
        }
        String normalized = value.trim().toUpperCase(Locale.ROOT);
        return allowed.contains(normalized) ? normalized : fallback;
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

    @Data
    public static class TestCaseStepParam {
        private String step;
        private String expected;
    }
}
