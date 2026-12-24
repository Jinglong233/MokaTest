package com.mokatest.platform.demos.ai.apicase.service;

import com.mokatest.platform.demos.ai.apicase.dto.ApiCaseDraft;
import com.mokatest.platform.demos.ai.apicase.dto.FixedParam;
import com.mokatest.platform.demos.api.domain.ApiRequest;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 对话增量变更合并到当前草稿池：草稿池中的每项都是完整的平铺用例（ApiRequest 结构），
 * 每次生成/修改物化后立即做用例格式校验，再做两层入参指纹去重。
 */
@Component
public class ApiCasePoolMerger {

    public static final int MAX_POOL_SIZE = 50;

    private final ApiCaseDraftValidator validator;
    private final ApiCaseDraftMaterializer materializer;
    private final ApiCaseFormatValidator formatValidator;

    public ApiCasePoolMerger(ApiCaseDraftValidator validator, ApiCaseDraftMaterializer materializer,
                             ApiCaseFormatValidator formatValidator) {
        this.validator = validator;
        this.materializer = materializer;
        this.formatValidator = formatValidator;
    }

    public MergeOutcome apply(AiApiCasePromptService.RawModelOutput raw,
                              List<ApiCaseDraft> poolBefore,
                              ApiRequest baseSnapshot,
                              Integer envId,
                              List<FixedParam> fixedParams,
                              List<ApiRequest> libraryCases,
                              boolean salvageInvalid) {
        return apply(raw, poolBefore, baseSnapshot, envId, fixedParams, libraryCases, salvageInvalid, null);
    }

