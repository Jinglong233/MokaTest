package com.mokatest.platform.demos.qa.ai.tool;

import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.mokatest.platform.demos.api.domain.ApiRequest;
import com.mokatest.platform.demos.api.domain.apiEnum.RequestMethod;
import com.mokatest.platform.demos.api.mapper.ApiRequestMapper;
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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.mcp.McpToolUtils;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class AgentQueryToolsTest {

    private RequirementMapper requirementMapper;
    private TestCaseMapper testCaseMapper;
    private BugMapper bugMapper;
    private ApiRequestMapper apiRequestMapper;
    private ProjectPermissionChecker permissionChecker;
    private KnowledgeRetrievalService knowledgeRetrievalService;
    private AgentQueryTools tools;

    @BeforeEach
    void setUp() {
        requirementMapper = mock(RequirementMapper.class);
        testCaseMapper = mock(TestCaseMapper.class);
        bugMapper = mock(BugMapper.class);
        apiRequestMapper = mock(ApiRequestMapper.class);
        permissionChecker = mock(ProjectPermissionChecker.class);
        knowledgeRetrievalService = mock(KnowledgeRetrievalService.class);
        tools = new AgentQueryTools(requirementMapper, testCaseMapper, bugMapper,
                apiRequestMapper, permissionChecker, knowledgeRetrievalService);
    }

    @Test
    void exposesToolListWithParameterSchema() {
        Map<String, ToolDefinition> definitions = Arrays.stream(tools.getToolCallbacks())
                .map(ToolCallback::getToolDefinition)
                .collect(Collectors.toMap(ToolDefinition::name, definition -> definition));

        assertThat(definitions.keySet()).containsExactlyInAnyOrder(
                "search_requirements", "search_cases", "search_bugs",
                "get_requirement_trace", "search_apis", "start_case_generation",
                "start_requirement_review",
                "start_api_case_generation", "create_test_case", "search_knowledge");
        assertThat(definitions.get("search_requirements").inputSchema())
                .contains("\"keyword\"")
                .doesNotContain("toolContext");
        assertThat(definitions.get("get_requirement_trace").inputSchema())
                .contains("\"requirementId\"");
        assertThat(definitions.get("search_apis").inputSchema())
                .contains("\"keyword\"");
        assertThat(definitions.get("start_case_generation").inputSchema())
                .contains("\"requirementId\"")
                .doesNotContain("toolContext");
        assertThat(definitions.get("start_requirement_review").inputSchema())
                .contains("\"requirementId\"")
                .doesNotContain("toolContext");
        assertThat(definitions.get("start_api_case_generation").inputSchema())
                .contains("\"apiId\"")
                .doesNotContain("toolContext");
        assertThat(definitions.get("create_test_case").inputSchema())
                .contains("\"caseName\"")
                .contains("\"testSteps\"")
                .doesNotContain("toolContext");
    }

    @Test
    void permissionDeniedReturnsErrorWithoutQuerying() {
        when(permissionChecker.hasPermissionByProjectId(7, "7", "qa:requirement:view")).thenReturn(false);

        String result = tools.searchRequirements("登录", internalContext(7, "7"));

        assertThat(result).isEqualTo("{\"error\":\"无权限调用此工具\"}");
        verifyNoInteractions(requirementMapper);
    }

    @Test
    void searchRequirementsProjectsFieldsAndScopesToProject() {
        when(permissionChecker.hasPermissionByProjectId(7, "7", "qa:requirement:view")).thenReturn(true);
        Requirement requirement = new Requirement();
        requirement.setId(3);
        requirement.setReqCode("REQ-3");
        requirement.setTitle("登录需求");
        requirement.setStatus("OPEN");
        requirement.setPriority("P1");
        when(requirementMapper.selectList(any(QueryWrapper.class))).thenReturn(List.of(requirement));

        String result = tools.searchRequirements("登录", internalContext(7, "7"));

        assertThat(result).isEqualTo(
                "[{\"id\":3,\"reqCode\":\"REQ-3\",\"title\":\"登录需求\",\"status\":\"OPEN\",\"priority\":\"P1\"}]");
        @SuppressWarnings("unchecked")
        ArgumentCaptor<QueryWrapper<Requirement>> queryCaptor = ArgumentCaptor.forClass(QueryWrapper.class);
        verify(requirementMapper).selectList(queryCaptor.capture());
        QueryWrapper<Requirement> query = queryCaptor.getValue();
        assertThat(query.getSqlSegment()).contains("project_id").contains("title").contains("req_code");
        assertThat(query.getParamNameValuePairs().values()).contains(7, "%登录%");
    }

    @Test
    void searchCasesAndBugsProjectFields() {
        when(permissionChecker.hasPermissionByProjectId(7, "7", "qa:testcase:view")).thenReturn(true);
        when(permissionChecker.hasPermissionByProjectId(7, "7", "qa:bug:view")).thenReturn(true);
        TestCase testCase = new TestCase();
        testCase.setId(4);
        testCase.setCaseCode("TC-4");
        testCase.setCaseName("登录用例");
        testCase.setCaseType("FUNCTION");
        testCase.setPriority("P0");
        when(testCaseMapper.selectList(any(QueryWrapper.class))).thenReturn(List.of(testCase));
        Bug bug = new Bug();
        bug.setId(5);
        bug.setBugCode("BUG-5");
        bug.setTitle("登录失败");
        bug.setSeverity("HIGH");
        bug.setStatus("OPEN");
        when(bugMapper.selectList(any(QueryWrapper.class))).thenReturn(List.of(bug));

        String caseResult = tools.searchCases(null, internalContext(7, "7"));
        String bugResult = tools.searchBugs("", internalContext(7, "7"));

        assertThat(caseResult).isEqualTo(
                "[{\"id\":4,\"caseCode\":\"TC-4\",\"caseName\":\"登录用例\",\"caseType\":\"FUNCTION\",\"priority\":\"P0\"}]");
        assertThat(bugResult).isEqualTo(
                "[{\"id\":5,\"bugCode\":\"BUG-5\",\"title\":\"登录失败\",\"severity\":\"HIGH\",\"status\":\"OPEN\"}]");
    }

    @Test
    void requirementTraceRequiresIdAndReturnsCounts() {
        when(permissionChecker.hasPermissionByProjectId(7, "7", "qa:requirement:view")).thenReturn(true);

        assertThat(tools.getRequirementTrace(null, internalContext(7, "7")))
                .isEqualTo("{\"error\": \"requirementId 必填\"}");
        verifyNoInteractions(requirementMapper);

        Requirement requirement = new Requirement();
        requirement.setReqCode("REQ-8");
        requirement.setTitle("支付需求");
        requirement.setStatus("DONE");
        requirement.setPriority("P2");
        when(requirementMapper.selectOne(any(QueryWrapper.class))).thenReturn(requirement);
        when(testCaseMapper.selectCount(any(QueryWrapper.class))).thenReturn(3L);
        when(bugMapper.selectCount(any(QueryWrapper.class))).thenReturn(2L);

        String result = tools.getRequirementTrace(8, internalContext(7, "7"));

        assertThat(result).isEqualTo(
                "{\"reqCode\":\"REQ-8\",\"title\":\"支付需求\",\"status\":\"DONE\",\"priority\":\"P2\",\"caseCount\":3,\"bugCount\":2}");

        when(requirementMapper.selectOne(any(QueryWrapper.class))).thenReturn(null);
        assertThat(tools.getRequirementTrace(9, internalContext(7, "7")))
                .isEqualTo("{\"error\": \"需求不存在\"}");
    }

    @Test
    void searchApisRequiresKeywordAndProjectsFields() {
        when(permissionChecker.hasPermissionByProjectId(7, "7", "auto:api:view")).thenReturn(true);

        assertThat(tools.searchApis(" ", internalContext(7, "7")))
                .isEqualTo("{\"error\": \"keyword 必填\"}");
        verifyNoInteractions(apiRequestMapper);

        ApiRequest api = new ApiRequest();
        api.setId(11);
        api.setApiName("登录接口");
        api.setRequestMethod(RequestMethod.POST);
        api.setRequestPath("/api/login");
        when(apiRequestMapper.selectList(any(QueryWrapper.class))).thenReturn(List.of(api));

        String result = tools.searchApis("login", internalContext(7, "7"));

        assertThat(result).isEqualTo(
                "[{\"id\":11,\"name\":\"登录接口\",\"method\":\"POST\",\"path\":\"/api/login\"}]");
        @SuppressWarnings("unchecked")
        ArgumentCaptor<QueryWrapper<ApiRequest>> queryCaptor = ArgumentCaptor.forClass(QueryWrapper.class);
        verify(apiRequestMapper).selectList(queryCaptor.capture());
        assertThat(queryCaptor.getValue().getSqlSegment())
                .contains("project_id").contains("api_node").contains("source_drat_id");
        assertThat(queryCaptor.getValue().getParamNameValuePairs().values()).contains(7, 0);
    }

    @Test
    void startCaseGenerationReturnsEntrySummaryWithoutGenerating() {
        when(permissionChecker.hasPermissionByProjectId(7, "7", "qa:requirement:view")).thenReturn(true);

        assertThat(tools.startCaseGeneration(null, internalContext(7, "7")))
                .isEqualTo("{\"error\": \"requirementId 必填\"}");
        verifyNoInteractions(requirementMapper, testCaseMapper);

        Requirement requirement = new Requirement();
        requirement.setId(8);
        requirement.setReqCode("REQ-8");
        requirement.setTitle("支付需求");
        when(requirementMapper.selectOne(any(QueryWrapper.class))).thenReturn(requirement);
        when(testCaseMapper.selectCount(any(QueryWrapper.class))).thenReturn(5L);

        String result = tools.startCaseGeneration(8, internalContext(7, "7"));

        assertThat(result).isEqualTo(
                "{\"mode\":\"casegen\",\"requirementId\":8,\"reqCode\":\"REQ-8\",\"title\":\"支付需求\",\"caseCount\":5}");

        @SuppressWarnings("unchecked")
        ArgumentCaptor<QueryWrapper<Requirement>> requirementQuery = ArgumentCaptor.forClass(QueryWrapper.class);
        verify(requirementMapper).selectOne(requirementQuery.capture());
        assertThat(requirementQuery.getValue().getSqlSegment()).contains("project_id");
        assertThat(requirementQuery.getValue().getParamNameValuePairs().values()).contains(7, 8);

        @SuppressWarnings("unchecked")
        ArgumentCaptor<QueryWrapper<TestCase>> caseQuery = ArgumentCaptor.forClass(QueryWrapper.class);
        verify(testCaseMapper).selectCount(caseQuery.capture());
        assertThat(caseQuery.getValue().getSqlSegment()).contains("project_id").contains("requirement_id");
        assertThat(caseQuery.getValue().getParamNameValuePairs().values()).contains(7, 8);

        when(requirementMapper.selectOne(any(QueryWrapper.class))).thenReturn(null);
        assertThat(tools.startCaseGeneration(9, internalContext(7, "7")))
                .isEqualTo("{\"error\": \"需求不存在\"}");
    }

    @Test
    void startCaseGenerationPermissionDeniedReturnsErrorWithoutQuerying() {
        when(permissionChecker.hasPermissionByProjectId(7, "7", "qa:requirement:view")).thenReturn(false);

        assertThat(tools.startCaseGeneration(8, internalContext(7, "7")))
                .isEqualTo("{\"error\":\"无权限调用此工具\"}");
        verifyNoInteractions(requirementMapper, testCaseMapper);
    }

    @Test
    void startRequirementReviewRequiresIdAndReturnsReviewEntry() {
        when(permissionChecker.hasPermissionByProjectId(7, "7", "qa:requirement:view")).thenReturn(true);

        assertThat(tools.startRequirementReview(null, internalContext(7, "7")))
                .isEqualTo("{\"error\": \"requirementId 必填\"}");
        verifyNoInteractions(requirementMapper);

        Requirement requirement = new Requirement();
        requirement.setId(8);
        requirement.setReqCode("REQ-8");
        requirement.setTitle("支付需求");
        when(requirementMapper.selectOne(any(QueryWrapper.class))).thenReturn(requirement);

        String result = tools.startRequirementReview(8, internalContext(7, "7"));

        assertThat(result).isEqualTo(
                "{\"mode\":\"review\",\"requirementId\":8,\"reqCode\":\"REQ-8\",\"title\":\"支付需求\","
                        + "\"lastScore\":null,\"lastTime\":null,\"lastStatus\":null}");
        @SuppressWarnings("unchecked")
        ArgumentCaptor<QueryWrapper<Requirement>> queryCaptor = ArgumentCaptor.forClass(QueryWrapper.class);
        verify(requirementMapper).selectOne(queryCaptor.capture());
        assertThat(queryCaptor.getValue().getSqlSegment()).contains("project_id").contains("id");
        assertThat(queryCaptor.getValue().getParamNameValuePairs().values()).contains(7, 8);

        when(requirementMapper.selectOne(any(QueryWrapper.class))).thenReturn(null);
        assertThat(tools.startRequirementReview(9, internalContext(7, "7")))
                .isEqualTo("{\"error\": \"需求不存在\"}");
    }

    @Test
    void startApiCaseGenerationScopesToProjectInterfaceAndReturnsSummary() {
        when(permissionChecker.hasPermissionByProjectId(7, "7", "auto:api:view")).thenReturn(true);

        assertThat(tools.startApiCaseGeneration(null, internalContext(7, "7")))
                .isEqualTo("{\"error\": \"apiId 必填\"}");
        verifyNoInteractions(apiRequestMapper);

        ApiRequest api = new ApiRequest();
        api.setId(12);
        api.setApiName("登录接口");
        api.setRequestMethod(RequestMethod.POST);
        api.setRequestPath("/api/login");
        when(apiRequestMapper.selectOne(any(QueryWrapper.class))).thenReturn(api);

        String result = tools.startApiCaseGeneration(12, internalContext(7, "7"));

        assertThat(result).isEqualTo(
                "{\"apiId\":12,\"name\":\"登录接口\",\"method\":\"POST\",\"path\":\"/api/login\"}");
        @SuppressWarnings("unchecked")
        ArgumentCaptor<QueryWrapper<ApiRequest>> queryCaptor = ArgumentCaptor.forClass(QueryWrapper.class);
        verify(apiRequestMapper).selectOne(queryCaptor.capture());
        QueryWrapper<ApiRequest> query = queryCaptor.getValue();
        assertThat(query.getSqlSegment()).contains("project_id").contains("api_node").contains("id")
                .contains("source_drat_id");
        assertThat(query.getParamNameValuePairs().values()).contains(7, 12, 0);

        when(apiRequestMapper.selectOne(any(QueryWrapper.class))).thenReturn(null);
        assertThat(tools.startApiCaseGeneration(13, internalContext(7, "7")))
                .isEqualTo("{\"error\": \"接口不存在或无权限\"}");
    }

    @Test
    void createTestCaseReturnsEditableDraftWithoutSaving() {
        when(permissionChecker.hasPermissionByProjectId(7, "7", "qa:testcase:view")).thenReturn(true);
        Requirement requirement = new Requirement();
        requirement.setId(8);
        when(requirementMapper.selectOne(any(QueryWrapper.class))).thenReturn(requirement);
        AgentQueryTools.TestCaseStepParam step = new AgentQueryTools.TestCaseStepParam();
        step.setStep("输入账号密码");
        step.setExpected("登录成功");

        String result = tools.createTestCase(" 登录用例 ", "function", "p0", 8, "已注册",
                List.of(step), internalContext(7, "7"));

        assertThat(result).isEqualTo(
                "{\"caseName\":\"登录用例\",\"caseType\":\"FUNCTION\",\"priority\":\"P0\",\"requirementId\":8,"
                        + "\"preCondition\":\"已注册\",\"testSteps\":[{\"step\":\"输入账号密码\",\"expected\":\"登录成功\"}],"
                        + "\"notice\":\"此为草稿，用户可在卡片中编辑后确认入库\"}");
        verifyNoInteractions(testCaseMapper);
        @SuppressWarnings("unchecked")
        ArgumentCaptor<QueryWrapper<Requirement>> queryCaptor = ArgumentCaptor.forClass(QueryWrapper.class);
        verify(requirementMapper).selectOne(queryCaptor.capture());
        assertThat(queryCaptor.getValue().getSqlSegment()).contains("project_id");
        assertThat(queryCaptor.getValue().getParamNameValuePairs().values()).contains(7, 8);
    }

    @Test
    void createTestCaseDefaultsInvalidEnumsAndValidatesInputs() {
        when(permissionChecker.hasPermissionByProjectId(7, "7", "qa:testcase:view")).thenReturn(true);

        assertThat(tools.createTestCase(" ", null, null, null, null, null, internalContext(7, "7")))
                .isEqualTo("{\"error\": \"caseName 必填\"}");
        verifyNoInteractions(requirementMapper, testCaseMapper);

        String result = tools.createTestCase("草稿", "UNKNOWN", "P9", null, null, null,
                internalContext(7, "7"));
        assertThat(result).isEqualTo(
                "{\"caseName\":\"草稿\",\"caseType\":\"FUNCTION\",\"priority\":\"P2\",\"testSteps\":[],"
                        + "\"notice\":\"此为草稿，用户可在卡片中编辑后确认入库\"}");
        verifyNoInteractions(requirementMapper, testCaseMapper);

        when(requirementMapper.selectOne(any(QueryWrapper.class))).thenReturn(null);
        assertThat(tools.createTestCase("草稿", null, null, 99, null, null, internalContext(7, "7")))
                .isEqualTo("{\"error\": \"需求不存在\"}");
    }

    @Test
    void createTestCasePermissionDeniedReturnsErrorWithoutQuerying() {
        when(permissionChecker.hasPermissionByProjectId(7, "7", "qa:testcase:view")).thenReturn(false);

        assertThat(tools.createTestCase("草稿", null, null, null, null, null, internalContext(7, "7")))
                .isEqualTo("{\"error\":\"无权限调用此工具\"}");
        verifyNoInteractions(requirementMapper, testCaseMapper);
    }

    @Test
    void searchKnowledgeRequiresPermissionAndQuery() {
        when(permissionChecker.hasPermissionByProjectId(7, "7", "knowledge:view")).thenReturn(false);
        assertThat(tools.searchKnowledge("登录", internalContext(7, "7")))
                .isEqualTo("{\"error\":\"无权限调用此工具\"}");

        when(permissionChecker.hasPermissionByProjectId(7, "7", "knowledge:view")).thenReturn(true);
        assertThat(tools.searchKnowledge(" ", internalContext(7, "7")))
                .isEqualTo("{\"error\": \"query 必填\"}");

        when(knowledgeRetrievalService.search(7, "登录", 5)).thenReturn(List.of());
        assertThat(tools.searchKnowledge(" 登录 ", internalContext(7, "7"))).isEqualTo("[]");
    }

    @Test
    void startToolsPreRetrieveKnowledgeWhenPermitted() {
        when(permissionChecker.hasPermissionByProjectId(7, "7", "qa:requirement:view")).thenReturn(true);
        when(permissionChecker.hasPermissionByProjectId(7, "7", "auto:api:view")).thenReturn(true);
        when(permissionChecker.hasPermissionByProjectId(7, "7", "knowledge:view")).thenReturn(true);
        Map<String, Object> hit = Map.of(
                "docId", 12L, "title", "身份证业务规则", "docType", "MD", "chunkText", "身份证校验规则");
        Requirement requirement = new Requirement();
        requirement.setId(8);
        requirement.setReqCode("REQ-8");
        requirement.setTitle("支付需求");
        requirement.setDescription("<p>支持身份证识别</p>");
        when(requirementMapper.selectOne(any(QueryWrapper.class))).thenReturn(requirement);
        when(testCaseMapper.selectCount(any(QueryWrapper.class))).thenReturn(5L);
        when(knowledgeRetrievalService.retrieveForRequirement(7, "支付需求", "<p>支持身份证识别</p>"))
                .thenReturn(List.of(hit));

        String casegen = tools.startCaseGeneration(8, internalContext(7, "7"));
        String review = tools.startRequirementReview(8, internalContext(7, "7"));

        assertThat(casegen).contains("\"mode\":\"casegen\"").contains("\"knowledge\":[{")
                .contains("\"title\":\"身份证业务规则\"");
        assertThat(review).contains("\"mode\":\"review\"").contains("\"knowledge\":[{")
                .contains("\"title\":\"身份证业务规则\"");

        ApiRequest api = new ApiRequest();
        api.setId(11);
        api.setApiName("登录接口");
        api.setRequestMethod(RequestMethod.POST);
        api.setRequestPath("/api/login");
        when(apiRequestMapper.selectOne(any(QueryWrapper.class))).thenReturn(api);
        when(knowledgeRetrievalService.retrieveForApi(7, "登录接口", "POST", "/api/login"))
                .thenReturn(List.of(hit));

        String apiCase = tools.startApiCaseGeneration(11, internalContext(7, "7"));

        assertThat(apiCase).contains("\"apiId\":11").contains("\"knowledge\":[{")
                .contains("\"title\":\"身份证业务规则\"");
    }

    @Test
    void startToolsSkipKnowledgeRetrievalWithoutKnowledgePermission() {
        when(permissionChecker.hasPermissionByProjectId(7, "7", "qa:requirement:view")).thenReturn(true);
        when(permissionChecker.hasPermissionByProjectId(7, "7", "knowledge:view")).thenReturn(false);
        Requirement requirement = new Requirement();
        requirement.setId(8);
        requirement.setReqCode("REQ-8");
        requirement.setTitle("支付需求");
        requirement.setDescription("<p>支持身份证识别</p>");
        when(requirementMapper.selectOne(any(QueryWrapper.class))).thenReturn(requirement);
        when(testCaseMapper.selectCount(any(QueryWrapper.class))).thenReturn(5L);

        String result = tools.startCaseGeneration(8, internalContext(7, "7"));

        assertThat(result).doesNotContain("knowledge");
        verifyNoInteractions(knowledgeRetrievalService);
    }

    @Test
    void mcpExchangeContextResolvesTokenAndProjectHeader() {
        McpSyncServerExchange exchange = mock(McpSyncServerExchange.class);
        when(exchange.transportContext()).thenReturn(McpTransportContext.create(Map.of(
                "authorization", "Bearer mcp-token",
                "x-project-id", "9")));
        when(permissionChecker.hasPermissionByProjectId(9, "7", "qa:bug:view")).thenReturn(true);
        when(bugMapper.selectList(any(QueryWrapper.class))).thenReturn(List.of());
        ToolContext mcpContext = new ToolContext(
                Map.of(McpToolUtils.TOOL_CONTEXT_MCP_EXCHANGE_KEY, exchange));

        try (MockedStatic<StpUtil> stp = mockStatic(StpUtil.class)) {
            stp.when(() -> StpUtil.getLoginIdByToken("mcp-token")).thenReturn(7);

            assertThat(tools.searchBugs(null, mcpContext)).isEqualTo("[]");
        }

        verify(permissionChecker).hasPermissionByProjectId(9, "7", "qa:bug:view");
    }

    @Test
    void missingContextReturnsNoPermission() {
        assertThat(tools.searchRequirements("登录", null))
                .isEqualTo("{\"error\":\"无权限调用此工具\"}");
        assertThat(tools.searchRequirements("登录", new ToolContext(Map.of())))
                .isEqualTo("{\"error\":\"无权限调用此工具\"}");
        verifyNoInteractions(permissionChecker, requirementMapper);
    }

    private static ToolContext internalContext(int projectId, String loginId) {
        return new ToolContext(Map.of(AgentToolContext.KEY, new AgentToolContext(projectId, loginId)));
    }
}
