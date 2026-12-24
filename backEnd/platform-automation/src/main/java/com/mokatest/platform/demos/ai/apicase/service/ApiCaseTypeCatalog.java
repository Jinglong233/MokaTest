package com.mokatest.platform.demos.ai.apicase.service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * AI 生成接口用例的可勾选类型目录（参考 Apifox 正向/负向/边界值/安全性分组及细分子项）。
 * 每个叶子类型携带具体数据构造与断言规则，随用户勾选下发给模型；category 为服务端推导的粗分类。
 */
public final class ApiCaseTypeCatalog {

    public record TypeItem(String code, String label, String group, String groupLabel,
                           String category, String rule) {
    }

    public record GroupView(String group, String label, List<LeafView> children) {
    }

    public record LeafView(String code, String label, String group, String groupLabel, String hint) {
    }

    private static final List<TypeItem> TYPES = new ArrayList<>();
    private static final Map<String, TypeItem> BY_CODE = new LinkedHashMap<>();
    private static final Map<String, String> DEFAULT_BY_CATEGORY = Map.of(
            "POSITIVE", "POSITIVE_VALID",
            "REQUIRED", "REQUIRED_MISSING",
            "BOUNDARY", "BOUNDARY_VALUE",
            "TYPE", "TYPE_MISMATCH",
            "ENUM", "ENUM_INVALID",
            "FORMAT", "INVALID_VALUE",
            "AUTH", "AUTH_INVALID",
            "BIZ_RULE", "BUSINESS_RULE",
            "SECURITY", "SQL_INJECTION"
    );

    static {
        add("POSITIVE", "正向用例", "POSITIVE_VALID", "正常有效值", "POSITIVE",
                "使用符合全部约束的合法参数值和有效鉴权构造请求，优先参考接口示例值或约束内典型值；断言已声明的 2xx 状态码，并对关键返回字段（如 id、code）加 BODY 断言；有需要的成功响应可配置提取规则。");
        add("POSITIVE", "正向用例", "POSITIVE_ENUM", "枚举有效遍历", "POSITIVE",
                "仅针对声明了 enum 的参数，尽量覆盖 enum 中不同的合法取值（重点是未被默认示例覆盖的取值）；断言合法响应。若接口没有枚举参数则不强行生成，并在 uncertainties 说明。");

        add("NEGATIVE", "负向用例", "REQUIRED_MISSING", "必填缺失", "REQUIRED",
                "针对 required=true 的参数或 Body 的 requiredFields 字段，每条只让 1 个必填项失效（Query/Header 参数设 disabled=true，Body 字段从 JSON 中移除），便于精准定位缺失字段；断言已声明的 4xx 参数错误状态码，未声明时在 uncertainties 说明。");
        add("NEGATIVE", "负向用例", "NULL_OR_EMPTY", "空值与空串", "REQUIRED",
                "对关键必填参数/字段显式传空值：Query/Header value 设 \"\"，Body 字段设为 null 或 \"\"（数组字段可传 []），不要只靠 disabled；覆盖有代表性的空态即可；断言 4xx 或参数校验失败响应。");
        add("NEGATIVE", "负向用例", "INVALID_VALUE", "无效值", "FORMAT",
                "传类型基本匹配但格式或语义无效的值：如 format=email 传非邮箱格式字符串、手机号字段传字母或非法号段、日期 format 字段传不存在的日期（如 2026-02-30）、非空字符串传纯空格、语义不允许的特定值。与“类型错误”“字符串过长/过短”明确区分；断言 4xx 或参数校验失败响应。");
        add("NEGATIVE", "负向用例", "TYPE_MISMATCH", "类型错误", "TYPE",
                "给字段传明显错误的 JSON/数据类型：integer/number 字段传 \"abc\" 或 JSON 对象/数组，boolean 字段传非布尔值，object 字段传字符串，array 字段传非数组标量（Body 中直接写错误类型的 JSON 字面量，Query/Header 写对应错误文本）。断言 4xx。");
        add("NEGATIVE", "负向用例", "ENUM_INVALID", "枚举越界", "ENUM",
                "仅针对声明了 enum 的参数传不在 enum 列表里的非法值（如大小写变体或明显不存在的枚举值）；接口无枚举参数则不强行生成并写入 uncertainties。断言 4xx 或参数错误响应。");
        add("NEGATIVE", "负向用例", "STRING_TOO_LONG", "字符串过长", "FORMAT",
                "针对 string 类型参数/字段：有 maxLength 时构造长度恰好为 maxLength+1（或 maxLength+5）的字符串（如用 \"a\" 重复），并确保字符串真实达到该长度；无 maxLength 时构造 256 字符左右的超长串并在 uncertainties 注明文档未声明 maxLength。断言 4xx 参数校验失败。");
        add("NEGATIVE", "负向用例", "STRING_TOO_SHORT", "字符串过短", "FORMAT",
                "针对声明了 minLength 的 string 参数/字段：构造长度恰好为 minLength-1 的字符串（minLength=1 时传空串 \"\"）。未声明 minLength 的字符串不要硬造“过短”（无最小长度约束时合法），可跳过并在 uncertainties 说明。断言 4xx 长度校验失败响应。");
        add("NEGATIVE", "负向用例", "NUMBER_OUT_OF_RANGE", "数值越界", "FORMAT",
                "针对声明了 minimum 或 maximum 的数值字段，传明显超出允许范围的值（如 minimum 减 1、maximum 加 10 等明确非法值），与临界边界值用例区分开。断言 4xx 或数值范围校验失败响应。");
        add("NEGATIVE", "负向用例", "BUSINESS_RULE", "业务规则异常", "BIZ_RULE",
                "基于接口描述、字段含义、同目录业务背景或用户指令能推断出的业务约束构造异常场景（如库存不足、状态不允许变更、结束时间早于开始时间、重复唯一键等）；不要把文档完全没有依据的业务规则当成确定事实，预期错误码不确定时写入 uncertainties。断言以已声明业务错误响应为准。");

        add("BOUNDARY", "边界值用例", "BOUNDARY_VALUE", "数值范围边界", "BOUNDARY",
                "针对有 minimum/maximum 的数值字段取精确临界点：min-1、min、max、max+1（有几何/整数小数语义按 type 选择步长），根据业务语义判断临界值本身是否合法并断言对应状态码；每条用例聚焦一个字段的一个临界点，caseName 写清如“min-1（下界外）”。");
        add("BOUNDARY", "边界值用例", "STRING_LENGTH_BOUNDARY", "字符串长度临界", "BOUNDARY",
                "针对有 minLength 和/或 maxLength 的字符串字段，构造长度恰好等于 minLength 和恰好等于 maxLength 的合法临界字符串（内容用有含义的字符组合而非无意义全同字符也可，长度必须准确）；用于验证临界合法值不被误杀，预期返回合法状态码（2xx 或已声明成功码）。");

        add("SECURITY", "安全性用例", "AUTH_MISSING", "缺失鉴权", "AUTH",
                "构造不带有效凭证的请求：将鉴权相关 Header/Cookie（如 Authorization、token）设 disabled=true，并在 overrides.clearAuth 设为 true（接口使用 authConfig 时）；断言 401/403（优先取已声明响应状态码，未声明时在 uncertainties 说明需确认）。");
        add("SECURITY", "安全性用例", "AUTH_INVALID", "无效鉴权", "AUTH",
                "通过 setHeaders 将鉴权 Header 改为明显无效的占位字符串（如 \"Bearer invalid_token_example\"，不要写真实密钥），不修改 method/path；断言 401/403（优先取已声明响应状态码，未声明时在 uncertainties 说明）。");
        add("SECURITY", "安全性用例", "SQL_INJECTION", "SQL 注入尝试", "SECURITY",
                "向字符串类型的查询参数（Query 或 JSON Body）传入非破坏性 SQL 注入探测串（如 \"' OR '1'='1\"、\"1' OR 1=1--\"），每条集中测 1 个核心参数；断言不报服务端 5xx 错误（如 STATUS_CODE + LT + \"500\"，或已声明的 4xx 拦截码），不要编造具体业务错误码。");
        add("SECURITY", "安全性用例", "XSS_SPECIAL_CHAR", "XSS 与特殊字符", "SECURITY",
                "向字符串参数传入 XSS 探测串（如 \"<script>alert(1)</script>\"）或特殊字符/Emoji/首尾空格等代表性输入（少量几条即可，覆盖关键入参）；断言接口不报 5xx（如 STATUS_CODE + LT + \"500\"）或返回已声明的参数错误码，不编造具体错误码。");

        for (TypeItem item : TYPES) {
            BY_CODE.put(item.code(), item);
        }
    }