    public MergeOutcome apply(AiApiCasePromptService.RawModelOutput raw,
                              List<ApiCaseDraft> poolBefore,
                              ApiRequest baseSnapshot,
                              Integer envId,
                              List<FixedParam> fixedParams,
                              List<ApiRequest> libraryCases,
                              boolean salvageInvalid,
                              Set<String> allowedCaseTypes) {
        List<ApiCaseDraft> working = copyPool(poolBefore);
        for (ApiCaseDraft d : working) d.setChangeType(null);

        Map<String, String> libraryFingerprints = new HashMap<>();
        for (ApiRequest c : libraryCases) {
            if (c != null) {
                libraryFingerprints.putIfAbsent(ApiCaseFingerprint.caseFingerprint(c), c.getApiName());
            }
        }

        MergeOutcome outcome = new MergeOutcome();
        outcome.reply = raw.reply != null ? raw.reply : "";
        outcome.uncertainties = new ArrayList<>(raw.uncertainties);
        Set<String> updatedIds = new HashSet<>();

        // 1. 删除（已采纳保护）
        for (String removeId : raw.removeDraftIds) {
            ApiCaseDraft target = findById(working, removeId);
            if (target == null) continue;
            if (target.getAdoptedCaseId() != null) {
                outcome.warnings.add("草稿「" + target.getApiName() + "」已采纳，不能通过对话删除，已忽略");
                continue;
            }
            working.remove(target);
            outcome.removedCount++;
        }

        // 2. 修改（叠加到当前完整用例字段 → 格式校验 → 去重）
        for (ApiCaseDraft patch : raw.update) {
            try {
                ApiCaseDraft target = findById(working, patch.getDraftId());
                if (target == null) {
                    throw new IllegalArgumentException("update 的 draftId 不在当前草稿池：" + patch.getDraftId());
                }
                if (target.getAdoptedCaseId() != null) {
                    throw new IllegalArgumentException("草稿「" + target.getApiName() + "」已采纳，不可修改");
                }
                // 先校验补丁自身字段合法性（断言非空仅在该项传了 assertions 时要求）
                ApiCaseDraft patchCheck = new ApiCaseDraft();
                patchCheck.setApiName(StringUtils.isNotBlank(patch.getApiName())
                        ? patch.getApiName() : target.getApiName());
                patchCheck.setCaseType(patch.getCaseType() != null ? patch.getCaseType() : target.getCaseType());
                patchCheck.setCategory(target.getCategory());
                patchCheck.setOverrides(patch.getOverrides());
                patchCheck.setAssertions(patch.getAssertions());
                patchCheck.setExtractions(patch.getExtractions());
                validator.validatePatch(patchCheck, patch.getAssertions() != null);

                ApiCaseDraft normalizedPatch = copyDraft(patch);
                normalizedPatch.setApiName(StringUtils.isNotBlank(patch.getApiName())
                        ? patchCheck.getApiName() : null);
                normalizedPatch.setOverrides(patchCheck.getOverrides());
                normalizedPatch.setAssertions(patchCheck.getAssertions());
                normalizedPatch.setExtractions(patchCheck.getExtractions());

                ApiCaseDraft candidate = copyDraft(target);
                materializer.applyUpdatePatch(candidate, normalizedPatch, baseSnapshot, envId, fixedParams);
                // 生成后格式校验
                formatValidator.validate(candidate);

                String fp = ApiCaseFingerprint.caseFingerprint(candidate);
                ApiCaseDraft collision = findFingerprintCollision(working, candidate.getDraftId(), fp, baseSnapshot,
                        envId, fixedParams);
                if (collision != null) {
                    throw new IllegalArgumentException("修改后与草稿「" + collision.getApiName()
                            + "」的入参和预期状态码重复");
                }
                if (patch.getCaseType() != null && allowedCaseTypes != null && !allowedCaseTypes.isEmpty()
                        && !allowedCaseTypes.contains(candidate.getCaseType())) {
                    throw new IllegalArgumentException("草稿「" + candidate.getApiName()
                            + "」不能改为未勾选的类型：" + candidate.getCaseType());
                }

                List<String> warnings = new ArrayList<>();
                if (libraryFingerprints.containsKey(fp)) {
                    warnings.add("与库内已有用例「" + libraryFingerprints.get(fp) + "」入参和预期状态码重复，采纳时会被去重");
                }
                candidate.setWarnings(warnings.isEmpty() ? null : warnings);
                candidate.setChangeType("MODIFIED");
                working.set(indexOfId(working, target.getDraftId()), candidate);
                if (updatedIds.add(candidate.getDraftId())) outcome.updatedCount++;
            } catch (IllegalArgumentException e) {
                if (!salvageInvalid) throw e;
                outcome.warnings.add(e.getMessage() + "（已保留原草稿）");
            }
        }

        // 3. 新增（物化为标准用例 → 格式校验 → 去重）
        Set<String> usedFingerprints = new HashSet<>();
        for (ApiCaseDraft d : working) {
            usedFingerprints.add(ApiCaseFingerprint.caseFingerprint(d));
        }
        Set<String> poolNames = new HashSet<>();
        for (ApiCaseDraft d : working) poolNames.add(d.getApiName());

        for (ApiCaseDraft rawAdd : raw.add) {
            String label = rawAdd.getApiName() != null ? rawAdd.getApiName() : "(未命名)";
            try {
                if (working.size() >= MAX_POOL_SIZE) {
                    throw new IllegalArgumentException("草稿池最多保留 " + MAX_POOL_SIZE + " 条，请分批生成或先删减");
                }
                ApiCaseDraft candidate = copyDraft(rawAdd);
                candidate.setDraftId("d_" + UUID.randomUUID().toString().replace("-", "").substring(0, 16));
                candidate.setAdoptedCaseId(null);
                validator.validateAndNormalize(candidate);
                if (allowedCaseTypes != null && !allowedCaseTypes.isEmpty()
                        && !allowedCaseTypes.contains(candidate.getCaseType())) {
                    throw new IllegalArgumentException("用例「" + candidate.getApiName() + "」的类型 "
                            + candidate.getCaseType() + " 不在本次勾选的用例类型范围内");
                }
                // 物化成与用例列表一致的平铺 ApiRequest 格式，并立即做生成后格式校验
                ApiCaseDraft caseDraft = materializer.materializeDraft(candidate, baseSnapshot, envId, fixedParams);
                caseDraft.setDraftId(candidate.getDraftId());
                formatValidator.validate(caseDraft);

                String fp = ApiCaseFingerprint.caseFingerprint(caseDraft);
                if (libraryFingerprints.containsKey(fp)) {
                    Map<String, Object> skip = new LinkedHashMap<>();
                    skip.put("caseName", caseDraft.getApiName());
                    skip.put("conflictWith", libraryFingerprints.get(fp));
                    skip.put("reason", "与库内已有用例入参及预期状态码重复");
                    outcome.skippedDuplicates.add(skip);
                    continue;
                }
                if (!usedFingerprints.add(fp)) {
                    Map<String, Object> skip = new LinkedHashMap<>();
                    skip.put("caseName", caseDraft.getApiName());
                    skip.put("reason", "与当前草稿池中已有用例入参及预期状态码重复");
                    outcome.skippedDuplicates.add(skip);
                    continue;
                }

                String uniqueName = uniqueName(caseDraft.getApiName(), poolNames);
                if (!uniqueName.equals(caseDraft.getApiName())) {
                    caseDraft.setWarnings(List.of("用例名称与已有草稿重复，已自动加序号区分"));
                }
                caseDraft.setApiName(uniqueName);
                caseDraft.setChangeType("NEW");
                caseDraft.setAdoptedCaseId(null);
                working.add(caseDraft);
                poolNames.add(uniqueName);
                outcome.addedCount++;
            } catch (IllegalArgumentException e) {
                if (!salvageInvalid) throw e;
                outcome.warnings.add("已跳过格式不合规草稿「" + label + "」：" + e.getMessage());
            }
        }

        if (raw.add.isEmpty() && raw.update.isEmpty() && raw.removeDraftIds.isEmpty()
                && StringUtils.isBlank(outcome.reply)) {
            throw new IllegalArgumentException("模型未返回任何草稿变更或回复内容");
        }

        outcome.newPool = working;
        return outcome;
    }

