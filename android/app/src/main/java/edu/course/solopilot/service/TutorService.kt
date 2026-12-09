package edu.course.solopilot.service

import edu.course.solopilot.domain.*
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

data class AssistantReply(val text: String, val drafts: List<Draft> = emptyList())

interface AssistantService {
    fun respond(input: String, history: List<AssistantMessage>, knowledge: List<KnowledgeEntry>, tasks: List<BusinessTask>, settings: ApiSettings): AssistantReply
}

class ConfigurableAssistantService : AssistantService {
    override fun respond(input: String, history: List<AssistantMessage>, knowledge: List<KnowledgeEntry>, tasks: List<BusinessTask>, settings: ApiSettings): AssistantReply {
        if (!settings.live) {
            val earlier = history.lastOrNull { it.role == "user" }?.text
            val followUp = earlier != null && listOf("继续", "上一个", "刚才", "具体一点").any { input.contains(it) }
            val query = if (followUp) "$earlier；$input" else input
            val answer = LocalAssistant.reply(query, BusinessRules.retrieve(query, knowledge), tasks)
            return AssistantReply(if (followUp) "接着你刚才的「$earlier」：\n$answer" else answer)
        }
        require(settings.endpoint.isNotBlank() && settings.key.isNotBlank() && settings.model.isNotBlank()) { "请先在设置中填写 API 地址、Key 和模型名称。" }
        val system = "You are SoloPilot, a practical AI co-founder for a one-person business. Give concise Chinese advice with concrete next actions. Use the user's knowledge when relevant. If asked for copy, produce usable copy. Return ONLY JSON: {\"reply\":\"Chinese answer\",\"drafts\":[{\"kind\":\"朋友圈文案\",\"title\":\"short title\",\"body\":\"usable draft\"}]}. Do not invent business data."
        val messages = JSONArray().put(JSONObject().put("role", "system").put("content", system))
        history.takeLast(20).forEach { messages.put(JSONObject().put("role", it.role).put("content", it.text)) }
        val context = BusinessRules.retrieve(input, knowledge).joinToString("\n") { "资料：${it.title}\n${it.content}" }
        val userContent = "用户问题：$input\n${if (context.isBlank()) "没有匹配的知识库资料。" else context}\n未完成任务：${tasks.filterNot { it.done }.take(8).joinToString("、") { it.title }}"
        messages.put(JSONObject().put("role", "user").put("content", userContent))
        val body = JSONObject().put("model", settings.model).put("messages", messages).put("temperature", 0.5).put("stream", false)
        val connection = URL(settings.endpoint).openConnection() as HttpURLConnection
        try {
            require(connection.url.protocol == "https") { "API 地址必须使用 HTTPS。" }
            connection.instanceFollowRedirects = false; connection.requestMethod = "POST"; connection.connectTimeout = 15000; connection.readTimeout = 60000; connection.doOutput = true
            connection.setRequestProperty("Content-Type", "application/json"); connection.setRequestProperty("Authorization", "Bearer ${settings.key}")
            connection.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            when (connection.responseCode) { 401, 403 -> error("AI 服务拒绝访问，请检查 Key。"); 429 -> error("AI 服务额度不足或请求过快，请稍后重试。"); in 200..299 -> Unit; else -> error("AI 服务暂时不可用，请重试。") }
            val raw = connection.inputStream.bufferedReader().use { it.readText() }
            val content = JSONObject(raw).getJSONArray("choices").getJSONObject(0).getJSONObject("message").getString("content").trim().removePrefix("```json").removePrefix("```").removeSuffix("```").trim()
            val json = JSONObject(content); val reply = json.getString("reply"); require(reply.isNotBlank() && reply.length <= 10000) { "AI 回复内容不完整。" }
            val drafts = (json.optJSONArray("drafts") ?: JSONArray()).let { array -> (0 until minOf(array.length(), 5)).map { i -> array.getJSONObject(i).let { Draft(java.util.UUID.randomUUID().toString(), it.optString("kind", "AI 文案"), it.optString("title", "未命名文案"), it.getString("body")) } } }
            return AssistantReply(reply, drafts)
        } catch (_: java.net.SocketTimeoutException) { error("AI 回复超时，请重试。") }
        catch (_: org.json.JSONException) { error("AI 返回格式异常，请重试。") }
        finally { connection.disconnect() }
    }
}