    private static void add(String group, String groupLabel, String code, String label,
                            String category, String rule) {
        TYPES.add(new TypeItem(code, label, group, groupLabel, category, rule));
    }

    private ApiCaseTypeCatalog() {
    }

    public static List<TypeItem> all() {
        return List.copyOf(TYPES);
    }

    public static TypeItem find(String code) {
        return code == null ? null : BY_CODE.get(code.trim().toUpperCase());
    }

    public static String defaultCaseTypeForCategory(String category) {
        return category == null ? "POSITIVE_VALID" : DEFAULT_BY_CATEGORY.getOrDefault(category, "POSITIVE_VALID");
    }

    /** 按前端勾选 code 解析，去重保序；未知 code 抛 IllegalArgumentException */
    public static List<TypeItem> resolveSelected(List<String> codes) {
        List<TypeItem> result = new ArrayList<>();
        if (codes == null) {
            return result;
        }
        Set<String> seen = new LinkedHashSet<>();
        for (String raw : codes) {
            if (raw == null || raw.trim().isEmpty()) {
                continue;
            }
            TypeItem item = find(raw);
            if (item == null) {
                throw new IllegalArgumentException("不支持的用例类型 code：" + raw);
            }
            if (seen.add(item.code())) {
                result.add(item);
            }
        }
        return result;
    }

    public static List<TypeItem> resolveOrNull(List<String> codes) {
        List<TypeItem> list = resolveSelected(codes);
        return list.isEmpty() ? null : list;
    }

    /** 给前端渲染勾选树的结构 */
    public static List<GroupView> treeView() {
        Map<String, List<LeafView>> grouped = new LinkedHashMap<>();
        Map<String, String> groupLabels = new LinkedHashMap<>();
        for (TypeItem item : TYPES) {
            groupLabels.putIfAbsent(item.group(), item.groupLabel());
            grouped.computeIfAbsent(item.group(), k -> new ArrayList<>())
                    .add(new LeafView(item.code(), item.label(), item.group(), item.groupLabel(), shortHint(item)));
        }
        List<GroupView> tree = new ArrayList<>();
        for (Map.Entry<String, List<LeafView>> e : grouped.entrySet()) {
            tree.add(new GroupView(e.getKey(), groupLabels.get(e.getKey()), e.getValue()));
        }
        return tree;
    }

    private static String shortHint(TypeItem item) {
        String rule = item.rule();
        int dot = rule.indexOf('。');
        String hint = dot > 0 ? rule.substring(0, dot + 1) : rule;
        return hint.length() > 90 ? hint.substring(0, 90) + "…" : hint;
    }
}
