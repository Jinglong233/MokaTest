package com.mokatest.platform.demos.ai.browser;

import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class BrowserLivePreviewStoreTest {

    @Test
    void streamsLatestFrameAcrossStagesAndStopsOverwritingAfterFinish() {
        String token = "test-live-" + System.nanoTime();
        BrowserLivePreviewStore.start(token, "7");

        BrowserLivePreviewStore.updateTabs(token, "EXPLORING", "t1",
                java.util.List.of(java.util.Map.of("tabId", "t1", "image", "data:image/jpeg;base64,img1")));
        Map<String, Object> v1 = BrowserLivePreviewStore.snapshot(token);
        assertThat(v1.get("status")).isEqualTo("EXPLORING");
        assertThat(v1.get("image")).isEqualTo("data:image/jpeg;base64,img1");
        long ver1 = (Long) v1.get("frameVersion");

        BrowserLivePreviewStore.setStage(token, "REPLAYING");
        BrowserLivePreviewStore.updateTabs(token, "REPLAYING", "t1",
                java.util.List.of(java.util.Map.of("tabId", "t1", "image", "data:image/jpeg;base64,img2")));
        Map<String, Object> v2 = BrowserLivePreviewStore.snapshot(token);
        assertThat(v2.get("status")).isEqualTo("REPLAYING");
        assertThat((Long) v2.get("frameVersion")).isGreaterThan(ver1);
        assertThat(BrowserLivePreviewStore.ownedByOrClaim(token, "7")).isTrue();
        assertThat(BrowserLivePreviewStore.ownedByOrClaim(token, "8")).isFalse();

        BrowserLivePreviewStore.finish(token, false);
        BrowserLivePreviewStore.updateTabs(token, "REPLAYING", "t1",
                java.util.List.of(java.util.Map.of("tabId", "t1", "image", "data:image/jpeg;base64,late")));
        BrowserLivePreviewStore.finish(token, true);
        Map<String, Object> end = BrowserLivePreviewStore.snapshot(token);
        assertThat(end.get("status")).isEqualTo("FAILED");
        assertThat(end.get("image")).isEqualTo("data:image/jpeg;base64,img2");
    }

    @Test
    void pointerEventsAreSequencedIncrementalAndBounded() {
        String token = "test-ptr-" + System.nanoTime();
        BrowserLivePreviewStore.start(token, "1");
        BrowserLivePreviewStore.onClickBinding(token, "t1", BrowserLivePreviewStore.CLICK_BINDING_NAME, "{\"x\":0.25,\"y\":0.5}");
        BrowserLivePreviewStore.onClickBinding(token, "t1", "other_binding", "{\"x\":0.5,\"y\":0.5}");
        BrowserLivePreviewStore.onClickBinding(token, "t1", BrowserLivePreviewStore.CLICK_BINDING_NAME, "{\"x\":-0.1,\"y\":0.5}");
        BrowserLivePreviewStore.onClickBinding(token, "t2", BrowserLivePreviewStore.CLICK_BINDING_NAME, "{\"x\":0.6,\"y\":0.4}");

        Map<String, Object> all = BrowserLivePreviewStore.snapshot(token, 0);
        assertThat((Long) all.get("lastPointerSeq")).isEqualTo(2L);
        assertThat((java.util.List<?>) all.get("pointers")).hasSize(2);

        BrowserLivePreviewStore.onClickBinding(token, "t1", BrowserLivePreviewStore.CLICK_BINDING_NAME, "{\"x\":0.8,\"y\":0.2}");
        Map<String, Object> inc = BrowserLivePreviewStore.snapshot(token, 2);
        assertThat((java.util.List<?>) inc.get("pointers")).hasSize(1);
    }

    @Test
    void streamImageStrictlyMatchesRequestedTab() {
        String token = "test-stream-" + System.nanoTime();
        BrowserLivePreviewStore.start(token, "1");
        BrowserLivePreviewStore.updateTabs(token, "EXPLORING", "tabB", java.util.List.of(
                java.util.Map.of("tabId", "tabA", "image", "data:image/jpeg;base64,A"),
                java.util.Map.of("tabId", "tabB", "image", "data:image/jpeg;base64,B")));

        assertThat(BrowserLivePreviewStore.streamImage(token, "tabA")).isEqualTo("data:image/jpeg;base64,A");
        assertThat(BrowserLivePreviewStore.streamImage(token, "tabB")).isEqualTo("data:image/jpeg;base64,B");
        assertThat(BrowserLivePreviewStore.streamImage(token, null)).isEqualTo("data:image/jpeg;base64,B");
        assertThat(BrowserLivePreviewStore.streamImage(token, "not-exist-tab")).isNull();
    }
}
