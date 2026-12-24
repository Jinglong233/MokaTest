package com.mokatest.platform.demos.qa.knowledge.service;

import java.util.ArrayList;
import java.util.List;

/**
 * 结构化切片：按块组装 chunk，不跨章节，表格字段记录聚合到目标长度，
 * 每个 chunk 前置章节路径作为上下文。
 */
public final class KnowledgeChunker {

    static final int TARGET_LENGTH = 500;
    static final int MAX_LENGTH = 700;

    private KnowledgeChunker() {
    }

    public static List<String> toChunks(List<RichDocumentParser.Block> blocks) {
        List<String> chunks = new ArrayList<>();
        if (blocks == null || blocks.isEmpty()) {
            return chunks;
        }
        List<Heading> headingPath = new ArrayList<>();
        StringBuilder body = new StringBuilder();
        String chunkPath = "";
        for (RichDocumentParser.Block block : blocks) {
            if (block.type() == RichDocumentParser.BlockType.HEADING) {
                flush(chunks, chunkPath, body);
                while (!headingPath.isEmpty()
                        && headingPath.get(headingPath.size() - 1).level() >= block.level()) {
                    headingPath.remove(headingPath.size() - 1);
                }
                headingPath.add(new Heading(block.level(), block.text()));
                chunkPath = joinPath(headingPath);
                continue;
            }
            String currentPath = joinPath(headingPath);
            if (!currentPath.equals(chunkPath)) {
                flush(chunks, chunkPath, body);
                chunkPath = currentPath;
            }
            appendBlock(chunks, chunkPath, body, block.text());
        }
        flush(chunks, chunkPath, body);
        return chunks;
    }

    private static String joinPath(List<Heading> headingPath) {
        StringBuilder path = new StringBuilder();
        for (Heading heading : headingPath) {
            if (path.length() > 0) {
                path.append(" > ");
            }
            path.append(heading.text());
        }
        return path.toString();
    }

    private record Heading(int level, String text) {
    }

    private static void appendBlock(List<String> chunks, String path, StringBuilder body, String text) {
        if (text == null || text.isEmpty()) {
            return;
        }
        if (text.length() > MAX_LENGTH) {
            flush(chunks, path, body);
            for (String piece : splitLong(text)) {
                chunks.add(withPath(path, piece));
            }
            return;
        }
        if (body.length() > 0
                && (body.length() >= TARGET_LENGTH || body.length() + 1 + text.length() > MAX_LENGTH)) {
            flush(chunks, path, body);
        }
        if (body.length() > 0) {
            body.append('\n');
        }
        body.append(text);
    }

    private static void flush(List<String> chunks, String path, StringBuilder body) {
        if (body.length() == 0) {
            return;
        }
        chunks.add(withPath(path, body.toString()));
        body.setLength(0);
    }

    private static String withPath(String path, String body) {
        return path.isEmpty() ? body : path + "\n" + body;
    }

    private static List<String> splitLong(String text) {
        List<String> pieces = new ArrayList<>();
        String remaining = text;
        while (remaining.length() > MAX_LENGTH) {
            int cut = findCut(remaining);
            pieces.add(remaining.substring(0, cut).trim());
            remaining = remaining.substring(cut).trim();
        }
        if (!remaining.isEmpty()) {
            pieces.add(remaining);
        }
        return pieces;
    }

    /** 优先在句末或换行处截断，找不到就硬切 */
    private static int findCut(String text) {
        int floor = MAX_LENGTH / 2;
        for (int i = MAX_LENGTH; i > floor; i--) {
            char ch = text.charAt(i - 1);
            if (ch == '。' || ch == '！' || ch == '？' || ch == '；' || ch == '\n'
                    || ch == '.' || ch == '!' || ch == '?' || ch == ';') {
                return i;
            }
        }
        return MAX_LENGTH;
    }
}