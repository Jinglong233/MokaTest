package com.mokatest.platform.demos.qa.knowledge.service;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.nodes.Node;
import org.jsoup.nodes.TextNode;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.List;

/**
 * 富文本入库前的结构化解析：标题、段落、列表、表格、代码块转为带类型的文本块。
 * 纯文本内容按行解析，识别 Markdown 标题。
 */
public final class RichDocumentParser {

    public enum BlockType {
        HEADING, PARAGRAPH, LIST_ITEM, TABLE_RECORD, CODE
    }

    public record Block(BlockType type, int level, String text) {
    }

    private static final int MAX_TABLE_CELLS = 20;

    private RichDocumentParser() {
    }

    public static List<Block> parse(String html) {
        List<Block> blocks = new ArrayList<>();
        if (!StringUtils.hasText(html)) {
            return blocks;
        }
        Document document = Jsoup.parse(html);
        Element body = document.body();
        if (body.children().isEmpty()) {
            appendPlainText(body.wholeText(), blocks);
            return blocks;
        }
        for (Node node : body.childNodes()) {
            if (node instanceof Element element) {
                appendElement(element, blocks);
            } else if (node instanceof TextNode textNode) {
                String text = normalize(textNode.text());
                if (!text.isEmpty()) {
                    blocks.add(new Block(BlockType.PARAGRAPH, 0, text));
                }
            }
        }
        return blocks;
    }

    private static void appendElement(Element element, List<Block> blocks) {
        String tag = element.tagName().toLowerCase();
        switch (tag) {
            case "h1", "h2", "h3", "h4", "h5", "h6" -> {
                String text = normalize(element.text());
                if (!text.isEmpty()) {
                    blocks.add(new Block(BlockType.HEADING, tag.charAt(1) - '0', text));
                }
            }
            case "table" -> appendTable(element, blocks);
            case "ul", "ol" -> appendList(element, blocks);
            case "pre" -> {
                String text = element.wholeText().replace('\u00a0', ' ').trim();
                if (!text.isEmpty()) {
                    blocks.add(new Block(BlockType.CODE, 0, text));
                }
            }
            case "img" -> {
                String alt = normalize(element.attr("alt"));
                if (alt.length() >= 2) {
                    blocks.add(new Block(BlockType.PARAGRAPH, 0, alt));
                }
            }
            case "br", "hr" -> {
                // 仅作为块边界，不产生内容
            }
            case "p", "div", "blockquote", "section", "article", "tbody", "thead" -> {
                if (hasBlockChildren(element)) {
                    appendChildren(element, blocks);
                } else {
                    addParagraph(paragraphText(element), blocks);
                }
            }
            default -> {
                if (hasBlockChildren(element)) {
                    appendChildren(element, blocks);
                } else {
                    addParagraph(paragraphText(element), blocks);
                }
            }
        }
    }

    private static void appendChildren(Element parent, List<Block> blocks) {
        for (Element child : parent.children()) {
            appendElement(child, blocks);
        }
    }

    private static void addParagraph(String raw, List<Block> blocks) {
        String text = normalize(raw);
        if (!text.isEmpty()) {
            blocks.add(new Block(BlockType.PARAGRAPH, 0, text));
        }
    }

    /** 段落文本：正文加上段落内图片的 alt（图片本身不进索引） */
    private static String paragraphText(Element element) {
        StringBuilder text = new StringBuilder(element.text());
        for (Element img : element.select("img")) {
            String alt = normalize(img.attr("alt"));
            if (alt.length() >= 2) {
                if (text.length() > 0) {
                    text.append(' ');
                }
                text.append(alt);
            }
        }
        return text.toString();
    }

    private static void appendList(Element list, List<Block> blocks) {
        for (Element item : list.children()) {
            if (!"li".equalsIgnoreCase(item.tagName())) {
                continue;
            }
            String ownText = normalize(ownText(item));
            if (!ownText.isEmpty()) {
                blocks.add(new Block(BlockType.LIST_ITEM, 0, ownText));
            }
            for (Element nested : item.children()) {
                String tag = nested.tagName().toLowerCase();
                if ("ul".equals(tag) || "ol".equals(tag)) {
                    appendList(nested, blocks);
                }
            }
        }
    }

    private static String ownText(Element element) {
        StringBuilder text = new StringBuilder();
        for (Node node : element.childNodes()) {
            if (node instanceof TextNode textNode) {
                text.append(textNode.text());
            } else if (node instanceof Element child) {
                String tag = child.tagName().toLowerCase();
                if (!"ul".equals(tag) && !"ol".equals(tag) && !"table".equals(tag) && !"pre".equals(tag)) {
                    text.append(child.text());
                }
            }
        }
        return text.toString();
    }

