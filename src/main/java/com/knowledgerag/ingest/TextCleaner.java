package com.knowledgerag.ingest;

/**
 * 入库前的轻量清洗：统一换行、去掉行尾空白和空字符，把连续空行压到最多两行。
 */
public class TextCleaner {

    public String clean(String raw) {
        if (raw == null || raw.isEmpty()) {
            return "";
        }
        String normalized = raw.replace("\u0000", "").replace("\r\n", "\n").replace('\r', '\n');
        StringBuilder out = new StringBuilder();
        int blankRun = 0;
        for (String line : normalized.split("\n", -1)) {
            String stripped = stripTrailing(line);
            if (stripped.isBlank()) {
                blankRun++;
                if (blankRun <= 2) {
                    out.append('\n');
                }
                continue;
            }
            blankRun = 0;
            out.append(stripped).append('\n');
        }
        return out.toString().trim();
    }

    private static String stripTrailing(String line) {
        int end = line.length();
        while (end > 0 && Character.isWhitespace(line.charAt(end - 1))) {
            end--;
        }
        return line.substring(0, end);
    }
}
