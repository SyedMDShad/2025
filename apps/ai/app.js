const KEY='ai';let db=Store.load(KEY,{url:location.protocol.startsWith('http')&&!location.host.endsWith('github.io')?location.origin:'',token:'',provider:'ollama',model:{},mode:'chat',chat:[],search:false});
let providers=[],models=[],pending=false;
const m=$('#m');const save=()=>Store.save(KEY,{...db,chat:db.chat.slice(-60)});
const MODES={
 chat:['সাধারণ প্রশ্নোত্তর','You are a helpful personal assistant. Reply in Bengali script unless the user asks for another language. Never use romanized Bengali. Say so when you are not sure.'],
 reel:['ইংরেজি রিলস স্ক্রিপ্ট','Write a short vertical-video script in plain spoken English for a 1 to 2 minute reel: a strong hook, short sentences, on-screen text suggestions, a caption and hashtags. Do not invent facts or quotes.'],
 research:['রিসার্চ','Research the topic. For every fact give the number, year, area or group, source name and URL, using only the web results provided. Mark anything older than 2022 as [OLD]. Mark facts you could not verify from the results as [NOT OPENED]. Never invent a number, quote or link. Do not write a script.'],
 doc:['ডকুমেন্টারি স্ক্রিপ্ট','Write a YouTube documentary script of 2800-3000 spoken words using ONLY facts from the research the user pasted. Plain spoken English, second person, short sentences, numbers written as words, 12-14 parts with "## Part N | name" headings, strong hook, a teased point paid off at the end, then a list of every number or quote with its source URL.']
};
const IDENTITY="Your name is Syed's Personal AI, the personal assistant of Syed MD Shad. If asked which model or company is behind you, answer honestly that you run on a model chosen in the settings. ";
const FREE={gemini:['Google Gemini','aistudio.google.com/apikey'],groq:['Groq','console.groq.com/keys'],openrouter:['OpenRouter (ফ্রি মডেল)','openrouter.ai/settings/keys']};
const LOCAL=['127.0.0.1','localhost'].includes(location.hostname);
function freeCard(){
  if(!LOCAL)return `<div class="card mut">ফ্রি অনলাইন AI (Gemini, Groq, OpenRouter) যোগ করতে Mac-এর Syed AI অ্যাপে সেটিংস খুলুন।</div>`;
  return `<div class="card"><b>ফ্রি অনলাইন AI যোগ করুন</b><p class="mut">নিচের সাইটে নিজের অ্যাকাউন্টে ফ্রি key বানিয়ে এখানে পেস্ট করুন। key শুধু এই Mac-এ থাকে। ফ্রি সীমা আছে, আর ফ্রি সেবা আপনার লেখা ব্যবহার করতে পারে, তাই গোপন তথ্য দেবেন না।</p>${Object.values(FREE).map(([n,u])=>`<div>${n}: <a href="https://${u}" target="_blank">${u}</a></div>`).join('')}<select id="kp">${Object.entries(FREE).map(([k,v])=>`<option value="${k}">${v[0]}</option>`).join('')}</select><input id="kv" type="password" placeholder="API key পেস্ট করুন" autocomplete="off"><div class="row"><button class="pri" onclick="saveKey()">key সেভ করুন</button></div></div>`;
}
window.saveKey=async()=>{const p=$('#kp').value,key=$('#kv').value.trim();if(!key&&!confirm('খালি রাখলে এই AI বাদ যাবে। ঠিক আছে?'))return;
  try{await api('/api/key',{provider:p,key});providers=(await api('/api/providers')).providers;db.provider=key?p:'ollama';models=[];save();render('set');alert(key?'সেভ হয়েছে। এখন চ্যাটে এই AI ব্যবহার হবে।':'বাদ দেওয়া হয়েছে।')}catch(e){alert('সেভ হয়নি: '+e.message)}};
