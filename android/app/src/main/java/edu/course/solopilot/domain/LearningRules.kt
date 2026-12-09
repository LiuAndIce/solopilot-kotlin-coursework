package edu.course.solopilot.domain

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale

object BusinessRules {
    const val FREE_DAILY_MESSAGES = 20

    fun validateMessage(text: String): String? = when {
        text.isBlank() -> "先输入一条想法或问题。"
        text.length > 1000 -> "每次输入最多 1000 个字符。"
        else -> null
    }

    fun validateKnowledge(title: String, content: String): String? = when {
        title.isBlank() -> "知识标题不能为空。"
        title.length > 60 -> "知识标题最多 60 个字符。"
        content.isBlank() -> "知识内容不能为空。"
        content.length > 4000 -> "单条知识最多 4000 个字符。"
        else -> null
    }

    fun stats(sessions: List<AssistantSession>, tasks: List<BusinessTask>, knowledge: List<KnowledgeEntry>, drafts: List<Draft>): BusinessStats {
        val days = (6 downTo 0).map { offset ->
            val target = LocalDate.now().minusDays(offset.toLong())
            tasks.count { task -> Instant.ofEpochMilli(task.created).atZone(ZoneId.systemDefault()).toLocalDate() == target && task.done }
        }
        return BusinessStats(sessions.sumOf { it.messages.count { message -> message.role == "user" } }, tasks.count { it.done }, knowledge.size, drafts.size, days)
    }

    fun retrieve(query: String, entries: List<KnowledgeEntry>): List<KnowledgeEntry> {
        val normalized=query.lowercase(Locale.ROOT)
        val terms=(Regex("[a-z0-9]{2,}").findAll(normalized).map { it.value } + Regex("[\\p{IsHan}]+").findAll(normalized).flatMap { it.value.windowed(2).asSequence() }).distinct().toList()
        if (terms.isEmpty()) return emptyList()
        return entries.map { entry ->
            val source = "${entry.title} ${entry.content} ${entry.tags}".lowercase(Locale.ROOT)
            entry to terms.count { source.contains(it) }
        }.filter { it.second > 0 }.sortedByDescending { it.second }.take(5).map { it.first }
    }
}

object LocalAssistant {
    fun reply(input: String, retrieved: List<KnowledgeEntry>, tasks: List<BusinessTask>): String {
        val lower = input.lowercase(Locale.ROOT)
        val context = retrieved.firstOrNull()?.let { "我参考了你的资料《${it.title}》：${it.content.take(80)}" }
        return when {
            lower.contains("任务") || lower.contains("今天") || lower.contains("todo") -> {
                val next = tasks.filterNot { it.done }.take(3).joinToString("、") { it.title }
                if (next.isBlank()) "今天还没有未完成任务，可以先创建一个最小行动。" else "今天建议先推进：$next。先完成最影响现金流的一项，再处理低优先级事项。"
            }
            lower.contains("文案") || lower.contains("朋友圈") || lower.contains("营销") -> "可以先用这个结构：用户痛点 → 你的解决方式 → 一个具体结果 → 轻量行动邀请。示例：把今天最容易卡住的工作交给我，先用 15 分钟整理清楚，再决定下一步。"
            lower.contains("日报") || lower.contains("复盘") -> "今日复盘建议写三行：完成了什么、哪里浪费了时间、明天只推进哪一个关键结果。把行动写成可验证的动词，避免只写‘继续努力’。"
            context != null -> "$context\n\n结合这条资料，我建议先把问题拆成一个今天能验证的小实验，再记录结果，方便下次继续追问。"
            else -> "我会把问题拆成目标、约束和下一步行动。你可以告诉我当前最想推进的是获客、交付、内容还是时间安排。"
        }
    }
}
