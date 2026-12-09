'use strict';
const el = id => document.getElementById(id);
const prompts = {
  restaurant: ['What would you like to order?', 'Would you like anything to drink?', 'Is that for here or to go?'],
  airport: ['May I see your passport, please?', 'Do you have any bags to check?', 'Would you prefer a window or an aisle seat?'],
  interview: ['Could you introduce yourself?', 'Tell me about a project you enjoyed.', 'What would you like to learn next?']
};
let turns = [], recorder, stream, timer, wav, playback, working = false;
function notice(text) { el('notice').textContent = text; }
function lock(value) { working = value; for (const id of ['send','scene','recorder','choose']) el(id).disabled = value; }
function add(role, text, label) {
  turns.push({role, text}); const row = document.createElement('p'), title = document.createElement('b');
  title.textContent = label; row.append(title, document.createTextNode(text)); el('log').append(row);
}
function resetReview() { wav = null; if(playback) URL.revokeObjectURL(playback); playback = null; el('playback').removeAttribute('src'); el('review').hidden = true; el('confirmed').value=''; el('words').replaceChildren(); el('feedback').textContent=''; }
function begin() { turns=[]; resetReview(); el('log').replaceChildren(); el('reply').value=''; notice(''); add('assistant',prompts[el('scene').value][0],'陪练 · 开场'); }
async function api(route, body, type='application/json') {
  const res = await fetch('/api/'+route,{method:'POST',headers:{'Content-Type':type},body,signal:AbortSignal.timeout(35000)});
  const result = await res.json().catch(()=>({})); if(!res.ok) throw Error(result.error || '服务暂不可用'); return result;
}
let voicePlayer, voiceBusy=false;
async function speak(text) {
  if(voiceBusy)return; voiceBusy=true;voicePlayer?.pause();window.speechSynthesis?.cancel();
  try {
    const res=await fetch('/api/speak',{method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify({text:text.slice(0,320)}),signal:AbortSignal.timeout(30000)});
    if(!res.ok)throw Error(); const url=URL.createObjectURL(await res.blob()); voicePlayer=new Audio(url);
    voicePlayer.onended=voicePlayer.onpause=voicePlayer.onerror=()=>URL.revokeObjectURL(url);await voicePlayer.play();
  }catch{if(!window.speechSynthesis)return notice('示范音暂不可用。');const line=new SpeechSynthesisUtterance(text);line.lang='en-US';speechSynthesis.speak(line);notice('正在使用设备朗读。');}
  finally{voiceBusy=false;}
}
function makeButton(text, action) { const button=document.createElement('button'); button.textContent=text; button.onclick=action; return button; }
el('hear').onclick=()=>speak(turns.filter(turn=>turn.role==='assistant').at(-1).text.split('\n')[0]);
el('scene').onchange=begin;
el('send').onclick=async()=>{
  const text=el('reply').value.trim(); if(!text || working) return notice('先说或输入一句英文。');
  lock(true); add('user',text,'我'); el('reply').value=''; notice('正在等待陪练回复…');
  try {const result=await api('chat',JSON.stringify({scene:el('scene').value,turns:turns.slice(-8)})); add('assistant',result.text,'AI 陪练'); notice('');}
  catch(error){const script=prompts[el('scene').value], round=turns.filter(turn=>turn.role==='user').length; add('assistant',script[round%script.length],'本地情景练习'); notice(error.message+'；本轮使用预设提问，不是模型生成。');}
  finally{lock(false);}
};
async function toWave(blob) {
  const context=new AudioContext(); let decoded;
  try{decoded=await context.decodeAudioData(await blob.arrayBuffer());}finally{await context.close();}
  const offline=new OfflineAudioContext(1,Math.min(320000,Math.ceil(decoded.duration*16000)),16000);
  const source=offline.createBufferSource();source.buffer=decoded;source.connect(offline.destination);source.start();
  const samples=(await offline.startRendering()).getChannelData(0), bytes=new ArrayBuffer(44+samples.length*2), view=new DataView(bytes);
  const label=(offset,text)=>[...text].forEach((ch,index)=>view.setUint8(offset+index,ch.charCodeAt(0)));
  label(0,'RIFF');view.setUint32(4,bytes.byteLength-8,true);label(8,'WAVEfmt ');view.setUint32(16,16,true);view.setUint16(20,1,true);view.setUint16(22,1,true);view.setUint32(24,16000,true);view.setUint32(28,32000,true);view.setUint16(32,2,true);view.setUint16(34,16,true);label(36,'data');view.setUint32(40,samples.length*2,true);
  samples.forEach((value,index)=>view.setInt16(44+2*index,Math.max(-1,Math.min(1,value))*32767,true));return new Blob([bytes],{type:'audio/wav'});
}
el('recorder').onclick=async()=>{
  if(recorder?.state==='recording'){recorder.stop();return;}
  lock(true); try {
    stream=await navigator.mediaDevices.getUserMedia({audio:true}); recorder=new MediaRecorder(stream); const parts=[];
    recorder.ondataavailable=event=>parts.push(event.data);
    recorder.onstop=async()=>{clearTimeout(timer);stream.getTracks().forEach(track=>track.stop()); lock(true);el('recorder').textContent='开始录音';
      try{wav=await toWave(new Blob(parts,{type:recorder.mimeType}));playback=URL.createObjectURL(wav);el('playback').src=playback;el('review').hidden=false;notice('正在转写…');
        const [cloud,local]=await Promise.allSettled([api('transcribe',wav,'audio/wav'),api('offline-transcribe',wav,'audio/wav')]);
        const useCloud=cloud.status==='fulfilled' && cloud.value.text?.trim();
        if(!useCloud && local.status==='rejected')throw Error('转写暂不可用');
        const result=useCloud?cloud.value:local.value,status=useCloud?'云端转写':'本站备用转写';
        const normalize=text=>text.toLowerCase().replace(/[^a-z' ]+/g,' ').trim().replace(/\s+/g,' ');
        if(useCloud && local.status==='fulfilled' && normalize(result.text)===normalize(local.value.text))result.alternatives=local.value.alternatives;
        el('confirmed').value=el('reply').value=result.text;notice(status+(result.text?'，请核对原话。':'，未听清，可手动输入。'));
        for(const entry of result.alternatives||[]){const group=document.createElement('div');group.append('你想说的是：');for(const option of entry.choices){group.append(makeButton(option,()=>{const pieces=el('confirmed').value.split(/\s+/);pieces[entry.index]=option;el('confirmed').value=el('reply').value=pieces.join(' ');group.remove();}));}el('words').append(group);}
      }
      catch(error){notice(error.message+'；可手动填入本轮英文，再选择单词对比。');}finally{lock(false);}
    };
    resetReview();el('reply').value='';recorder.start();el('recorder').disabled=false;el('recorder').textContent='结束录音';notice('正在录音，最长 20 秒。');timer=setTimeout(()=>{if(recorder.state==='recording')recorder.stop();},19000);
  }catch{stream?.getTracks().forEach(track=>track.stop());lock(false);notice('无法使用麦克风，请检查浏览器权限，或输入英文。');}
};
el('choose').onclick=()=>{
  const text=el('confirmed').value.trim(), words=text.toLowerCase().match(/[a-z]+(?:'[a-z]+)?/g)||[]; if(!words.length||words.length>60)return notice('请输入本轮原话，限 60 个英文单词。');
  el('reply').value=text; el('feedback').textContent=''; el('words').replaceChildren(...words.map((word,index)=>makeButton(word,async()=>{
    if(working||!wav)return;lock(true); el('feedback').textContent='正在对齐原声…';
    try{const bytes=new Uint8Array(await wav.arrayBuffer());let raw='';for(let offset=0;offset<bytes.length;offset+=8192)raw+=String.fromCharCode(...bytes.subarray(offset,offset+8192));
      const result=await api('phones',JSON.stringify({wav:btoa(raw),text,index}));el('feedback').textContent=result.message+(result.expected?'\n参考音素：'+result.expected+'　原声估计：'+result.observed:'');el('feedback').append(document.createElement('br'),makeButton('听 '+word,()=>speak(word)));
      if(result.status==='comparison'){el('feedback').append(makeButton('回听这个词',()=>{const audio=new Audio(playback);audio.currentTime=Math.max(0,result.start-.04);audio.ontimeupdate=()=>{if(audio.currentTime>=result.end+.04)audio.pause();};audio.play().catch(()=>notice('无法播放片段'));}));}
    }catch(error){el('feedback').textContent=error.message;}finally{lock(false);}
  })));
};
el('confirmed').oninput=()=>{el('reply').value=el('confirmed').value;el('words').replaceChildren();el('feedback').textContent='';};
begin();
