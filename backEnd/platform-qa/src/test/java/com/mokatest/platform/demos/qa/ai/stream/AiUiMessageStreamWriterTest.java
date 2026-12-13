package com.mokatest.platform.demos.qa.ai.stream;

import com.mokatest.platform.demos.ai.stream.AiUiMessageStreamWriter;
import org.junit.jupiter.api.Test;
import org.springframework.web.servlet.mvc.method.annotation.ResponseBodyEmitter;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class AiUiMessageStreamWriterTest {

    @Test
    void writesV1FramesInOrderAndDoneOnce() {
        CapturingEmitter emitter = new CapturingEmitter();
        AiUiMessageStreamWriter writer = new AiUiMessageStreamWriter(emitter);

        writer.start("msg_1", null);
        writer.startStep();
        writer.textStart("txt_1");
        writer.textDelta("txt_1", "你好");
        writer.textEnd("txt_1");
        writer.finishStep();
        writer.finish("stop", null);
        writer.done();
        writer.done();

        String raw = emitter.raw();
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
        CapturingEmitter emitter = new CapturingEmitter();
        AiUiMessageStreamWriter writer = new AiUiMessageStreamWriter(emitter);

        writer.textStart("txt_1");
        writer.done();
        writer.textDelta("txt_1", "late");

        String raw = emitter.raw();
        assertThat(raw).contains("data:{\"type\":\"text-start\",\"id\":\"txt_1\"}\n\n");
        assertThat(raw).contains("data:[DONE]\n\n");
        assertThat(raw).doesNotContain("late");
    }

    @Test
    void writesDataPartWithPayload() {
        CapturingEmitter emitter = new CapturingEmitter();
        AiUiMessageStreamWriter writer = new AiUiMessageStreamWriter(emitter);

        writer.data("data-record", Map.of("recordNo", "r1"));

        assertThat(emitter.raw())
                .contains("data:{\"type\":\"data-record\",\"data\":{\"recordNo\":\"r1\"}}\n\n");
    }

    private static final class CapturingEmitter extends SseEmitter {

        private final List<Set<ResponseBodyEmitter.DataWithMediaType>> batches = new ArrayList<>();

        @Override
        public void send(SseEventBuilder builder) {
            batches.add(builder.build());
        }

        String raw() {
            StringBuilder sb = new StringBuilder();
            for (Set<ResponseBodyEmitter.DataWithMediaType> batch : batches) {
                for (ResponseBodyEmitter.DataWithMediaType item : batch) {
                    if (item.getData() != null) {
                        sb.append(item.getData());
                    }
                }
            }
            return sb.toString();
        }
    }
}
