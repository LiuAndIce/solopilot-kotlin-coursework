package edu.course.solopilot.ui

import android.Manifest
import android.app.Activity
import android.os.Bundle
import android.content.Intent
import android.content.pm.PackageManager
import android.media.*
import android.speech.RecognizerIntent
import android.speech.tts.TextToSpeech
import android.util.Base64
import android.webkit.*
import edu.course.solopilot.domain.*
import edu.course.solopilot.data.LocalRepository
import edu.course.solopilot.service.*
import org.json.*
import java.time.LocalDate
import java.time.Instant
import java.time.ZoneId
import java.util.*
import java.util.concurrent.Executors

class MainActivity : Activity() {
    private lateinit var web:WebView
    private lateinit var repo:LocalRepository
    private val work=Executors.newSingleThreadExecutor()
    private val audio=Executors.newSingleThreadExecutor()
    private var tts:TextToSpeech?=null
    @Volatile private var recording=false
    @Volatile private var clip=ShortArray(0)
    private var recordId=""; private var dictateId=""; private var ready=false
    private val purposeScript="""
        (function(){
          var main=document.getElementById('main'); if(!main) return;
          if(!document.getElementById('solo-purpose-style')){
            var style=document.createElement('style'); style.id='solo-purpose-style';
            style.textContent='.purpose{background:#292236;color:#fff;padding:17px;margin:12px 0 18px;border-left:5px solid #ff886e}.purpose h2{margin:0 0 7px;color:#fff}.purpose p{margin:5px 0;color:#eee8f2}.purpose-flow{display:grid;grid-template-columns:repeat(4,1fr);gap:7px;margin-top:13px}.purpose-step{border:1px solid #6e607c;padding:9px 7px;color:#fff;font-size:12px}.purpose-step b{display:block;color:#ffb19f;font-size:16px}.purpose-links{display:flex;gap:7px;flex-wrap:wrap;margin-top:12px}.purpose-links button{background:#ff886e;color:#292236;border:0}.purpose-links button.alt{background:#fff;color:#292236}@media(max-width:520px){.purpose-flow{grid-template-columns:1fr 1fr}}';
            document.head.appendChild(style);
          }
          function addPurpose(){
            var heading=main.querySelector('h1');
            if(!heading || heading.textContent.indexOf('学习首页')<0 || document.getElementById('solo-purpose')) return;
            var box=document.createElement('section'); box.id='solo-purpose'; box.className='purpose';
            box.innerHTML='<h2>AI 外语口语陪练</h2><p>选择真实生活或求职场景，与 AI 进行多轮角色扮演。先听示范，再开口回答，系统会把识别内容、语法问题和更自然的表达整理给你。</p><div class="purpose-flow"><div class="purpose-step"><b>01 选场景</b>机场、餐厅、求职面试</div><div class="purpose-step"><b>02 听示范</b>先理解语境和地道表达</div><div class="purpose-step"><b>03 开口说</b>浏览器直接使用麦克风</div><div class="purpose-step"><b>04 看纠错</b>获得评分、改写和复练建议</div></div><p><strong>当前配置：</strong>在线模型和 Azure 语音评测可以稍后在设置中补充，基础口语练习无需安装应用。</p><div class="purpose-links"><button data-jump="voice">开始口语练习</button><button data-jump="chat" class="alt">进入 AI 对话</button></div>';
            heading.insertAdjacentElement('afterend',box);
            box.querySelectorAll('[data-jump]').forEach(function(button){button.onclick=function(){var target=document.querySelector('[data-page="'+button.dataset.jump+'"]');if(target)target.click();};});
          }
          new MutationObserver(addPurpose).observe(main,{childList:true,subtree:true}); addPurpose();
        })()
    """.trimIndent()
    override fun onCreate(saved:Bundle?){super.onCreate(saved);repo=LocalRepository(this);tts=TextToSpeech(this){ready=it==TextToSpeech.SUCCESS};web=WebView(this);web.settings.javaScriptEnabled=true;web.settings.allowFileAccess=false;web.settings.allowContentAccess=false
        web.webChromeClient=WebChromeClient();web.webViewClient=object:WebViewClient(){override fun shouldOverrideUrlLoading(view:WebView,request:WebResourceRequest)=true;override fun onPageFinished(view:WebView,url:String){super.onPageFinished(view,url);view.evaluateJavascript(purposeScript,null)}};web.addJavascriptInterface(Bridge(),"Workspace");setContentView(web);web.loadUrl("file:///android_asset/index.html")}
    private fun respond(id:String,value:Any?=null,error:String=""){val packet=JSONObject().put("id",id).put("value",value).put("error",error);runOnUiThread{if(!isDestroyed && !isFinishing)web.evaluateJavascript("window.settle($packet)",null)}}
    private fun prefs()=getSharedPreferences("voice-${repo.currentUser!!.username}",MODE_PRIVATE)
    private fun uid()=UUID.randomUUID().toString()
    private fun snapshot():JSONObject {
        val user=repo.currentUser?:return JSONObject();val cfg=repo.api()
        return JSONObject().put("name",user.nickname).put("goal",user.goal).put("industry",user.industry).put("identity",user.identity).put("premium",user.premium).put("live",cfg.live).put("endpoint",cfg.endpoint).put("model",cfg.model).put("region",prefs().getString("region","" )).put("voiceReady",!prefs().getString("key","").isNullOrBlank())
            .put("sessions",JSONArray().apply{repo.sessions().forEach{session->put(JSONObject().put("id",session.id).put("title",session.title).put("messages",JSONArray().apply{session.messages.forEach{put(JSONObject().put("role",it.role).put("text",it.text))}}))}})
            .put("tasks",JSONArray().apply{repo.tasks().forEach{put(JSONObject().put("id",it.id).put("title",it.title).put("done",it.done).put("due",it.due))}})
            .put("notes",JSONArray().apply{repo.knowledge().forEach{put(JSONObject().put("id",it.id).put("title",it.title).put("content",it.content))}})
            .put("drafts",JSONArray().apply{repo.drafts().forEach{put(JSONObject().put("id",it.id).put("title",it.title).put("body",it.body).put("favorite",it.favorite))}})
    }
    inner class Bridge {
        @JavascriptInterface fun call(id:String,action:String,raw:String){val data=JSONObject(raw)
            if(action in listOf("record","stop","speak","dictate")){runOnUiThread{runCatching{when(action){
                "record"->{require(!recording && repo.currentUser!=null);recordId=id;if(checkSelfPermission(Manifest.permission.RECORD_AUDIO)!=PackageManager.PERMISSION_GRANTED)requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO),51)else begin(id)}
                "stop"->{recording=false;if(recordId.isNotEmpty()){respond(recordId,error="录音已取消。");recordId=""};respond(id,true)}
                "dictate"->{dictateId=id;startActivityForResult(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,RecognizerIntent.LANGUAGE_MODEL_FREE_FORM).putExtra(RecognizerIntent.EXTRA_LANGUAGE,"zh-CN"),52)}
                else->{require(ready && (tts?.setLanguage(if(data.optBoolean("english"))Locale.US else Locale.CHINA)?:-1)>=0){"设备缺少对应朗读语音包。"};tts?.speak(data.getString("text"),TextToSpeech.QUEUE_FLUSH,null,uid());respond(id,true)}
            }}.onFailure{respond(id,error=it.message?:"设备语音服务不可用。")}};return}
            work.execute{runCatching{dispatch(action,data)}.onSuccess{respond(id,it)}.onFailure{respond(id,error=it.message?:"操作失败，请重试。")}}
        }
    }
    private fun dispatch(action:String,data:JSONObject):Any {
        fun str(key:String)=data.optString(key).trim()
        fun today(time:Long)=Instant.ofEpochMilli(time).atZone(ZoneId.systemDefault()).toLocalDate()==LocalDate.now()
        when(action){
            "state"->return snapshot()
            "register"->repo.register(str("account"),data.getString("password"),str("name"),str("identity"),str("industry"),str("goal"))
            "login"->repo.login(str("account"),data.getString("password"))
            "logout"->{clip=ShortArray(0);repo.logout()}
            else->{val user=requireNotNull(repo.currentUser){"请先登录。"};when(action){
                "note"->{BusinessRules.validateKnowledge(str("title"),str("content"))?.let{error(it)};repo.saveKnowledge(KnowledgeEntry(uid(),str("title"),str("content"),""))}
                "delNote"->repo.deleteKnowledge(str("id"));"toggle"->repo.toggleTask(str("id"));"delTask"->repo.deleteTask(str("id"));"clear"->repo.clearHistory()
                "task"->{require(str("title").length in 1..100){"任务标题需为 1 至 100 字。"};repo.saveTask(BusinessTask(uid(),str("title"),"",LocalDate.parse(str("due")).toString(),"普通"))}
                "plan"->{val date=LocalDate.now().toString();val existing=repo.tasks().filter{it.due==date}.map{it.title};listOf("围绕${user.goal.take(26)}访谈一位客户","为${user.industry.take(20)}客户准备报价样稿","记录客户反馈并确定明日行动").filterNot{it in existing}.forEach{repo.saveTask(BusinessTask(uid(),it,"",date,"普通"))}}
                "ask"->{val input=str("input");BusinessRules.validateMessage(input)?.let{error(it)};val prev=repo.sessions().firstOrNull{it.id==str("session")}?:repo.newSession(input.take(22));require(user.premium || repo.sessions().sumOf{s->s.messages.count{it.role=="user" && today(it.time)}}<20){"今日免费 20 轮已用完。"};val query=if(str("template")=="经营咨询")input else "${str("template")}：$input";val answer=ConfigurableAssistantService().respond(query,prev.messages,repo.knowledge(),repo.tasks(),repo.api());repo.saveSession(prev.copy(messages=prev.messages+AssistantMessage("user",input)+AssistantMessage("assistant",answer.text)));answer.drafts.forEach{repo.saveDraft(it)};return JSONObject().put("state",snapshot()).put("session",prev.id)}
                "draft"->{val product=str("product");require(product.length in 1..300){"请输入 1 至 300 字产品资料。"};val kind=str("kind");val text=if(repo.api().live) ConfigurableAssistantService().respond("为$product 写一份$kind",emptyList(),repo.knowledge(),repo.tasks(),repo.api()).let{it.drafts.firstOrNull()?.body?:it.text} else when(kind){"短视频脚本"->"镜头一：展示客户遇到的问题。\n镜头二：拍下「$product」实际使用的一个步骤。\n镜头三：邀请观众留言想看的细节。";else->"今天想介绍「$product」。如果你也在比较不同方案，欢迎告诉我你的使用场景，我可以准备一份具体建议。"};repo.saveDraft(Draft(uid(),kind,"$kind · ${product.take(16)}",text))}
                "favorite"->{val draft=repo.drafts().first{it.id==str("id")};repo.saveDraft(draft.copy(favorite=!draft.favorite))}
                "daily"->{val date=LocalDate.now().toString();val tasks=repo.tasks().filter{it.due==date};val questions=repo.sessions().flatMap{it.messages}.filter{it.role=="user" && today(it.time)};val notes=repo.knowledge().filter{today(it.created)};repo.saveDraft(Draft(uid(),"日报","$date 经营日报","今日到期：${tasks.count{it.done}} / ${tasks.size} 项已完成。\n讨论：${questions.takeLast(3).joinToString("；"){it.text.take(38)}.ifBlank{"暂无"}}\n新增资料：${notes.joinToString("、"){it.title}.ifBlank{"暂无"}}\n下一步：${tasks.firstOrNull{!it.done}?.title?:"安排一次客户回访"}"))}
                "upgrade"->repo.upgrade()
                "settings"->{val old=repo.api();val live=data.optBoolean("live");val key=str("key").ifBlank{old.key};require(!live || (str("endpoint").startsWith("https://") && key.isNotBlank() && str("model").isNotBlank())){"请补齐 HTTPS 地址、模型和密钥。"};val region=str("region");require(region.isBlank()||region.matches(Regex("[a-z0-9-]{2,32}"))){"区域格式不正确。"};repo.saveApi(ApiSettings(str("endpoint"),key,str("model"),live));prefs().edit().apply{putString("region",region);if(str("speechKey").isNotBlank())putString("key",str("speechKey"))}.apply()}
                "assess"->{val samples=clip;require(samples.isNotEmpty()){"先录一段声音。"};return VoiceLab.assess(prefs().getString("region","").orEmpty(),prefs().getString("key","").orEmpty(),str("reference"),samples)}
                else->error("未知操作。")
            }}
        };return snapshot()
    }
    private fun begin(request:String){recordId="";recording=true;clip=ShortArray(0);tts?.stop();audio.execute{runCatching{
        val buffer=AudioRecord.getMinBufferSize(16000,AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_16BIT);require(buffer>0){"设备不支持单声道录音。"};val recorder=AudioRecord(MediaRecorder.AudioSource.MIC,16000,AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_16BIT,maxOf(buffer,4096));val output=ShortArray(16000*12);var count=0
        try{require(recorder.state==AudioRecord.STATE_INITIALIZED){"麦克风不可用。"};recorder.startRecording();while(recording && count<output.size){val size=recorder.read(output,count,minOf(1024,output.size-count));require(size>0){"录音中断。"};count+=size}}finally{runCatching{recorder.stop()};recorder.release()};require(count>=4000){"录音太短。"};clip=output.copyOf(count);JSONObject().put("wav",Base64.encodeToString(VoiceLab.wave(clip),Base64.NO_WRAP)).put("hint",VoiceLab.onset(clip))
    }.onSuccess{respond(request,it)}.onFailure{respond(request,error=it.message?:"录音失败。")};recording=false}}
    override fun onRequestPermissionsResult(code:Int,permissions:Array<out String>,results:IntArray){super.onRequestPermissionsResult(code,permissions,results);if(code==51 && recordId.isNotEmpty()){if(results.firstOrNull()==PackageManager.PERMISSION_GRANTED)begin(recordId)else {respond(recordId,error="麦克风权限未开启。");recordId=""}}}
    @Deprecated("Platform result") override fun onActivityResult(code:Int,result:Int,data:Intent?){super.onActivityResult(code,result,data);if(code==52)respond(dictateId,data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull().orEmpty())}
    override fun onStop(){recording=false;super.onStop()}
    override fun onDestroy(){recording=false;tts?.shutdown();work.shutdownNow();audio.shutdownNow();web.destroy();super.onDestroy()}
}