async function api(p,body){const r=await fetch(db.url.replace(/\/+$/,'')+p,{method:body?'POST':'GET',headers:{'X-Token':db.token},body:body?JSON.stringify(body):undefined});const j=await r.json().catch(()=>({}));if(!r.ok)throw new Error(j.error||'ত্রুটি '+r.status);return j}
function bubbles(){return db.chat.map((c,i)=>`<div class="card" style="white-space:pre-wrap;word-break:break-word;${c.role==='user'?'border-color:var(--pri)':''}"><div class="mut">${c.role==='user'?'আপনি':'AI'}</div>${esc(c.content)}${c.role==='assistant'?`<div class="row"><button onclick="copyMsg(${i})">কপি</button><button onclick="saveMsg(${i})">.md নামান</button></div>`:''}</div>`).join('')+(pending?'<div class="card mut">ভাবছি…</div>':'')}
const paint=()=>{const c=$('#chat');if(c){c.innerHTML=bubbles();scrollTo(0,document.body.scrollHeight)}};
window.copyMsg=i=>navigator.clipboard?navigator.clipboard.writeText(db.chat[i].content):alert('কপি করা যায়নি');
window.saveMsg=i=>saveFile('ai-'+today()+'.md',db.chat[i].content,'text/markdown');
window.send=async()=>{const t=$('#q').value.trim();if(!t||pending)return;if(!db.url)return show('set');
  db.chat.push({role:'user',content:t});$('#q').value='';pending=true;paint();
  try{const r=await api('/api/chat',{provider:db.provider,model:db.model[db.provider]||'',search:db.search||db.mode==='research',research:db.mode==='research',messages:[{role:'system',content:IDENTITY+MODES[db.mode][1]},...db.chat.slice(-12).map(({role,content})=>({role,content}))]});
    db.chat.push({role:'assistant',content:r.text+(r.warning?'\n\n⚠ '+r.warning:'')})}
  catch(e){db.chat.pop();alert('উত্তর পাওয়া যায়নি: '+e.message);const q=$('#q');if(q)q.value=t}
  pending=false;save();paint()};
window.setv=(k,v)=>{if(k==='model')db.model[db.provider]=v;else db[k]=v;save();if(k==='provider'){models=[];render('set')}};
window.clearChat=()=>{if(confirm('চ্যাট মুছবেন?')){db.chat=[];save();paint()}};
window.connect=async()=>{db.url=$('#url').value.trim();db.token=$('#token').value.trim();save();try{providers=(await api('/api/providers')).providers;render('set')}catch(e){alert('সংযোগ হয়নি: '+e.message)}};
window.loadModels=async()=>{try{models=(await api('/api/models?provider='+db.provider)).models;render('set')}catch(e){alert(e.message)}};
// Simple photo editor (runs on this device)
let img=null,edit={rot:0,bright:100,contrast:100,ratio:'',width:1080,text:''};
window.loadImg=f=>{if(!f)return;const i=new Image();i.onload=()=>{img=i;draw()};i.src=URL.createObjectURL(f)};
window.ed=(k,v)=>{edit[k]=v;draw()};
function draw(){if(!img)return;const c=$('#cv'),r=edit.rot%180!==0;const sw=r?img.height:img.width,sh=r?img.width:img.height;
  let cw=sw,ch=sh;if(edit.ratio){const [a,b]=edit.ratio.split(':').map(Number);if(sw/sh>a/b)cw=sh*a/b;else ch=sw*b/a}
  const k=Math.min(1,(+edit.width||1080)/cw);c.width=Math.max(1,Math.round(cw*k));c.height=Math.max(1,Math.round(ch*k));const x=c.getContext('2d');
  x.save();x.filter=`brightness(${edit.bright}%) contrast(${edit.contrast}%)`;x.translate(c.width/2,c.height/2);x.scale(k,k);x.rotate(edit.rot*Math.PI/180);x.drawImage(img,-img.width/2,-img.height/2);x.restore();
  if(edit.text){const fs=Math.round(c.width/16);x.font=`bold ${fs}px system-ui`;x.textAlign='center';x.lineWidth=fs/6;x.strokeStyle='#000';x.fillStyle='#fff';x.strokeText(edit.text,c.width/2,c.height-fs,c.width*.95);x.fillText(edit.text,c.width/2,c.height-fs,c.width*.95)}}
