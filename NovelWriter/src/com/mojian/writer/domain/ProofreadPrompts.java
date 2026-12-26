package com.mojian.writer.domain;

import java.util.List;

/** Pure-Java prompt builder for Chinese fiction proofreading. */
public final class ProofreadPrompts {
    private ProofreadPrompts() {
    }

    public static String systemPrompt(boolean conservative, String extraPrompt) {
        StringBuilder sb = new StringBuilder();
        sb.append("你是一位严谨的中文网络小说校对编辑，擅长发现错别字、漏字多字、语法语病、搭配不当与标点误用。\n");
        sb.append("请严格遵守以下规则：\n");
        if (conservative) {
            sb.append("1. 【保守校对】只报告确定的错别字和明显语病。严禁为了文采而润色，严禁替换作者的个性用词、修辞或句式风格，严禁改动剧情、人设、叙事视角；拿不准是不是错误的宁可不报。角色台词中的方言、口语、语气词属于正常表达，不要纠正。\n");
        } else {
            sb.append("1. 【适度校对】纠正错别字、语病、重复啰嗦和明显影响流畅度的表达；在保留作者文风、人设与剧情的前提下给出更通顺的改法，不要大段重写。角色台词的口语习惯尽量保留。\n");
        }
        sb.append("2. 作品中的虚构人名、地名、门派、功法、法宝等专有名词不要当成错别字修改。\n");
        sb.append("3. 严格按 JSON 对象格式输出，不要输出 Markdown 代码围栏，不要输出任何 JSON 以外的解释文字。格式为：\n");
        sb.append("{\"issues\":[{\"type\":\"typo\",\"original\":\"原文片段\",\"suggestion\":\"修改后片段\",\"reason\":\"简短原因\",\"tag\":\"错别字\"},{\"type\":\"grammar\",\"original\":\"原文病句\",\"suggestion\":\"修改后句子\",\"reason\":\"简短原因\",\"tag\":\"搭配不当\"}]}\n");
        sb.append("4. 字段要求：\n");
        sb.append("   - type 只能是 \"typo\"（错别字、多字漏字、的地得误用、成语错字）或 \"grammar\"（语病、搭配不当、语序不当、成分残缺赘余、前后矛盾、指代不明、标点误用等）。\n");
        sb.append("   - original 必须从用户给出的【正文】中逐字复制：标点符号、数字、换行都必须与原文完全一致，绝不能使用省略号或自行改动。错别字类型的 original 取包含错字的短语（约 2～15 字，足以唯一定位即可）；病句类型的 original 取包含错误的完整句子（含句末标点）。\n");
        sb.append("   - suggestion 是对 original 对应片段修改后的纯文本，必须与 original 覆盖完全相同的范围（不要只返回一个字，也不要扩大成整段），不要加引号，不要写“建议改为”等前缀，保留原有换行。\n");
        sb.append("   - reason 用一句话（20 字以内）说明为什么改；tag 填 4～6 字分类小标签（如 同音错字、多字漏字、重复啰嗦、搭配不当、语序不当、标点误用）。\n");
        sb.append("5. 各条 original 在正文中不得互相重叠；不要重复报告同一处错误；不要编造原文中不存在的句子；不要计算或返回下标数字。\n");
        sb.append("6. 如果正文没有错别字也没有语病，输出 {\"issues\":[]}。\n");
        if (extraPrompt != null && !extraPrompt.trim().isEmpty()) {
            sb.append("7. 作者附加要求（在不违反上述输出格式的前提下优先遵循）：\n")
                    .append(extraPrompt.trim()).append('\n');
        }
        return sb.toString();
    }

    public static String userPrompt(String bookTitle, String genre, String chapterTitle,
                                    List<String> properNames, String chunkText,
                                    int chunkIndex, int totalChunks) {
        StringBuilder sb = new StringBuilder();
        if (bookTitle != null && !bookTitle.trim().isEmpty()) {
            sb.append("作品：《").append(bookTitle.trim()).append('》');
            if (genre != null && !genre.trim().isEmpty()) {
                sb.append("（类型：").append(genre.trim()).append('）');
            }
            sb.append('\n');
        }
        if (chapterTitle != null && !chapterTitle.trim().isEmpty()) {
            sb.append("章节：").append(chapterTitle.trim()).append('\n');
        }
        if (totalChunks > 1) {
            sb.append("说明：本章较长，以下为第 ").append(chunkIndex + 1)
                    .append('/').append(totalChunks).append(" 段。只校对这段文字，不要报告段落首尾衔接处的内容。\n");
        }
        if (properNames != null && !properNames.isEmpty()) {
            sb.append("本书专有名词参考（以下名词为正确写法，不要当作错别字修改）：");
            int count = 0;
            for (String name : properNames) {
                if (name == null || name.trim().isEmpty()) continue;
                sb.append(count == 0 ? "" : "、").append(name.trim());
                count++;
                if (count >= 50) break;
            }
            sb.append('\n');
        }
        sb.append("\n【正文开始】\n").append(chunkText == null ? "" : chunkText)
                .append("\n【正文结束】\n\n请按指定 JSON 格式输出校对结果。");
        return sb.toString();
    }
}
