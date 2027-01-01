package com.mokatest.platform.demos.ai.heal;

import com.mokatest.platform.demos.domain.ui.Element;
import com.mokatest.platform.demos.domain.ui.LocatorCandidate;
import com.mokatest.platform.demos.domain.ui.dto.ElementDTO;
import com.microsoft.playwright.Frame;
import com.microsoft.playwright.Locator;
import lombok.Builder;
import lombok.Data;
import lombok.Value;

import java.util.List;

public final class HealModels {

    private HealModels() {
    }

    public enum VerificationMode {
        CLICK,
        INPUT,
        UPLOAD,
        DOM,
        IFRAME,
        ASSERT_ATTR
    }

    public record CandidateSpec(String type, String value, String reason, String frameKey) {
    }

    public record ModelReply(String text, Integer inputTokens, Integer outputTokens,
                             String modelName, String finishReason, long durationMs) {
    }

    public static class VerifiedCandidate {
        private final LocatorCandidate candidate;
        private final Frame frame;
        private final Locator locator;
        private final String frameKey;
        private final List<LocatorCandidate> frameChain;
        private final String reason;
        private final boolean preserveInnerLocator;

        public VerifiedCandidate(LocatorCandidate candidate, Frame frame, Locator locator,
                                 String frameKey, List<LocatorCandidate> frameChain, String reason) {
            this(candidate, frame, locator, frameKey, frameChain, reason, false);
        }

        public VerifiedCandidate(LocatorCandidate candidate, Frame frame, Locator locator,
                                 String frameKey, List<LocatorCandidate> frameChain, String reason,
                                 boolean preserveInnerLocator) {
            this.candidate = candidate;
            this.frame = frame;
            this.locator = locator;
            this.frameKey = frameKey;
            this.frameChain = frameChain == null ? List.of() : List.copyOf(frameChain);
            this.reason = reason;
            this.preserveInnerLocator = preserveInnerLocator;
        }

        public boolean isPreserveInnerLocator() {
            return preserveInnerLocator;
        }

        public LocatorCandidate getCandidate() {
            return candidate;
        }

        public Frame getFrame() {
            return frame;
        }

        public Locator getLocator() {
            return locator;
        }

        public String getFrameKey() {
            return frameKey;
        }

        public List<LocatorCandidate> getFrameChain() {
            return frameChain;
        }

        public String getReason() {
            return reason;
        }
    }

    @Data
    public static class HealPlan {
        private String diagnosis;
        private List<VerifiedCandidate> currentFrameCandidates = new java.util.ArrayList<>();
        private List<VerifiedCandidate> crossFrameCandidates = new java.util.ArrayList<>();
        private long modelDurationMs;
    }

    @Value
    @Builder
    public static class HealRequest {
        String stepName;
        Integer stepId;
        String stepType;
        ElementDTO elementDTO;
        Element resolvedElement;
        String targetType;
        String elementField;
        String assertLocation;
        Integer assertIndex;
        VerificationMode verificationMode;
        String actionDetail;
        List<LocatorCandidate> oldChain;
    }
}