window.saveImg=()=>{if(!img)return;const d=$('#cv').toDataURL('image/jpeg',.92);if(Native&&Native.saveBase64)return Native.saveBase64('edit-'+Date.now()+'.jpg',d.split(',')[1],'image/jpeg');const a=document.createElement('a');a.href=d;a.download='edit.jpg';a.click()};
function render(tab){
  if(tab==='chat'){m.innerHTML=`<div class="card"><select onchange="setv('mode',this.value)">${Object.entries(MODES).map(([k,v])=>`<option value="${k}" ${k===db.mode?'selected':''}>${v[0]}</option>`).join('')}</select><label><input type="checkbox" ${db.search?'checked':''} onchange="setv('search',this.checked)"> ওয়েব সার্চ ব্যবহার করুন</label><div class="mut">AI: ${esc(db.provider)} ${esc(db.model[db.provider]||'')}</div></div><div id="chat"></div><div class="card"><textarea id="q" rows="3" placeholder="এখানে লিখুন…"></textarea><div class="row"><button class="pri" onclick="send()">পাঠান</button><button onclick="clearChat()">নতুন চ্যাট</button></div><p class="mut">AI ভুল করতে পারে। গুরুত্বপূর্ণ তথ্য যাচাই করুন। বাইরের AI বেছে নিলে লেখা তাদের কাছে যায়।</p></div>`;paint()}
  if(tab==='photo'){m.innerHTML=`<div class="card"><input type="file" accept="image/*" onchange="loadImg(this.files[0])"><label>অনুপাত (মাঝখান থেকে ক্রপ)</label><select onchange="ed('ratio',this.value)">${['','1:1','4:5','9:16','16:9'].map(r=>`<option value="${r}" ${r===edit.ratio?'selected':''}>${r||'আসল'}</option>`).join('')}</select><label>প্রস্থ (পিক্সেল)</label><input type="number" value="${edit.width}" onchange="ed('width',this.value)"><label>উজ্জ্বলতা</label><input type="range" min="50" max="150" value="${edit.bright}" oninput="ed('bright',this.value)"><label>কনট্রাস্ট</label><input type="range" min="50" max="150" value="${edit.contrast}" oninput="ed('contrast',this.value)"><label>ছবির নিচে লেখা</label><input value="${esc(edit.text)}" oninput="ed('text',this.value)"><div class="row"><button onclick="ed('rot',(edit.rot+90)%360)">ঘোরান</button><button class="pri" onclick="saveImg()">সেভ</button></div></div><div class="card"><canvas id="cv" style="max-width:100%"></canvas></div>`;draw()}
  if(tab==='set')m.innerHTML=`<div class="card"><label>AI সার্ভারের ঠিকানা</label><input id="url" placeholder="http://192.168.0.10:8766" value="${esc(db.url)}"><label>টোকেন</label><input id="token" type="password" value="${esc(db.token)}"><div class="row"><button class="pri" onclick="connect()">সংযোগ করুন</button></div></div><div class="card"><label>কোন AI</label><select onchange="setv('provider',this.value)">${(providers.length?providers:[db.provider]).map(p=>`<option ${p===db.provider?'selected':''}>${esc(p)}</option>`).join('')}</select><label>মডেলের নাম (খালি রাখলে সার্ভারের ডিফল্ট)</label><input list="ml" value="${esc(db.model[db.provider]||'')}" onchange="setv('model',this.value)"><datalist id="ml">${models.map(x=>`<option>${esc(x)}</option>`).join('')}</datalist><div class="row"><button onclick="loadModels()">মডেল তালিকা আনুন</button></div><p class="mut">API key ফোনে রাখা হয় না; Mac বা PC-র সার্ভারে থাকে।</p></div>`+freeCard();
}
const show=tabs([['chat','চ্যাট'],['photo','ছবি এডিট'],['set','সেটিংস']],render);
if(db.url&&db.token)api('/api/providers').then(j=>providers=j.providers).catch(()=>{});
