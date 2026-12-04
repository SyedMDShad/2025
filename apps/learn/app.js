const KEY='learn';const blank=()=>({reads:[],goal:2,box:{},words:[],lessons:{}});
let db=Store.load(KEY,blank());const save=()=>Store.save(KEY,db);
const KINDS=['কুরআন (পৃষ্ঠা)','হাদিস (সংখ্যা)'];
const WORDS=`كِتَابٌ|কিতাব|বই
قَلَمٌ|কলম|কলম
بَيْتٌ|বাইত|ঘর
مَسْجِدٌ|মাসজিদ|মসজিদ
مَدْرَسَةٌ|মাদরাসা|বিদ্যালয়
مَاءٌ|মা|পানি
خُبْزٌ|খুবয|রুটি
أَبٌ|আব|বাবা
أُمٌّ|উম্ম|মা
أَخٌ|আখ|ভাই
أُخْتٌ|উখত|বোন
وَلَدٌ|ওয়ালাদ|ছেলে
بِنْتٌ|বিনত|মেয়ে
بَابٌ|বাব|দরজা
نَافِذَةٌ|নাফিযাহ|জানালা
كُرْسِيٌّ|কুরসি|চেয়ার
شَمْسٌ|শামস|সূর্য
قَمَرٌ|কামার|চাঁদ
سَمَاءٌ|সামা|আকাশ
أَرْضٌ|আরদ|পৃথিবী, মাটি
يَوْمٌ|ইয়াওম|দিন
لَيْلٌ|লাইল|রাত
شَجَرَةٌ|শাজারাহ|গাছ
طَالِبٌ|তালিব|ছাত্র
مُعَلِّمٌ|মুআল্লিম|শিক্ষক
عِلْمٌ|ইলম|জ্ঞান
صَلَاةٌ|সালাহ|নামাজ
صَوْمٌ|সাওম|রোজা
قَلْبٌ|কালব|অন্তর
يَدٌ|ইয়াদ|হাত`.split('\n').map(l=>l.split('|'));
const LESSONS=[
['Greetings','Good morning. How are you?','সুপ্রভাত। কেমন আছেন?'],['Introduce yourself','My name is Rahim. I am a student.','আমার নাম রহিম। আমি একজন ছাত্র।'],
['Family','I have two brothers and one sister.','আমার দুই ভাই ও এক বোন আছে।'],['Daily routine','I get up early every day.','আমি প্রতিদিন ভোরে উঠি।'],
['Asking time','What time is it now?','এখন কয়টা বাজে?'],['Asking the way','Where is the bus station?','বাস স্টেশন কোথায়?'],
['Shopping','How much does this cost?','এটার দাম কত?'],['Present continuous','I am reading a book.','আমি একটি বই পড়ছি।'],
['Past tense','I went to the market yesterday.','আমি গতকাল বাজারে গিয়েছিলাম।'],['Future','I will call you tomorrow.','আমি আগামীকাল আপনাকে ফোন করব।'],
['Polite request','Could you help me, please?','দয়া করে আমাকে একটু সাহায্য করবেন?'],['Ability','I can speak a little English.','আমি অল্প ইংরেজি বলতে পারি।'],
['Weather','It is raining today.','আজ বৃষ্টি হচ্ছে।'],['Health','I have a headache.','আমার মাথা ব্যথা করছে।'],
['Food','I would like a cup of tea.','আমি এক কাপ চা চাই।'],['Apology','I am sorry for being late.','দেরি হওয়ার জন্য আমি দুঃখিত।'],
['Opinion','I think this is a good idea.','আমার মনে হয় এটা ভালো ধারণা।'],['Experience','Have you ever visited Dhaka?','আপনি কি কখনো ঢাকা গিয়েছেন?'],
['Obligation','I have to finish this work today.','আমাকে আজ এই কাজটি শেষ করতে হবে।'],['Phone','May I speak to your father?','আমি কি আপনার বাবার সাথে কথা বলতে পারি?'],
['Thanks','Thank you for your help.','সাহায্যের জন্য ধন্যবাদ।']];
const allWords=()=>WORDS.concat(db.words);
const sum=(d,k)=>db.reads.filter(r=>r.date===d&&r.kind===k).reduce((a,r)=>a+r.n,0);
const day=off=>{const d=new Date();d.setDate(d.getDate()-off);return new Date(d-d.getTimezoneOffset()*6e4).toISOString().slice(0,10)};
function streak(){const has=new Set(db.reads.map(r=>r.date));let n=0,i=has.has(day(0))?0:1;while(has.has(day(i))){n++;i++}return n}
let card=null,shown=false;
function pick(){const w=allWords();const min=Math.min(...w.map(x=>db.box[x[0]]||0));const pool=w.filter(x=>(db.box[x[0]]||0)===min&&x!==card);card=(pool.length?pool:w)[Math.floor(Math.random()*(pool.length||w.length))];shown=false}
function speak(t,lang){if(Native&&Native.speakLang)return Native.speakLang(t,lang);if(window.speechSynthesis){const u=new SpeechSynthesisUtterance(t);u.lang=lang;speechSynthesis.speak(u)}}
window.say=()=>speak(card[0],'ar');window.sayEn=i=>speak(LESSONS[i][1],'en');
window.addRead=()=>{const n=+$('#n').value;if(!(n>0))return alert('সংখ্যা দিন');db.reads.push({id:uid(),date:today(),kind:$('#k').value,n,note:$('#note').value.trim()});save();show()};
window.delRead=id=>{db.reads=db.reads.filter(r=>r.id!==id);save();show()};
window.setGoal=v=>{db.goal=Math.max(1,+v||1);save()};
window.flip=()=>{shown=true;show()};
window.grade=ok=>{db.box[card[0]]=ok?(db.box[card[0]]||0)+1:0;save();pick();show()};
window.addWord=()=>{const a=$('#wa').value.trim(),b=$('#wb').value.trim();if(!a||!b)return alert('আরবি ও অর্থ দিন');db.words.push([a,'',b]);save();show()};
window.lesson=i=>{db.lessons[i]=!db.lessons[i];save();show()};
window.hide=i=>{const e=$('#bn'+i);e.hidden=!e.hidden};
function render(tab){const m=$('#m');
  if(tab==='read')m.innerHTML=`<div class="card">টানা পড়ছেন<div class="big">${bn(streak())} দিন</div>আজ কুরআন: ${bn(sum(today(),KINDS[0]))} / ${bn(db.goal)} পৃষ্ঠা · হাদিস: ${bn(sum(today(),KINDS[1]))}</div><div class="card"><select id="k">${KINDS.map(k=>`<option>${k}</option>`).join('')}</select><label>কতটুকু</label><input id="n" type="number" min="1" value="1"><label>নোট (সূরা, আয়াত, কিতাব)</label><input id="note"><div class="row"><button class="pri" onclick="addRead()">যোগ করুন</button></div><label>দৈনিক কুরআন লক্ষ্য (পৃষ্ঠা)</label><input type="number" min="1" value="${db.goal}" onchange="setGoal(this.value)"></div><div class="card"><table>${db.reads.slice(-30).reverse().map(r=>`<tr><td>${r.date}</td><td>${r.kind}: ${bn(r.n)} ${esc(r.note)}</td><td><button class="bad" onclick="delRead('${r.id}')">✕</button></td></tr>`).join('')}</table></div>`;
  if(tab==='arabic'){if(!card)pick();const w=allWords();m.innerHTML=`<div class="card" style="text-align:center"><div dir="rtl" lang="ar" style="font-size:56px">${esc(card[0])}</div>${shown?`<div class="big">${esc(card[2])}</div><div class="mut">${esc(card[1])}</div><div class="row" style="justify-content:center"><button class="pri" onclick="grade(1)">পারি</button><button onclick="grade(0)">আবার দেখাও</button></div>`:'<div class="row" style="justify-content:center"><button class="pri" onclick="flip()">অর্থ দেখাও</button></div>'}<div class="row" style="justify-content:center"><button onclick="say()">🔊 শুনুন</button></div></div><div class="card">শেখা হয়েছে ${bn(w.filter(x=>(db.box[x[0]]||0)>0).length)} / ${bn(w.length)}</div><div class="card"><b>নিজের শব্দ যোগ করুন</b><label>আরবি</label><input id="wa" dir="rtl"><label>বাংলা অর্থ</label><input id="wb"><div class="row"><button onclick="addWord()">যোগ</button></div></div>`}
  if(tab==='english')m.innerHTML=`<div class="card">শেষ করেছেন ${bn(Object.values(db.lessons).filter(Boolean).length)} / ${bn(LESSONS.length)}</div>`+LESSONS.map((l,i)=>`<div class="card"><b>${i+1}. ${l[0]}</b> ${db.lessons[i]?'✅':''}<div class="big" style="font-size:19px">${l[1]}</div><div id="bn${i}" hidden>${l[2]}</div><div class="row"><button onclick="sayEn(${i})">🔊</button><button onclick="hide(${i})">অর্থ</button><button onclick="lesson(${i})">${db.lessons[i]?'আবার পড়ব':'শিখেছি'}</button></div></div>`).join('');
  if(tab==='b')m.innerHTML=backupCard(KEY,()=>db,d=>{db=Object.assign(blank(),d);save();card=null;show('read')});
}
const show=tabs([['read','পড়ার খাতা'],['arabic','আরবি শব্দ'],['english','ইংরেজি'],['b','ব্যাকআপ']],render);
