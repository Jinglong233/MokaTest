package com.mokatest.platform.demos.qa.knowledge.service;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class RichDocumentParserTest {

    @Test
    void tableRecordsBecomeReadableLinesWithHeadingPath() {
        String html = "<h1>登录页字段规范</h1><h2>账号</h2>"
                + "<table style=\"width: auto;\"><tbody>"
                + "<tr><td style=\"width: auto;\">中文名</td><td colSpan=\"1\">账号</td></tr>"
                + "<tr><td>必填</td><td>是；去首尾空格</td></tr>"
                + "<tr><td>格式</td><td>支持用户名/手机号/邮箱</td></tr>"
                + "</tbody></table>";

        List<String> chunks = KnowledgeChunker.toChunks(RichDocumentParser.parse(html));

        assertThat(chunks).hasSize(1);
        String chunk = chunks.get(0);
        assertThat(chunk).startsWith("登录页字段规范 > 账号\n");
        assertThat(chunk).contains("中文名：账号", "必填：是；去首尾空格", "格式：支持用户名/手机号/邮箱");
        assertThat(chunk).doesNotContain("<", "colSpan", "style=");
    }

    @Test
    void headerTablePairsColumns() {
        String html = "<table><thead><tr><th>字段</th><th>规则</th></tr></thead><tbody>"
                + "<tr><td>账号</td><td>必填</td></tr>"
                + "<tr><td>密码</td><td>8-32 位</td></tr>"
                + "</tbody></table>";

        List<String> chunks = KnowledgeChunker.toChunks(RichDocumentParser.parse(html));

        assertThat(chunks).hasSize(1);
        assertThat(chunks.get(0)).contains("字段：账号；规则：必填", "字段：密码；规则：8-32 位");
    }

    @Test
    void sectionsDoNotMixAcrossHeadings() {
        String html = "<h2>A</h2><p>甲内容</p><h2>B</h2><p>乙内容</p>";

        List<String> chunks = KnowledgeChunker.toChunks(RichDocumentParser.parse(html));

        assertThat(chunks).hasSize(2);
        assertThat(chunks.get(0)).isEqualTo("A\n甲内容");
        assertThat(chunks.get(1)).isEqualTo("B\n乙内容");
    }

    @Test
    void listCodeAndImageAltAreKeptTagsDropped() {
        String html = "<ul><li>第一步：输入账号</li><li>第二步：输入密码</li></ul>"
                + "<pre><code>login(\"a\", \"b\")</code></pre>"
                + "<p><img alt=\"验证码示例图\" src=\"x.png\"><img src=\"y.png\"></p>";

        List<String> chunks = KnowledgeChunker.toChunks(RichDocumentParser.parse(html));

        String all = String.join("\n", chunks);
        assertThat(all).contains("第一步：输入账号", "第二步：输入密码", "login(\"a\", \"b\")", "验证码示例图");
        assertThat(all).doesNotContain("x.png", "y.png", "<img");
    }

    @Test
    void longParagraphIsSplitWithoutLosingContent() {
        String paragraph = "规则。".repeat(400);
        String html = "<p>" + paragraph + "</p>";

        List<String> chunks = KnowledgeChunker.toChunks(RichDocumentParser.parse(html));

        assertThat(chunks.size()).isGreaterThan(1);
        assertThat(chunks).allSatisfy(chunk -> assertThat(chunk.length()).isLessThanOrEqualTo(700));
        assertThat(String.join("", chunks).replace(" ", "")).isEqualTo(paragraph);
    }

    @Test
    void plainTextKeepsMarkdownHeadingsAndDecodesEntities() {
        String text = "# 登录规则\n账号必须&nbsp;必填 &amp; 去空格\n第二行";

        List<String> chunks = KnowledgeChunker.toChunks(RichDocumentParser.parse(text));

        assertThat(chunks).hasSize(1);
        assertThat(chunks.get(0)).startsWith("登录规则\n");
        assertThat(chunks.get(0)).contains("账号必须 必填 & 去空格", "第二行");
    }

    @Test
    void emptyOrImageOnlyContentProducesNoChunks() {
        assertThat(KnowledgeChunker.toChunks(RichDocumentParser.parse("<p> </p><img src=\"a.png\">"))).isEmpty();
        assertThat(KnowledgeChunker.toChunks(RichDocumentParser.parse(""))).isEmpty();
    }
}