package edu.course.solopilot.service

import android.util.Base64
import org.json.JSONObject
import java.net.URL
import javax.net.ssl.HttpsURLConnection
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.sqrt

object VoiceLab {
    fun wave(samples:ShortArray):ByteArray {
        val buffer=ByteBuffer.allocate(44+samples.size*2).order(ByteOrder.LITTLE_ENDIAN)
        buffer.put("RIFF".toByteArray()).putInt(buffer.capacity()-8).put("WAVEfmt ".toByteArray()).putInt(16)
        buffer.putShort(1).putShort(1).putInt(16000).putInt(32000).putShort(2).putShort(16)
        buffer.put("data".toByteArray()).putInt(samples.size*2);samples.forEach{buffer.putShort(it)};return buffer.array()
    }
    fun onset(samples:ShortArray):String {
        var active=0;var hiss=0;var voiced=false
        for(frame in 0 until samples.size/160){val start=frame*160;var energy=0.0;var crossings=0
            for(index in start until start+160){val value=samples[index].toDouble();energy+=value*value;if(index>start && (samples[index]<0)!=(samples[index-1]<0)) crossings++}
            if(sqrt(energy/160)<180)continue
            active++;if(!voiced && active<=30){if(crossings>47)hiss++ else if(crossings<30)voiced=true}
        }
        return when{active<18->"有效声音不足，请靠近麦克风重录。";!voiced->"没有找到清楚的元音起点，请重读完整句话。";hiss<4->"句首未检测到清晰的持续摩擦声。先让气流从齿间通过，发出 /s/ 再接元音。听一次首词后重录。";else->"句首检测到摩擦声后接元音。请回听首词，检查 /s/ 与元音之间是否多加了音节。"}
    }
    fun assess(region:String,key:String,reference:String,samples:ShortArray):String {
        require(region.matches(Regex("[a-z0-9-]{2,32}")) && key.isNotBlank()){"请先填写 Azure Speech 区域和密钥。"}
        val connection=URL("https://$region.stt.speech.microsoft.com/speech/recognition/conversation/cognitiveservices/v1?language=en-US&format=detailed").openConnection() as HttpsURLConnection
        val config=JSONObject().put("ReferenceText",reference).put("GradingSystem","HundredMark").put("Granularity","Phoneme").put("Dimension","Comprehensive").put("EnableMiscue",true)
        try{connection.instanceFollowRedirects=false;connection.requestMethod="POST";connection.doOutput=true;connection.connectTimeout=12000;connection.readTimeout=35000
            connection.setRequestProperty("Ocp-Apim-Subscription-Key",key);connection.setRequestProperty("Pronunciation-Assessment",Base64.encodeToString(config.toString().toByteArray(),Base64.NO_WRAP));connection.setRequestProperty("Content-Type","audio/wav; codecs=audio/pcm; samplerate=16000")
            connection.outputStream.use{it.write(wave(samples))};require(connection.responseCode==200){"语音评测未成功（HTTP ${connection.responseCode}），检查区域、密钥或额度。"}
            val result=JSONObject(connection.inputStream.bufferedReader().use{it.readText()});require(result.optString("RecognitionStatus")=="Success"){"未识别到完整语音，请重录。"}
            val words=result.getJSONArray("NBest").getJSONObject(0).getJSONArray("Words");require(words.length()>0){"未返回逐词评测。"}
            return buildString {for(index in 0 until words.length()){val word=words.getJSONObject(index);val info=word.optJSONObject("PronunciationAssessment")?:word;val score=info.optDouble("AccuracyScore");append("${word.getString("Word")}  ·  ${if(score.isFinite()) "${score.toInt()}/100" else "未评分"}");append(when(info.optString("ErrorType")){"Mispronunciation"->"  建议慢读";"Omission"->"  漏读";"Insertion"->"  多读";else->""});word.optJSONArray("Phonemes")?.let{phones->for(pos in 0 until phones.length()){val phone=phones.getJSONObject(pos);if((phone.optJSONObject("PronunciationAssessment")?:phone).optDouble("AccuracyScore")<65)append("  复练 /${phone.optString("Phoneme")}/")}};appendLine()}}.trim()
        }finally{connection.disconnect()}
    }
}