    /** 手工以用例列表格式提交的编辑，合并后做格式校验并返回平铺用例草稿 */
    public ApiCaseDraft applyManualEdit(ApiCaseDraft poolDraft, ApiCaseDraft editItem, ApiRequest baseSnapshot,
                                        Integer envId, List<FixedParam> fixedParams) {
        ApiRequest entity = materializer.mergeManualCaseEdit(poolDraft, editItem, baseSnapshot, envId, fixedParams);
        ApiCaseDraft result = materializer.deepCopyAs(entity, ApiCaseDraft.class);
        result.setDraftId(poolDraft.getDraftId());
        result.setDescription(editItem.getDescription() != null
                ? editItem.getDescription() : poolDraft.getDescription());
        result.setAdoptedCaseId(poolDraft.getAdoptedCaseId());
        result.setWarnings(poolDraft.getWarnings());
        formatValidator.validate(result);
        return result;
    }

    private ApiCaseDraft findFingerprintCollision(List<ApiCaseDraft> working, String selfDraftId, String fp,
                                                  ApiRequest base, Integer envId, List<FixedParam> fixedParams) {
        for (ApiCaseDraft other : working) {
            if (other.getDraftId().equals(selfDraftId)) continue;
            if (fp.equals(ApiCaseFingerprint.caseFingerprint(other))) return other;
        }
        return null;
    }

    private ApiCaseDraft findById(List<ApiCaseDraft> list, String id) {
        if (id == null) return null;
        for (ApiCaseDraft d : list) {
            if (id.equals(d.getDraftId())) return d;
        }
        return null;
    }

    private int indexOfId(List<ApiCaseDraft> list, String id) {
        for (int i = 0; i < list.size(); i++) {
            if (id.equals(list.get(i).getDraftId())) return i;
        }
        return -1;
    }

    private String uniqueName(String baseName, Set<String> usedNames) {
        if (!usedNames.contains(baseName)) return baseName;
        for (int i = 2; i < 200; i++) {
            String suffix = "(" + i + ")";
            String prefix = baseName.length() + suffix.length() > 100
                    ? baseName.substring(0, 100 - suffix.length()) : baseName;
            String candidate = prefix + suffix;
            if (!usedNames.contains(candidate)) return candidate;
        }
        return baseName;
    }

    public List<ApiCaseDraft> copyPool(List<ApiCaseDraft> pool) {
        List<ApiCaseDraft> copies = new ArrayList<>();
        if (pool != null) {
            for (ApiCaseDraft d : pool) copies.add(copyDraft(d));
        }
        return copies;
    }

    private ApiCaseDraft copyDraft(ApiCaseDraft d) {
        ApiCaseDraft copy = new ApiCaseDraft();
        BeanUtils.copyProperties(d, copy);
        if (d.getQuery() != null) copy.setQuery(materializer.copyList(d.getQuery()));
        if (d.getRequestHeader() != null) copy.setRequestHeader(materializer.copyList(d.getRequestHeader()));
        if (d.getCookies() != null) copy.setCookies(materializer.copyList(d.getCookies()));
        if (d.getBody() != null) copy.setBody(materializer.deepCopy(d.getBody()));
        if (d.getApiResultAssert() != null) {
            copy.setApiResultAssert(materializer.copyList(d.getApiResultAssert()));
        }
        if (d.getAssociationExtraction() != null) {
            copy.setAssociationExtraction(materializer.copyList(d.getAssociationExtraction()));
        }
        if (d.getOverrides() != null) {
            ApiCaseDraft.Overrides ov = new ApiCaseDraft.Overrides();
            BeanUtils.copyProperties(d.getOverrides(), ov);
            copy.setOverrides(ov);
        }
        if (d.getAssertions() != null) copy.setAssertions(new ArrayList<>(d.getAssertions()));
        if (d.getExtractions() != null) copy.setExtractions(new ArrayList<>(d.getExtractions()));
        if (d.getWarnings() != null) copy.setWarnings(new ArrayList<>(d.getWarnings()));
        return copy;
    }

    public static class MergeOutcome {
        public List<ApiCaseDraft> newPool;
        public String reply;
        public int addedCount;
        public int updatedCount;
        public int removedCount;
        public List<String> uncertainties = new ArrayList<>();
        public List<String> warnings = new ArrayList<>();
        public List<Map<String, Object>> skippedDuplicates = new ArrayList<>();
    }
}
