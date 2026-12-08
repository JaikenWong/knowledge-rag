package com.knowledgerag.chunk;

/**
 * 一个分块。{@code heading} 是该段所属的 Markdown 标题行（没有标题时为 null）。
 * {@code text} 会带上标题，方便向量里也包含章节信息。
 */
public record TextChunk(int index, String heading, String text) {
}
