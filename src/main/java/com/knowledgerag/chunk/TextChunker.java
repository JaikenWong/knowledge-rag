package com.knowledgerag.chunk;

import java.util.ArrayList;
import java.util.List;

/**
 * 按 Markdown 标题和空行分段，再把段落装进不超过 {@code maxChars} 的块。
 * 单个段落超长时，优先在句号处切开，并用 {@code overlapChars} 让相邻块有一点重叠。
 * <p>
 * 围栏代码块（```）里的 # 不当成标题。
 */
public class TextChunker {

    private final int maxChars;
    private final int overlapChars;

    public TextChunker(int maxChars, int overlapChars) {
        if (maxChars < 1) {
            throw new IllegalArgumentException("maxChars must be positive");
        }
        if (overlapChars < 0 || overlapChars >= maxChars) {
            throw new IllegalArgumentException("overlapChars must be >= 0 and < maxChars");
        }
        this.maxChars = maxChars;
        this.overlapChars = overlapChars;
    }

    public List<TextChunk> chunk(String text) {
        if (text == null || text.isBlank()) {
            return List.of();
        }
        String normalized = text.replace("\r\n", "\n").replace('\r', '\n').trim();
        List<TextChunk> chunks = new ArrayList<>();
        for (Section section : splitSections(normalized)) {
            appendSection(section, chunks);
        }
        return List.copyOf(chunks);
    }

    private void appendSection(Section section, List<TextChunk> out) {
        List<String> paragraphs = paragraphs(section.body());
        if (paragraphs.isEmpty()) {
            if (section.heading() != null) {
                emit(out, section.heading(), section.heading());
            }
            return;
        }
        List<String> pieces = new ArrayList<>();
        int limit = bodyLimit(section.heading());
        for (String paragraph : paragraphs) {
            pieces.addAll(splitOversized(paragraph, limit));
        }
        StringBuilder body = new StringBuilder();
        for (String piece : pieces) {
            String joined = body.isEmpty() ? piece : body + "\n\n" + piece;
            if (render(section.heading(), joined).length() <= maxChars) {
                body.setLength(0);
                body.append(joined);
            } else {
                if (!body.isEmpty()) {
                    emit(out, section.heading(), render(section.heading(), body.toString()));
                    body.setLength(0);
                }
                body.append(piece);
            }
        }
        if (!body.isEmpty()) {
            emit(out, section.heading(), render(section.heading(), body.toString()));
        }
    }

    private int bodyLimit(String heading) {
        if (heading == null) {
            return maxChars;
        }
        int prefix = heading.length() + 2;
        if (prefix >= maxChars) {
            return maxChars;
        }
        return maxChars - prefix;
    }

    private String render(String heading, String body) {
        String trimmed = body.trim();
        if (heading == null || heading.isBlank()) {
            return trimmed;
        }
        String prefix = heading + "\n\n";
        if (prefix.length() >= maxChars) {
            return trimmed;
        }
        return prefix + trimmed;
    }

    private List<String> splitOversized(String paragraph, int limit) {
        if (paragraph.length() <= limit) {
            return List.of(paragraph);
        }
        List<String> parts = new ArrayList<>();
        int start = 0;
        while (start < paragraph.length()) {
            int end = Math.min(paragraph.length(), start + limit);
            if (end < paragraph.length()) {
                int breakAt = findBreak(paragraph, start, end);
                if (breakAt > start) {
                    end = breakAt;
                }
            }
            if (end <= start) {
                end = Math.min(paragraph.length(), start + 1);
            }
            String piece = paragraph.substring(start, end).trim();
            if (!piece.isEmpty()) {
                parts.add(piece);
            }
            if (end >= paragraph.length()) {
                break;
            }
            int next = end - overlapChars;
            if (next <= start) {
                next = start + 1;
            }
            start = next;
        }
        return parts;
    }

    /**
     * 在窗口后半段找句读或空白，避免把一句话拦腰截断。找不到就用窗口右边界。
     */
    private int findBreak(String text, int start, int end) {
        int min = start + Math.max(1, (end - start) / 2);
        for (int i = end - 1; i >= min; i--) {
            char c = text.charAt(i);
            if (c == '。' || c == '！' || c == '？' || c == '.' || c == '!' || c == '?' || c == '\n' || c == '；' || c == ';') {
                return i + 1;
            }
        }
        for (int i = end - 1; i >= min; i--) {
            if (Character.isWhitespace(text.charAt(i))) {
                return i;
            }
        }
        return end;
    }

    private List<Section> splitSections(String text) {
        List<Section> sections = new ArrayList<>();
        String heading = null;
        StringBuilder body = new StringBuilder();
        boolean inFence = false;
        for (String line : text.split("\n", -1)) {
            if (line.startsWith("```")) {
                inFence = !inFence;
                body.append(line).append('\n');
                continue;
            }
            if (!inFence && isHeading(line)) {
                sections.add(new Section(heading, body.toString()));
                heading = line.trim();
                body = new StringBuilder();
                continue;
            }
            body.append(line).append('\n');
        }
        sections.add(new Section(heading, body.toString()));
        return sections;
    }

    private static boolean isHeading(String line) {
        int hashes = 0;
        while (hashes < line.length() && line.charAt(hashes) == '#') {
            hashes++;
        }
        return hashes >= 1 && hashes <= 6
                && hashes < line.length()
                && line.charAt(hashes) == ' '
                && !line.substring(hashes + 1).isBlank();
    }

    private static List<String> paragraphs(String body) {
        List<String> result = new ArrayList<>();
        for (String part : body.split("\\n\\s*\\n")) {
            String trimmed = part.trim();
            if (!trimmed.isEmpty()) {
                result.add(trimmed);
            }
        }
        return result;
    }

    private static void emit(List<TextChunk> out, String heading, String text) {
        String cleaned = text.trim();
        if (cleaned.isEmpty()) {
            return;
        }
        out.add(new TextChunk(out.size(), heading, cleaned));
    }

    private record Section(String heading, String body) {
    }
}
