package edu.course.solopilot.data

import android.content.Context
import android.util.AtomicFile
import android.util.Base64
import edu.course.solopilot.domain.*
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.UUID

class LocalRepository(context: Context) {
    private val directory = File(context.filesDir, "solopilot").apply { mkdirs() }
    private val preferences = context.getSharedPreferences("solopilot-account", Context.MODE_PRIVATE)
    private val usersFile = AtomicFile(File(directory, "users.json"))
    var currentUser: User? = null
        private set

    init { currentUser = users().firstOrNull { it.username == preferences.getString("active", "") } }

    private fun read(file: AtomicFile): JSONObject = try { JSONObject(file.openRead().bufferedReader().use { it.readText() }) } catch (_: java.io.FileNotFoundException) { JSONObject() }
    private fun write(file: AtomicFile, json: JSONObject) {
        val output = file.startWrite()
        try { output.write(json.toString().toByteArray(Charsets.UTF_8)); file.finishWrite(output) } catch (failure: Exception) { file.failWrite(output); throw failure }
    }
    private fun hash(password: String, salt: String): String = javax.crypto.SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(javax.crypto.spec.PBEKeySpec(password.toCharArray(), Base64.decode(salt, 0), 120000, 256)).encoded.joinToString("") { "%02x".format(it) }
    private fun users(): List<User> {
        val rows = read(usersFile).optJSONArray("users") ?: JSONArray()
        return (0 until rows.length()).map { i -> rows.getJSONObject(i).let { row -> User(row.getString("username"), row.getString("nickname"), row.getString("identity"), row.getString("industry"), row.getString("goal"), row.getString("salt"), row.getString("hash"), row.optBoolean("premium")) } }
    }
    private fun saveUsers(items: List<User>) = write(usersFile, JSONObject().put("users", JSONArray().apply { items.forEach { user -> put(JSONObject().put("username", user.username).put("nickname", user.nickname).put("identity", user.identity).put("industry", user.industry).put("goal", user.goal).put("salt", user.salt).put("hash", user.passwordHash).put("premium", user.premium)) } }))

    @Synchronized fun register(username: String, password: String, nickname: String, identity: String, industry: String, goal: String) {
        require(username.matches(Regex("[A-Za-z0-9_]{3,24}"))) { "账号需为 3～24 位字母、数字或下划线。" }
        require(password.length in 6..64) { "密码长度需为 6～64 位。" }
        require(nickname.isNotBlank() && nickname.length <= 20 && listOf(identity,industry,goal).all { it.isNotBlank() && it.length <= 100 }) { "请填写称呼（不超过20字）、身份、行业和经营目标（各不超过100字）。" }
        val existing = users(); require(existing.none { it.username == username }) { "这个账号已经存在。" }
        val salt = Base64.encodeToString(ByteArray(16).also { SecureRandom().nextBytes(it) }, Base64.NO_WRAP)
        val user = User(username, nickname.trim(), identity.trim(), industry.trim(), goal.trim(), salt, hash(password, salt))
        saveUsers(existing + user); currentUser = user; preferences.edit().putString("active", username).apply()
    }
    @Synchronized fun login(username: String, password: String) {
        val user = users().firstOrNull { it.username == username } ?: error("账号或密码错误。")
        require(MessageDigest.isEqual(hash(password, user.salt).toByteArray(), user.passwordHash.toByteArray())) { "账号或密码错误。" }
        currentUser = user; preferences.edit().putString("active", username).apply()
    }
    @Synchronized fun logout() { currentUser = null; preferences.edit().remove("active").apply() }
    @Synchronized fun upgrade() { val updated = requireNotNull(currentUser).copy(premium = true); saveUsers(users().map { if (it.username == updated.username) updated else it }); currentUser = updated }
    private fun stateFile() = AtomicFile(File(directory, "workspace-${requireNotNull(currentUser).username}.json"))
    private fun state() = read(stateFile())

