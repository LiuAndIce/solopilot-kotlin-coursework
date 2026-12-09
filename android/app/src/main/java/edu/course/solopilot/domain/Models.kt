package edu.course.solopilot.domain

data class User(
    val username: String,
    val nickname: String,
    val identity: String,
    val industry: String,
    val goal: String,
    val salt: String,
    val passwordHash: String,
    val premium: Boolean = false
)

data class ApiSettings(
    val endpoint: String = "",
    val key: String = "",
    val model: String = "",
    val live: Boolean = false
)

data class AssistantMessage(val role: String, val text: String, val time: Long = System.currentTimeMillis())
data class AssistantSession(val id: String, val title: String, val started: Long, val messages: List<AssistantMessage>)
data class KnowledgeEntry(val id: String, val title: String, val content: String, val tags: String, val created: Long = System.currentTimeMillis())
data class BusinessTask(val id: String, val title: String, val detail: String, val due: String, val priority: String, val done: Boolean = false, val created: Long = System.currentTimeMillis())
data class Draft(val id: String, val kind: String, val title: String, val body: String, val created: Long = System.currentTimeMillis(), val favorite: Boolean = false)
data class BusinessStats(val conversations: Int, val completedTasks: Int, val knowledgeCount: Int, val draftCount: Int, val dailyTasks: List<Int>)
