import com.google.gson.Gson
import com.google.gson.JsonParser
import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import java.net.InetSocketAddress
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration
import java.time.LocalDate
import java.util.UUID
import java.util.concurrent.Executors

private val json = Gson()
private val client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(6)).build()
private val scenes = mapOf("airport" to "airport check-in agent", "restaurant" to "restaurant server", "interview" to "job interviewer")
private val usage = mutableMapOf<String, Int>()
private var day = LocalDate.now()
private fun reserve(ip: String): Boolean = synchronized(usage) {
    if (day != LocalDate.now()) { day = LocalDate.now(); usage.clear() }
    if ((usage[ip] ?: 0) >= 40 || (usage["total"] ?: 0) >= 120) false else {
        usage[ip] = (usage[ip] ?: 0) + 1; usage["total"] = (usage["total"] ?: 0) + 1; true
    }
}
private fun send(exchange: HttpExchange, status: Int, data: Map<String, String>) {
    val bytes = json.toJson(data).toByteArray()
    exchange.responseHeaders.set("Content-Type", "application/json; charset=utf-8")
    exchange.responseHeaders.set("Cache-Control", "no-store")
    exchange.sendResponseHeaders(status, bytes.size.toLong()); exchange.responseBody.use { it.write(bytes) }
}
fun main() {
    val key = System.getenv("SILICONFLOW_KEY").orEmpty()
    val enableCloud = System.getenv("ENABLE_SILICONFLOW_FREE_MODELS") == "true"
    val service = HttpServer.create(InetSocketAddress(18773), 8)
    service.executor = Executors.newFixedThreadPool(2)
    service.createContext("/api/") { exchange ->
        try {
            val route = exchange.requestURI.path
            if (route == "/api/health") { send(exchange,200,mapOf("service" to "speakmate-v2")); return@createContext }
            if (route !in listOf("/api/chat", "/api/transcribe")) { send(exchange,404,mapOf("error" to "接口不存在")); return@createContext }
            if (!enableCloud || key.isBlank()) { send(exchange,503,mapOf("error" to "云端练习暂未启用")); return@createContext }
            if (exchange.requestMethod != "POST" || exchange.requestHeaders.getFirst("Origin") != "https://solopilot.qirin.love") { send(exchange,403,mapOf("error" to "请从练习页提交")); return@createContext }
            val limit = if (route.endsWith("transcribe")) 650000 else 16000
            val bytes = exchange.requestBody.readNBytes(limit + 1)
            require(bytes.isNotEmpty() && bytes.size <= limit)
            val endpoint: String; val contentType: String; val body: ByteArray
            if (route.endsWith("chat")) {
                val request = JsonParser.parseString(bytes.toString(Charsets.UTF_8)).asJsonObject
                val role = scenes.getValue(request.get("scene").asString)
                val messages = mutableListOf(mapOf("role" to "system", "content" to "You are an English-speaking $role. Continue the role-play in 1-2 English sentences with a follow-up question. Add one brief Chinese grammar or wording suggestion only if relevant. Never infer pronunciation from text."))
                for (entry in request.getAsJsonArray("turns").toList().takeLast(8)) {
                    val turn = entry.asJsonObject; val who = turn.get("role").asString; val text = turn.get("text").asString.trim()
                    require(who in listOf("assistant","user") && text.length in 1..1000); messages.add(mapOf("role" to who,"content" to text))
                }
                require(messages.last()["role"] == "user")
                endpoint="chat/completions"; contentType="application/json"; body=json.toJson(mapOf("model" to "XingChenAGI/Xing4.1-Preview","messages" to messages,"max_tokens" to 180,"enable_thinking" to false)).toByteArray()
            } else {
                require(bytes.size >= 2048 && bytes.copyOfRange(0,4).decodeToString()=="RIFF" && bytes.copyOfRange(8,12).decodeToString()=="WAVE")
                val boundary=UUID.randomUUID().toString(); endpoint="audio/transcriptions"; contentType="multipart/form-data; boundary=$boundary"
                body="--$boundary\r\nContent-Disposition: form-data; name=\"model\"\r\n\r\nFunAudioLLM/SenseVoiceSmall\r\n--$boundary\r\nContent-Disposition: form-data; name=\"file\"; filename=\"turn.wav\"\r\nContent-Type: audio/wav\r\n\r\n".toByteArray()+bytes+"\r\n--$boundary--\r\n".toByteArray()
            }
            if (!reserve(exchange.requestHeaders.getFirst("X-Real-IP") ?: "local")) {send(exchange,429,mapOf("error" to "今日练习额度已用完")); return@createContext}
            val response=client.send(HttpRequest.newBuilder(URI("https://api.siliconflow.cn/v1/$endpoint")).timeout(Duration.ofSeconds(25)).header("Authorization","Bearer $key").header("Content-Type",contentType).POST(HttpRequest.BodyPublishers.ofByteArray(body)).build(),HttpResponse.BodyHandlers.ofByteArray())
            if (response.statusCode() !in 200..299) {
                send(exchange,503,mapOf("error" to if(response.statusCode()==402) "硅基流动推理余额不足" else "云服务暂不可用（${response.statusCode()}）")); return@createContext
            }
            val result=JsonParser.parseString(response.body().decodeToString()).asJsonObject
            val text=if(route.endsWith("chat")) result.getAsJsonArray("choices")[0].asJsonObject.getAsJsonObject("message").get("content").asString else result.get("text").asString
            send(exchange,200,mapOf("text" to text))
        } catch (_: java.io.IOException) { send(exchange,503,mapOf("error" to "云服务连接失败")) }
        catch (_: Exception) { send(exchange,400,mapOf("error" to "无法处理本次练习，请重新提交")) }
        finally { exchange.close() }
    }
    service.start()
}
