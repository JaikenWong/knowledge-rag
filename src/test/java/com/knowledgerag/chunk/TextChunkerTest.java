package com.knowledgerag.chunk;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

class TextChunkerTest {

    @Test
    void splitsOnHeadingsAndKeepsHeadingWithItsParagraph() {
        String text = """
                # 标题

                第一段。

                ## 小节

                第二段。
                """;
        List<TextChunk> chunks = new TextChunker(200, 20).chunk(text);

        assertEquals(2, chunks.size());
        assertEquals(0, chunks.get(0).index());
        assertEquals(1, chunks.get(1).index());
        assertEquals("# 标题", chunks.get(0).heading());
        assertEquals("## 小节", chunks.get(1).heading());
        assertTrue(chunks.get(0).text().contains("第一段"));
        assertFalse(chunks.get(0).text().contains("第二段"));
        assertTrue(chunks.get(1).text().startsWith("## 小节"));
        assertTrue(chunks.get(1).text().contains("第二段"));
    }

    @Test
    void keepsPreambleBeforeTheFirstHeading() {
        String text = """
                前言段落。

                # 后记

                后记段落。
                """;
        List<TextChunk> chunks = new TextChunker(200, 20).chunk(text);

        assertEquals(2, chunks.size());
        assertEquals(null, chunks.get(0).heading());
        assertTrue(chunks.get(0).text().contains("前言段落"));
        assertFalse(chunks.get(0).text().contains("后记段落"));
        assertEquals("# 后记", chunks.get(1).heading());
    }

    @Test
    void doesNotTreatHashInsideACodeFenceAsAHeading() {
        String text = """
                # 真标题

                介绍

                ```
                # 不是标题
                code
                ```

                正文结尾
                """;
        List<TextChunk> chunks = new TextChunker(500, 20).chunk(text);

        assertEquals(1, chunks.size());
        assertEquals("# 真标题", chunks.get(0).heading());
        assertTrue(chunks.get(0).text().contains("不是标题"));
        assertTrue(chunks.get(0).text().contains("正文结尾"));
    }

    @Test
    void mergesShortParagraphsUntilTheLimitAndRepeatsTheHeading() {
        String text = """
                # H

                aaaa

                bbbb

                cccc
                """;
        List<TextChunk> chunks = new TextChunker(16, 4).chunk(text);

        assertEquals(2, chunks.size());
        assertEquals("# H\n\naaaa\n\nbbbb", chunks.get(0).text());
        assertEquals("# H\n\ncccc", chunks.get(1).text());
        assertEquals(0, chunks.get(0).index());
        assertEquals(1, chunks.get(1).index());
    }

    @Test
    void hardSplitsALongParagraphAndOverlapsTheWindow() {
        String text = "abcdefghijklmnopqrstuvwxyz0123456789";
        List<TextChunk> chunks = new TextChunker(20, 5).chunk(text);

        assertTrue(chunks.size() >= 2);
        assertTrue(chunks.stream().allMatch(chunk -> chunk.text().length() <= 20));
        assertEquals(text.substring(0, 20), chunks.get(0).text());
        assertTrue(chunks.get(1).text().startsWith(text.substring(15, 20)));
    }

    @Test
    void prefersASentenceBoundaryOverAHardCut() {
        String sentence = "一二三四五六七八九。";
        String text = sentence.repeat(6);
        List<TextChunk> chunks = new TextChunker(25, 5).chunk(text);

        assertTrue(chunks.size() > 1);
        assertEquals(sentence.repeat(2), chunks.get(0).text());
        assertTrue(chunks.stream().allMatch(chunk -> chunk.text().length() <= 25));
        assertTrue(chunks.get(0).text().endsWith("。"));
    }

    @Test
    void headingOnlyDocumentStillProducesAChunk() {
        List<TextChunk> chunks = new TextChunker(100, 10).chunk("# 只有标题");

        assertEquals(1, chunks.size());
        assertEquals("# 只有标题", chunks.get(0).text());
        assertEquals("# 只有标题", chunks.get(0).heading());
        assertEquals(0, chunks.get(0).index());
    }

    @Test
    void blankInputYieldsNoChunks() {
        TextChunker chunker = new TextChunker(100, 10);
        assertTrue(chunker.chunk("").isEmpty());
        assertTrue(chunker.chunk("   \n\n  ").isEmpty());
        assertTrue(chunker.chunk(null).isEmpty());
    }

    @Test
    void rejectsOverlapThatIsNotSmallerThanTheChunk() {
        assertThrows(IllegalArgumentException.class, () -> new TextChunker(10, 10));
        assertThrows(IllegalArgumentException.class, () -> new TextChunker(10, -1));
        assertThrows(IllegalArgumentException.class, () -> new TextChunker(0, 0));
    }
}
