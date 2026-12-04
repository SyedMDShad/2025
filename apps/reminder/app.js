const KEY='reminder';let db=Store.load(KEY,{items:[],log:[]});
const TYPES={internet:'ইন্টারনেট',electric:'বিদ্যুৎ',gas:'গ্যাস',water:'পানি',filter:'ফিল্টার',medicine:'ওষুধ',other:'অন্যান্য'};
const UNITS={once:'একবার',day:'দিন পরপর',month:'মাস পরপর'};
const save=()=>{Store.save(KEY,db);sync()};
const fmt=t=>new Date(t).toLocaleString('bn-BD',{day:'numeric',month:'short',year:'numeric',hour:'numeric',minute:'2-digit'});
const speakText=i=>`${TYPES[i.type]}। ${i.name}। সময় হয়েছে।`;
function advance(t,i){const d=new Date(t);if(i.unit==='day')d.setDate(d.getDate()+ +i.every);else{const day=i.day||d.getDate();d.setDate(1);d.setMonth(d.getMonth()+ +i.every);d.setDate(Math.min(day,new Date(d.getFullYear(),d.getMonth()+1,0).getDate()))}return d.getTime()}
function sync(){
  if(!Native||!Native.setAlarms)return;
  Native.setAlarms(JSON.stringify(db.items.map(i=>({id:i.id,title:TYPES[i.type]+': '+i.name,text:i.note||'সময় হয়েছে',at:i.next,speak:i.voice?speakText(i):''}))));
}
function speak(t){if(Native&&Native.speak)return Native.speak(t);if(!window.speechSynthesis)return;const u=new SpeechSynthesisUtterance(t);u.lang='bn-BD';speechSynthesis.speak(u)}
let editing=null;
const local=t=>new Date(t-new Date(t).getTimezoneOffset()*6e4).toISOString().slice(0,16);
function render(tab){
  const m=$('#m');
  if(tab==='list'){
    const now=Date.now();const items=[...db.items].sort((a,b)=>a.next-b.next);
    m.innerHTML=(items.length?'':'<div class="card">এখনো কোনো রিমাইন্ডার নেই। "নতুন" ট্যাবে যোগ করুন।</div>')+items.map(i=>{
      const days=Math.ceil((i.next-now)/864e5);
      return `<div class="card"><b>${esc(TYPES[i.type])}: ${esc(i.name)}</b> ${i.voice?'🔊':''}<div class="${i.next<now?'bad':'mut'}">${fmt(i.next)} · ${i.next<now?'সময় পেরিয়ে গেছে':bn(days)+' দিনের মধ্যে'}</div>${i.note?`<div class="mut">${esc(i.note)}</div>`:''}${i.amount?`<div>টাকা: ${bn(i.amount)}</div>`:''}
      <div class="row"><button class="pri" onclick="done('${i.id}')">হয়ে গেছে</button><button onclick="edit('${i.id}')">বদলান</button><button class="bad" onclick="del('${i.id}')">মুছুন</button></div></div>`}).join('');
  }
  if(tab==='add'){
    const i=db.items.find(x=>x.id===editing)||{type:'internet',name:'',unit:'month',every:1,next:Date.now()+864e5,amount:'',note:'',voice:false};
    m.innerHTML=`<div class="card"><label>ধরন</label><select id="type">${Object.entries(TYPES).map(([k,v])=>`<option value="${k}" ${k===i.type?'selected':''}>${v}</option>`).join('')}</select>
    <label>নাম</label><input id="name" value="${esc(i.name)}" placeholder="যেমন: ফিল্টার বদলানো">
    <label>পরবর্তী তারিখ ও সময়</label><input id="next" type="datetime-local" value="${local(i.next)}">
    <label>কতদিন পরপর</label><div class="row"><input class="grow" id="every" type="number" min="1" value="${i.every}"><select class="grow" id="unit">${Object.entries(UNITS).map(([k,v])=>`<option value="${k}" ${k===i.unit?'selected':''}>${v}</option>`).join('')}</select></div>
    <label>টাকার পরিমাণ (ঐচ্ছিক)</label><input id="amount" type="number" value="${esc(i.amount)}">
    <label>নোট</label><input id="note" value="${esc(i.note)}">
    <label><input type="checkbox" id="voice" ${i.voice?'checked':''}> বাংলায় বলে শোনাবে</label>
    <div class="row"><button class="pri" onclick="add()">সেভ</button><button onclick="speak('এটি একটি পরীক্ষামূলক রিমাইন্ডার')">কণ্ঠ পরীক্ষা</button></div></div>`;
  }
  if(tab==='log'){
    const total=db.log.filter(l=>l.date.slice(0,7)===today().slice(0,7)).reduce((s,l)=>s+ +(l.amount||0),0);
    m.innerHTML=`<div class="card">এ মাসের খরচ<div class="big">${bn(total)} টাকা</div></div><div class="card"><table><tr><th>তারিখ</th><th>কাজ</th><th>টাকা</th></tr>${db.log.slice().reverse().map(l=>`<tr><td>${l.date}</td><td>${esc(l.name)}</td><td>${l.amount?bn(l.amount):''}</td></tr>`).join('')}</table></div>`;
  }
  if(tab==='set')m.innerHTML=backupCard(KEY,()=>db,d=>{db=Object.assign({items:[],log:[]},d);save();show('list')})+`<div class="card mut">${Native?'নোটিফিকেশনের অনুমতি দিন এবং ব্যাটারি সেভার থেকে অ্যাপটি বাদ রাখুন, নইলে রিমাইন্ডার দেরি হতে পারে।':'ওয়েব সংস্করণে পেজ খোলা থাকলেই শুধু অ্যালার্ট আসবে। পেজ বন্ধ থাকলেও পেতে Android অ্যাপ ব্যবহার করুন।'}</div>`;
}
window.add=()=>{
  const v=id=>$('#'+id).value.trim();const next=new Date(v('next')).getTime();
  if(!v('name')||!next)return alert('নাম ও তারিখ দিন');
  const old=db.items.find(x=>x.id===editing);const same=old&&local(old.next)===v('next');
  const i={id:editing||uid(),type:v('type'),name:v('name'),next,day:same&&old.day?old.day:new Date(next).getDate(),unit:v('unit'),every:Math.max(1,+v('every')||1),amount:v('amount'),note:v('note'),voice:$('#voice').checked};
  db.items=db.items.filter(x=>x.id!==i.id).concat(i);editing=null;save();show('list');
};
window.done=id=>{const i=db.items.find(x=>x.id===id);db.log.push({date:today(),name:TYPES[i.type]+': '+i.name,amount:i.amount});
  if(i.unit==='once')db.items=db.items.filter(x=>x.id!==id);else{do{i.next=advance(i.next,i)}while(i.next<=Date.now())}save();show()};
window.edit=id=>{editing=id;show('add')};
window.del=id=>{if(confirm('মুছে ফেলবেন?')){db.items=db.items.filter(x=>x.id!==id);save();show()}};
window.speak=speak;
const show=tabs([['list','তালিকা'],['add','নতুন'],['log','ইতিহাস'],['set','ব্যাকআপ']],k=>{if(k!=='add')editing=null;render(k)});
sync();
if(!Native){const rung={};setInterval(()=>db.items.forEach(i=>{if(i.next<=Date.now()&&Date.now()-i.next<6e4&&!rung[i.id+i.next]){rung[i.id+i.next]=1;if(i.voice)speak(speakText(i));alert(TYPES[i.type]+': '+i.name)}}),20000)}
