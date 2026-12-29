package com.mokatest.platform.demos.qa.ai.tool;

import com.google.gson.Gson;
import com.mokatest.platform.demos.ai.browser.AuthStateProvider;
import com.mokatest.platform.demos.ai.browser.BrowserExploreModels;
import com.mokatest.platform.demos.ai.browser.BrowserMcpExploreService;
import com.mokatest.platform.demos.ai.browser.BrowserToolProgressListener;
import com.mokatest.platform.demos.ai.config.ModelManager;
import com.mokatest.platform.demos.service.ProjectPermissionChecker;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.support.ToolCallbacks;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/**
 * AI 工作台浏览器探索高层工具：普通组件、不实现 ToolCallbackProvider，避免自动暴露到对外 /mcp。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AgentBrowserTools {

    public static final String TOOL_NAME = "run_browser_exploration";
    public static final String WORKBENCH_BRIDGE_KEY = "browserWorkbenchProgressBridge";

    private final ModelManager modelManager;
    private final ProjectPermissionChecker projectPermissionChecker;
    private final AuthStateProvider authStateProvider;

    @Value("${ai.browser.mcp-base-url:http://127.0.0.1:18931}")
    private String mcpBaseUrl;

    private Function<Integer, ChatModel> modelResolver;

    public ToolCallback[] getToolCallbacks() {
        return ToolCallbacks.from(this);
    }

    public void setModelResolver(Function<Integer, ChatModel> modelResolver) {
        this.modelResolver = modelResolver;
    }

    public void setMcpBaseUrl(String mcpBaseUrl) {
        this.mcpBaseUrl = mcpBaseUrl;
    }

    public interface WorkbenchProgressBridge {
        void onInnerStart(String callId, String toolName, Map<String, Object> input);

        void onInnerFinish(String callId, String toolName, Map<String, Object> input,
                           boolean error, String summary, long durationMs);

        boolean isCancelled();
    }

    @Tool(name = TOOL_NAME, description = "用真实浏览器打开指定起始 URL，由浏览器子智能体根据自然语言目标自主探索页面、验证业务结果并生成步骤草稿和干净回放结果。当用户明确要求用浏览器操作页面、验证某个页面流程、做 UI 自动化探索或生成可执行的 UI 步骤/脚本草稿时调用。调用前必须已明确 http/https 起始地址 startUrl；若用户未提供 URL，先在对话里简短追问起始 URL，不要编造地址。可选参数 environmentId（运行环境ID）和 authSceneId（登录认证场景ID，需要登录态时传入，后端会执行该认证场景获取登录态），仅在用户明确指定时传入。一次调用会同步执行约 20~90 秒并返回完整草稿 JSON，工作台会自动以卡片展示步骤，不要在回复里重复粘贴完整 JSON 或大段步骤表格")
    public String runBrowserExploration(
            @ToolParam(description = "自然语言测试目标：需要执行的业务操作步骤，以及期望出现的结果（用于真实断言）") String goal,
            @ToolParam(description = "起始页面的完整 http/https 地址") String startUrl,
            @ToolParam(description = "可选：Playwright storageState.json 文件的绝对路径（需要登录态且未提供 authSceneId 时使用，可空）", required = false) String storageStatePath,
            @ToolParam(description = "可选：运行环境ID（用于环境绑定及认证场景环境），用户未指定时留空", required = false) Integer environmentId,
            @ToolParam(description = "可选：登录认证场景ID（需要登录态时使用，优先于 storageStatePath），用户未指定时留空", required = false) Integer authSceneId,
            ToolContext toolContext) {
        Integer projectId = null;
        String loginId = null;
        WorkbenchProgressBridge bridge = null;
        if (toolContext != null && toolContext.getContext() != null) {
            Object accessObj = toolContext.getContext().get(AgentToolContext.KEY);
            if (accessObj instanceof AgentToolContext access) {
                projectId = access.projectId();
                loginId = access.loginId();
            }
            Object bridgeObj = toolContext.getContext().get(WORKBENCH_BRIDGE_KEY);
            if (bridgeObj instanceof WorkbenchProgressBridge wb) {
                bridge = wb;
            }
        }
        if (bridge == null) {
            bridge = new WorkbenchProgressBridge() {
                @Override public void onInnerStart(String callId, String toolName, Map<String, Object> input) { }
                @Override public void onInnerFinish(String callId, String toolName, Map<String, Object> input, boolean error, String summary, long durationMs) { }
                @Override public boolean isCancelled() { return false; }
            };
        }

        if (projectId == null || loginId == null
                || !projectPermissionChecker.hasPermissionByProjectId(projectId, loginId)) {
            return errorJson("当前用户无项目访问权限或缺少项目上下文");
        }
        if (goal == null || goal.isBlank()) {
            return errorJson("测试目标 goal 不能为空");
        }
        if (startUrl == null || !(startUrl.trim().startsWith("http://") || startUrl.trim().startsWith("https://"))) {
            return errorJson("startUrl 必须是 http/https 地址；请先向用户确认起始页面 URL 后再调用");
        }

        ChatModel innerModel;
        try {
            innerModel = modelResolver != null ? modelResolver.apply(projectId) : modelManager.getChatModel(projectId);
        } catch (Exception e) {
            log.warn("浏览器探索获取模型失败 projectId={}: {}", projectId, e.getMessage());
            return errorJson("当前项目未配置可用的对话模型，请先在 AI 配置中设置默认对话模型（" + e.getMessage() + "）");
        }

        String effectiveStorageStatePath = normalizePath(storageStatePath);
        if (authSceneId != null) {
            try {
                String storageStateJson = authStateProvider.buildStorageState(projectId, authSceneId, environmentId);
                Path authFile = Files.createTempFile("moka-agent-auth-", ".json");
                Files.writeString(authFile, storageStateJson, StandardCharsets.UTF_8);
                authFile.toFile().deleteOnExit();
                effectiveStorageStatePath = authFile.toAbsolutePath().toString();
            } catch (Exception e) {
                log.warn("浏览器探索执行认证场景失败 projectId={} authSceneId={} environmentId={}: {}",
                        projectId, authSceneId, environmentId, e.getMessage());
                return errorJson("执行登录认证场景获取登录态失败（authSceneId=" + authSceneId + "）："
                        + abbreviate(String.valueOf(e.getMessage()), 200));
            }
        }

        final WorkbenchProgressBridge progressBridge = bridge;
        long startedAt = System.currentTimeMillis();
        try {
            BrowserMcpExploreService service = new BrowserMcpExploreService(innerModel, mcpBaseUrl)
                    .withExecutionOptions(160_000L, progressBridge::isCancelled, new BrowserToolProgressListener() {
                        @Override
                        public void onStart(String callId, String toolName, Map<String, Object> input) {
                            try {
                                progressBridge.onInnerStart(callId, toolName, input);
                            } catch (Exception ignored) {
                            }
                        }

                        @Override
                        public void onFinish(String callId, String toolName, Map<String, Object> input,
                                             boolean error, String summary, long durationMs) {
                            try {
                                progressBridge.onInnerFinish(callId, toolName, input, error, summary, durationMs);
                            } catch (Exception ignored) {
                            }
                        }
                    });

            BrowserExploreModels.ExploreResult r = service.explore(new BrowserExploreModels.ExploreRequest(
                    goal.trim(), startUrl.trim(), effectiveStorageStatePath, 28, 1));

            Map<String, Object> card = new LinkedHashMap<>();
            card.put("key", "browser_" + startedAt);
            card.put("status", r.status());
            card.put("goal", r.goal());
            card.put("startUrl", startUrl.trim());
            card.put("storageStatePath", effectiveStorageStatePath);
            card.put("environmentId", environmentId);
            card.put("authSceneId", authSceneId);
            card.put("message", r.message());
            card.put("finishSummary", r.finishSummary());
            card.put("modelRounds", r.modelRounds());
            card.put("durationMs", r.durationMs());
            card.put("verifiedAssertions", r.verifiedAssertions());
            card.put("inputTokens", r.inputTokens());
            card.put("outputTokens", r.outputTokens());
            card.put("steps", r.steps());
            card.put("replayReport", r.replayReport());

            List<Map<String, Object>> journalBrief = new ArrayList<>();
            int from = Math.max(0, r.journal().size() - 15);
            for (BrowserExploreModels.JournalEntry j : r.journal().subList(from, r.journal().size())) {
                journalBrief.add(BrowserExploreModels.mapOf(
                        "seq", j.seq(), "tool", j.tool(), "intent", j.intent(),
                        "success", j.success(), "summary", abbreviate(j.summary(), 140)));
            }
            card.put("journal", journalBrief);
            return GSON.toJson(card);
        } catch (Exception e) {
            log.warn("浏览器探索执行异常 projectId={} startUrl={}: {}", projectId, startUrl, e.getMessage());
            return errorJson("浏览器探索执行异常（请确认本地/配置的 MCP 服务已启动且可访问目标页面）："
                    + abbreviate(String.valueOf(e.getMessage()), 220));
        }
    }

    private static String normalizePath(String p) {
        return p == null || p.isBlank() ? null : p.trim();
    }

    private static final Gson GSON = new Gson();

    private static String errorJson(String msg) {
        return GSON.toJson(BrowserExploreModels.mapOf("error", msg));
    }

    private static String abbreviate(String s, int max) {
        if (s == null) return "";
        return s.length() <= max ? s : s.substring(0, max) + "...";
    }
}