    /**
     * 表格转换：表头型按"列：值"逐行成一条记录；无表头的两列表按"属性：值"成一条记录
     */
    private static void appendTable(Element table, List<Block> blocks) {
        List<Element> rows = directRows(table);
        if (rows.isEmpty()) {
            return;
        }
        if (isHeaderRow(rows.get(0))) {
            List<String> headers = cellTexts(rows.get(0));
            for (int i = 1; i < rows.size(); i++) {
                String record = joinRecord(headers, cellTexts(rows.get(i)));
                if (!record.isEmpty()) {
                    blocks.add(new Block(BlockType.TABLE_RECORD, 0, record));
                }
            }
            return;
        }
        boolean keyValue = rows.stream().allMatch(row -> cellTexts(row).size() == 2);
        for (Element row : rows) {
            List<String> cells = cellTexts(row);
            String record;
            if (keyValue) {
                String key = cells.get(0);
                String value = cells.size() > 1 ? cells.get(1) : "";
                record = key.isEmpty() ? value : (value.isEmpty() ? "" : key + "：" + value);
            } else {
                record = String.join("；", cells);
            }
            if (!StringUtils.hasText(record)) {
                continue;
            }
            blocks.add(new Block(BlockType.TABLE_RECORD, 0, record.trim()));
        }
    }

    private static List<Element> directRows(Element table) {
        List<Element> rows = new ArrayList<>();
        for (Element child : table.children()) {
            String tag = child.tagName().toLowerCase();
            if ("tr".equals(tag)) {
                rows.add(child);
            } else if ("thead".equals(tag) || "tbody".equals(tag) || "tfoot".equals(tag)) {
                for (Element row : child.children()) {
                    if ("tr".equalsIgnoreCase(row.tagName())) {
                        rows.add(row);
                    }
                }
            }
        }
        return rows;
    }

    private static boolean isHeaderRow(Element row) {
        for (Element cell : row.children()) {
            if ("th".equalsIgnoreCase(cell.tagName())) {
                return true;
            }
        }
        return false;
    }

    private static List<String> cellTexts(Element row) {
        List<String> texts = new ArrayList<>();
        for (Element cell : row.children()) {
            String tag = cell.tagName().toLowerCase();
            if (!"td".equals(tag) && !"th".equals(tag)) {
                continue;
            }
            if (texts.size() >= MAX_TABLE_CELLS) {
                break;
            }
            texts.add(normalize(cell.text()));
        }
        return texts;
    }

    private static String joinRecord(List<String> headers, List<String> cells) {
        StringBuilder record = new StringBuilder();
        int paired = Math.min(headers.size(), cells.size());
        for (int i = 0; i < paired; i++) {
            if (cells.get(i).isEmpty()) {
                continue;
            }
            if (record.length() > 0) {
                record.append('；');
            }
            String header = headers.get(i);
            record.append(header.isEmpty() ? cells.get(i) : header + "：" + cells.get(i));
        }
        for (int i = paired; i < cells.size(); i++) {
            if (cells.get(i).isEmpty()) {
                continue;
            }
            if (record.length() > 0) {
                record.append('；');
            }
            record.append(cells.get(i));
        }
        return record.toString();
    }

    private static boolean hasBlockChildren(Element element) {
        for (Element child : element.children()) {
            String tag = child.tagName().toLowerCase();
            if (tag.matches("h[1-6]|table|ul|ol|pre|p|div|blockquote|section|article")) {
                return true;
            }
        }
        return false;
    }

    private static void appendPlainText(String text, List<Block> blocks) {
        for (String line : text.split("\r?\n")) {
            String normalized = normalize(line);
            if (normalized.isEmpty()) {
                continue;
            }
            if (normalized.matches("^#{1,6}\\s+.*")) {
                int level = 0;
                while (level < normalized.length() && normalized.charAt(level) == '#') {
                    level++;
                }
                blocks.add(new Block(BlockType.HEADING, level, normalized.substring(level).trim()));
            } else {
                blocks.add(new Block(BlockType.PARAGRAPH, 0, normalized));
            }
        }
    }

    static String normalize(String text) {
        if (text == null) {
            return "";
        }
        return text.replace('\u00a0', ' ').replace('\u3000', ' ')
                .replaceAll("\\s+", " ")
                .trim();
    }
}