    @Synchronized fun sessions(): List<AssistantSession> = state().optJSONArray("sessions")?.let { array -> (0 until array.length()).map { i -> array.getJSONObject(i).let { row -> AssistantSession(row.getString("id"), row.getString("title"), row.getLong("started"), row.getJSONArray("messages").let { messages -> (0 until messages.length()).map { j -> messages.getJSONObject(j).let { AssistantMessage(it.getString("role"), it.getString("text"), it.getLong("time")) } } }) } } } ?: emptyList()
    @Synchronized fun saveSession(session: AssistantSession) { val all = sessions().filterNot { it.id == session.id } + session; write(stateFile(), state().put("sessions", JSONArray().apply { all.forEach { item -> put(JSONObject().put("id", item.id).put("title", item.title).put("started", item.started).put("messages", JSONArray().apply { item.messages.forEach { put(JSONObject().put("role", it.role).put("text", it.text).put("time", it.time)) } })) } })) }
    @Synchronized fun knowledge(): List<KnowledgeEntry> = state().optJSONArray("knowledge")?.let { array -> (0 until array.length()).map { i -> array.getJSONObject(i).let { KnowledgeEntry(it.getString("id"), it.getString("title"), it.getString("content"), it.optString("tags"), it.getLong("created")) } } } ?: emptyList()
    @Synchronized fun saveKnowledge(entry: KnowledgeEntry) { saveKnowledgeList(knowledge().filterNot { it.id == entry.id } + entry) }
    @Synchronized fun deleteKnowledge(id: String) { saveKnowledgeList(knowledge().filterNot { it.id == id }) }
    private fun saveKnowledgeList(items: List<KnowledgeEntry>) { write(stateFile(), state().put("knowledge", JSONArray().apply { items.forEach { put(JSONObject().put("id", it.id).put("title", it.title).put("content", it.content).put("tags", it.tags).put("created", it.created)) } })) }
    @Synchronized fun tasks(): List<BusinessTask> = state().optJSONArray("tasks")?.let { array -> (0 until array.length()).map { i -> array.getJSONObject(i).let { BusinessTask(it.getString("id"), it.getString("title"), it.optString("detail"), it.optString("due"), it.optString("priority", "普通"), it.optBoolean("done"), it.getLong("created")) } } } ?: emptyList()
    @Synchronized fun saveTask(task: BusinessTask) { saveTaskList(tasks().filterNot { it.id == task.id } + task) }
    private fun saveTaskList(items: List<BusinessTask>) { write(stateFile(), state().put("tasks", JSONArray().apply { items.forEach { put(JSONObject().put("id", it.id).put("title", it.title).put("detail", it.detail).put("due", it.due).put("priority", it.priority).put("done", it.done).put("created", it.created)) } })) }
    @Synchronized fun toggleTask(id: String) { saveTaskList(tasks().map { if (it.id == id) it.copy(done = !it.done) else it }) }
    @Synchronized fun deleteTask(id: String) { saveTaskList(tasks().filterNot { it.id == id }) }
    @Synchronized fun drafts(): List<Draft> = state().optJSONArray("drafts")?.let { array -> (0 until array.length()).map { i -> array.getJSONObject(i).let { Draft(it.getString("id"), it.getString("kind"), it.getString("title"), it.getString("body"), it.getLong("created"), it.optBoolean("favorite")) } } } ?: emptyList()
    @Synchronized fun saveDraft(draft: Draft) { val all = drafts().filterNot { it.id == draft.id } + draft; write(stateFile(), state().put("drafts", JSONArray().apply { all.forEach { put(JSONObject().put("id", it.id).put("kind", it.kind).put("title", it.title).put("body", it.body).put("created", it.created).put("favorite", it.favorite)) } })) }
    @Synchronized fun api() = state().optJSONObject("api")?.let { ApiSettings(it.optString("endpoint"), it.optString("key"), it.optString("model"), it.optBoolean("live")) } ?: ApiSettings()
    @Synchronized fun saveApi(settings: ApiSettings) { write(stateFile(), state().put("api", JSONObject().put("endpoint", settings.endpoint).put("key", settings.key).put("model", settings.model).put("live", settings.live))) }
    @Synchronized fun clearHistory() { write(stateFile(), state().put("sessions", JSONArray())) }
    fun newSession(title: String) = AssistantSession(UUID.randomUUID().toString(), title, System.currentTimeMillis(), emptyList())
}
