package com.mokatest.platform.demos.ai.heal;

import com.mokatest.platform.demos.domain.ui.LocatorCandidate;
import com.mokatest.platform.demos.domain.ui.SceneSetting;
import com.mokatest.platform.demos.domain.ui.TestStep;
import lombok.Data;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Component
public class LocatorHealProposalStore {

    public static final long TTL_MS = 24 * 60 * 60 * 1000L;

    private final Map<String, Proposal> proposals = new ConcurrentHashMap<>();

    public void save(Proposal proposal) {
        if (proposal == null || proposal.getSuggestionId() == null) return;
        cleanupExpired();
        proposals.put(proposal.getSuggestionId(), proposal);
    }

    public Proposal get(String suggestionId) {
        if (suggestionId == null) return null;
        Proposal p = proposals.get(suggestionId);
        if (p == null) return null;
        if (System.currentTimeMillis() > p.getExpiresAt()) {
            proposals.remove(suggestionId, p);
            return null;
        }
        return p;
    }

    public void cleanupExpired() {
        long now = System.currentTimeMillis();
        proposals.entrySet().removeIf(e -> now > e.getValue().getExpiresAt());
    }

    @Data
    public static class Proposal {
        private String suggestionId;
        private String patchId;
        private String sessionId;
        private Integer projectId;
        private Integer sceneId;
        private Integer stepId;
        private String stepName;
        private long createdAt;
        private long expiresAt;
        private volatile String status = "PENDING";
        private String scopeUsed;

        private String targetType;
        private String elementField;
        private String assertLocation;
        private Integer assertIndex;
        private String locatorSource;
        private Integer elementId;
        private String elementName;
        private String oldType;
        private String oldValue;
        private String newType;
        private String newValue;
        private List<Map<String, Object>> oldChain;
        private List<Map<String, Object>> newChain;
        private String diagnosis;
        private String healResultStatus;
        private String stepStatus;
        private String targetFingerprint;

        private String patchKind;
        private volatile String verifyStatus;
        private volatile String verifyError;
        private volatile String traceFileId;
        private volatile List<Map<String, Object>> insertedStepsPreview;
        private volatile Integer boundaryAfterStepId;
        private volatile List<Integer> coveredStepIds = new java.util.ArrayList<>();
        private volatile boolean updateTargetLocator = true;
        private volatile boolean reuseExistingExit = false;
        private volatile String verifyNote;
        private volatile List<Map<String, Object>> patchLocatorItems = new java.util.ArrayList<>();
        private volatile List<String> dismissedItemKeys = new java.util.concurrent.CopyOnWriteArrayList<>();
        private volatile List<String> appliedItemKeys = new java.util.concurrent.CopyOnWriteArrayList<>();
        private List<LocatorCandidate> currentRootChain;
        private List<LocatorCandidate> targetRootChain;
        private volatile List<FrameLeg> frameLegs;
        private volatile List<String> startFrameIdentities;
        private volatile List<List<LocatorCandidate>> startLevelCandidates;
        private volatile List<LocatorCandidate> endCurrentRootChain;
        private volatile List<String> endCurrentIdentities;
        private volatile List<TestStep> patchedSteps;
        private volatile String baseSceneFingerprint;
        private volatile String appliedSceneFingerprint;
        private SceneSetting sceneSetting;
        private String storageStateJson;
        private Map<String, Object> baseVariables;

        private String backupFileId;
        private String originalStepDetailJson;
        private List<LocatorCandidate> originalLibraryChain;
        private Map<Integer, Map<String, Object>> originalStepSnapshots;
        private List<Integer> insertedStepIds;

        public Map<String, Object> toPublicMessage() {
            Map<String, Object> m = new java.util.LinkedHashMap<>();
            m.put("type", "HEAL_SUGGESTED");
            m.put("suggestionId", suggestionId);
            m.put("sceneId", sceneId);
            m.put("stepId", stepId);
            m.put("stepName", stepName);
            m.put("targetType", targetType);
            m.put("locatorSource", locatorSource);
            if (elementId != null) m.put("elementId", elementId);
            m.put("elementName", elementName);
            m.put("oldType", oldType);
            m.put("oldValue", oldValue);
            m.put("newType", newType);
            m.put("newValue", newValue);
            m.put("oldChain", oldChain == null ? List.of() : oldChain);
            m.put("newChain", newChain == null ? List.of() : newChain);
            if (diagnosis != null) m.put("diagnosis", diagnosis);
            m.put("status", status);
            if (healResultStatus != null) m.put("healResultStatus", healResultStatus);
            if (stepStatus != null) m.put("stepStatus", stepStatus);
            if (patchKind != null) {
                m.put("patchKind", patchKind);
                m.put("patchId", patchId);
                m.put("verifyStatus", verifyStatus == null ? "" : verifyStatus);
                m.put("verifyError", verifyError == null ? "" : verifyError);
                if (insertedStepsPreview != null) m.put("insertedSteps", insertedStepsPreview);
                m.put("boundaryAfterStepId", boundaryAfterStepId);
                m.put("updateTargetLocator", updateTargetLocator);
                m.put("reuseExistingExit", reuseExistingExit);
                if (verifyNote != null) m.put("verifyNote", verifyNote);
                m.put("patchLocatorItems", patchLocatorItems != null ? patchLocatorItems : List.of());
                m.put("remainingItemCount", remainingItemCount());
            }
            return m;
        }

        public int remainingItemCount() {
            int count = patchLocatorItems != null ? patchLocatorItems.size() : 0;
            if (insertedStepsPreview != null) {
                for (Map<String, Object> item : insertedStepsPreview) {
                    if (item == null || Boolean.FALSE.equals(item.get("inserted"))) continue;
                    if ("TARGET".equals(String.valueOf(item.get("phase")))) continue;
                    count++;
                }
            }
            return count;
        }
    }
}
