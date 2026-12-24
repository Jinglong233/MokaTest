package com.mokatest.platform.demos.qa.ai.stream;

import com.mokatest.platform.demos.ai.stream.AiUiMessageStreamWriter;
import org.junit.jupiter.api.Test;
import org.springframework.http.codec.ServerSentEvent;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class AiUiMessageStreamWriterTest {

    @Test
    void writesV1FramesInOrderAndDoneOnce() {
        AiUiMessageStreamWriter writer = new AiUiMessageStreamWriter();

        writer.start("msg_1", null);
        writer.startStep();
        writer.textStart("txt_1");
        writer.textDelta("txt_1", "你好");
        writer.textEnd("txt_1");
        writer.finishStep();
        writer.finish("stop", null);
        writer.done();
        writer.done();
        writer.complete();

        String raw = collectRaw(writer);
        String start = "data:{\"type\":\"start\",\"messageId\":\"msg_1\"}\n\n";
        String delta = "data:{\"type\":\"text-delta\",\"id\":\"txt_1\",\"delta\":\"你好\"}\n\n";
        String finish = "data:{\"type\":\"finish\",\"finishReason\":\"stop\"}\n\n";
        String done = "data:[DONE]\n\n";

        assertThat(raw).startsWith(start);
        assertThat(raw.indexOf("data:{\"type\":\"start-step\"}\n\n")).isGreaterThan(raw.indexOf(start));
        assertThat(raw.indexOf(delta)).isGreaterThan(raw.indexOf("data:{\"type\":\"text-start\""));
        assertThat(raw.indexOf(finish)).isGreaterThan(raw.indexOf(delta));
        assertThat(raw.indexOf(done)).isGreaterThan(raw.indexOf(finish));
        // [DONE] 只能出现一次
        assertThat(raw.split("\\[DONE]", -1)).hasSize(2);
        // 只发 data 帧，不发命名事件
        assertThat(raw).doesNotContain("event:");
    }

    @Test
    void stopsWritingAfterDone() {
        AiUiMessageStreamWriter writer = new AiUiMessageStreamWriter();

        writer.textStart("txt_1");
        writer.done();
        writer.textDelta("txt_1", "late");
        writer.complete();

        String raw = collectRaw(writer);
        assertThat(raw).contains("data:{\"type\":\"text-start\",\"id\":\"txt_1\"}\n\n");
        assertThat(raw).contains("data:[DONE]\n\n");
        assertThat(raw).doesNotContain("late");
    }

    @Test
    void writesDataPartWithPayload() {
        AiUiMessageStreamWriter writer = new AiUiMessageStreamWriter();

        writer.data("data-record", Map.of("recordNo", "r1"));
        writer.complete();

        assertThat(collectRaw(writer))
                .contains("data:{\"type\":\"data-record\",\"data\":{\"recordNo\":\"r1\"}}\n\n");
    }

    @Test
    void writesPingAsCommentAndStopsWhenDisconnected() {
        AiUiMessageStreamWriter writer = new AiUiMessageStreamWriter();

        writer.ping();
        writer.markDisconnected();
        writer.ping();
        writer.textDelta("txt_1", "late");

        String raw = collectRaw(writer);
        assertThat(raw).isEqualTo(":ping\n\n");
    }

    private static String collectRaw(AiUiMessageStreamWriter writer) {
        List<ServerSentEvent<String>> events = writer.stream().collectList().block();
        StringBuilder sb = new StringBuilder();
        if (events == null) {
            return "";
        }
        for (ServerSentEvent<String> event : events) {
            if (event.comment() != null) {
                sb.append(":").append(event.comment()).append("\n\n");
            }
            if (event.data() != null) {
                sb.append("data:").append(event.data()).append("\n\n");
            }
        }
        return sb.toString();
    }
}
