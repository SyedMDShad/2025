// নামাজ শিক্ষা ও ইমামতি — পূর্ণাঙ্গ অফলাইন অ্যাপ
const S=Store.load('namaz',{ar:30,bn:17,u:true,tr:true,theme:'auto',city:'ঢাকা',lat:23.8103,lng:90.4125,notify:false,marks:[],ayah:[],last:null,check:{},tasbih:{i:0,n:0,total:0,goal:33}});
const save=()=>Store.save('namaz',S);
const bnNum=n=>String(n).replace(/\d/g,d=>'০১২৩৪৫৬৭৮৯'[d]);
const arNum=n=>String(n).replace(/\d/g,d=>'٠١٢٣٤٥٦٧٨٩'[d]);
const M=$('#m');
function applyStyle(){
  const r=document.documentElement.style;r.setProperty('--arfs',S.ar+'px');r.setProperty('--bnfs',S.bn+'px');
  document.documentElement.dataset.theme=S.theme;
}
applyStyle();

// ---------- কনটেন্ট রেন্ডার ----------
const fmt=s=>esc(s).replace(/\*\*(.+?)\*\*/g,'<b>$1</b>');
const canSpeak=!!(Native&&Native.speakLang);
function speakBtn(t){return canSpeak?`<button class="mini" data-say="${esc(t)}" title="শুনুন">🔊</button>`:''}
function duaBlock(b){
  return `<div class="dua">${b.ar?`<div class="ar">${esc(b.ar)} ${speakBtn(b.ar)}</div>`:''}${b.u&&S.u?`<div class="u">উচ্চারণ: ${esc(b.u)}</div>`:''}${b.m&&S.tr?`<div class="mn">অর্থ: ${esc(b.m)}</div>`:''}${b.ref?`<div class="ref">সূত্র: ${esc(b.ref)}</div>`:''}</div>`;
}
function parseRef(r){const [s,a]=r.split(':');const [x,y]=(a||'').split('-');return {s:+s,a:+x||1,b:+(y||x)||QURAN[+s-1][4].length}}
function ayahU(s,a){if(SURA_U[s])return SURA_U[s][a-1];return AYAT_U[s+':'+a]}
function quranBlock(r,withU){
  const {s,a,b}=parseRef(r),su=QURAN[s-1];let h='';
  for(let i=a;i<=b;i++){const v=su[4][i-1];if(!v)continue;const u=ayahU(s,i);
    h+=`<div class="ar">${esc(v[0])} <span class="an">﴿${arNum(i)}﴾</span></div>${u&&S.u&&withU!==0?`<div class="u">উচ্চারণ: ${esc(u)}</div>`:''}${S.tr?`<div class="mn">${bnNum(i)}. ${esc(v[1])}</div>`:''}`}
  const txt=su[4].slice(a-1,b).map(v=>v[0]).join(' ');
  return `<div class="dua qb">${h}<div class="ref"><a href="#/sura/${s}/${a}">সূরা ${esc(SNAME[s-1])} (${bnNum(s)}), আয়াত ${bnNum(a)}${b>a?'–'+bnNum(b):''}</a> ${speakBtn(txt)}</div></div>`;
}
function blocks(list){
  return list.map(b=>{
    if(typeof b==='string')return `<p>${fmt(b)}</p>`;
    if(b.h)return `<h3>${esc(b.h)}</h3>`;
    if(b.q)return quranBlock(b.q,b.u);
    if(b.ar||b.u)return duaBlock(b);
    if(b.ul)return `<ul>${b.ul.map(x=>`<li>${fmt(x)}</li>`).join('')}</ul>`;
    if(b.ol)return `<ol>${b.ol.map(x=>`<li>${fmt(x)}</li>`).join('')}</ol>`;
    if(b.note)return `<div class="note">${fmt(b.note)}</div>`;
    if(b.tb)return `<div class="tw"><table><tr>${b.tb[0].map(c=>`<th>${fmt(c)}</th>`).join('')}</tr>${b.tb.slice(1).map(r=>`<tr>${r.map(c=>`<td>${/[؀-ۿ]{2}/.test(c)&&!/[ঀ-৿]/.test(c)?`<span class="ari">${esc(c)}</span>`:fmt(c)}</td>`).join('')}</tr>`).join('')}</table></div>`;
    return '';
  }).join('');
}

// ---------- খুতবা ও বয়ান তৈরি ----------
const SNAME=['আল-ফাতিহা','আল-বাকারা','আলে ইমরান','আন-নিসা','আল-মায়িদা','আল-আন‘আম','আল-আ‘রাফ','আল-আনফাল','আত-তাওবা','ইউনুস','হুদ','ইউসুফ','আর-রা‘দ','ইবরাহীম','আল-হিজর','আন-নাহল','বনী ইসরাঈল (আল-ইসরা)','আল-কাহফ','মারইয়াম','ত্বহা','আল-আম্বিয়া','আল-হাজ্জ','আল-মু’মিনূন','আন-নূর','আল-ফুরকান','আশ-শু‘আরা','আন-নামল','আল-কাসাস','আল-আনকাবূত','আর-রূম','লুকমান','আস-সাজদা','আল-আহযাব','সাবা','ফাতির','ইয়াসীন','আস-সাফফাত','সোয়াদ','আয-যুমার','আল-মু’মিন (গাফির)','হা-মীম সাজদা (ফুসসিলাত)','আশ-শূরা','আয-যুখরুফ','আদ-দুখান','আল-জাসিয়া','আল-আহকাফ','মুহাম্মাদ','আল-ফাতহ','আল-হুজুরাত','কাফ','আয-যারিয়াত','আত-তূর','আন-নাজম','আল-কামার','আর-রহমান','আল-ওয়াকি‘আ','আল-হাদীদ','আল-মুজাদালা','আল-হাশর','আল-মুমতাহিনা','আস-সফ','আল-জুমু‘আ','আল-মুনাফিকূন','আত-তাগাবুন','আত-তালাক','আত-তাহরীম','আল-মুলক','আল-কালাম','আল-হাক্কাহ','আল-মা‘আরিজ','নূহ','আল-জিন','আল-মুযযাম্মিল','আল-মুদ্দাসসির','আল-কিয়ামাহ','আদ-দাহর (আল-ইনসান)','আল-মুরসালাত','আন-নাবা','আন-নাযি‘আত','‘আবাসা','আত-তাকভীর','আল-ইনফিতার','আল-মুতাফফিফীন','আল-ইনশিকাক','আল-বুরূজ','আত-তারিক','আল-আ‘লা','আল-গাশিয়াহ','আল-ফাজর','আল-বালাদ','আশ-শামস','আল-লাইল','আদ-দুহা','আলাম নাশরাহ (আশ-শারহ)','আত-তীন','আল-‘আলাক','আল-কদর','আল-বাইয়্যিনাহ','আয-যিলযাল','আল-‘আদিয়াত','আল-কারি‘আহ','আত-তাকাসুর','আল-‘আসর','আল-হুমাযাহ','আল-ফীল','কুরাইশ','আল-মা‘ঊন','আল-কাওসার','আল-কাফিরূন','আন-নাসর','আল-লাহাব','আল-ইখলাস','আল-ফালাক','আন-নাস'];
const SECOND=[K.open2,{q:"33:56"},K.durud,K.khulafa,K.duaUmmah,{q:"2:201"},K.ibadallah,{q:"16:90"},K.end2];
const KHUTBA=[
{id:"k-guide",t:"খুতবা ব্যবহারের নির্দেশনা",b:["প্রতি জুমায় দুটি খুতবা: **প্রথম খুতবা** (উপদেশমূলক — যেকোনো একটি বেছে নিন) এবং **দ্বিতীয় খুতবা** (প্রায় সবসময় একই)। প্রথম খুতবার শেষে বসবেন, তারপর দাঁড়িয়ে দ্বিতীয় খুতবা পড়বেন।",{ul:["**ছোট খুতবা:** ৩–৪ মিনিট — যেকোনো জুমায় চলে, নতুনদের জন্য সহজ।","**বিষয়ভিত্তিক বড় খুতবা:** ৫–৮ মিনিট — আজকের বাংলা বয়ানের বিষয়ের সাথে মিলিয়ে নিন (একই বিষয়ের বাংলা বয়ান ‘বয়ান’ বিভাগে আছে)।","খুতবা পড়ার সময় উপরের ‘খুতবা মোড’ চালু করলে বড় আরবি অক্ষর দেখাবে এবং স্ক্রিন সহজে পড়া যাবে।","অর্থ ও উচ্চারণ দেখে আগে কয়েকবার অনুশীলন করে নিন; মিম্বরে উচ্চারণ দেখে পড়ার চেয়ে আরবি দেখে পড়া উত্তম।"]},{note:"খুতবার আরবি বাক্যগুলো সালাফ থেকে প্রচলিত ও হাদীসে বর্ণিত বাক্য এবং কুরআনের আয়াত দিয়ে সাজানো। কুরআনের আয়াত সরাসরি নির্ভুল মুসহাফ থেকে নেওয়া।"}]},
{id:"k-short",t:"ছোট খুতবা — প্রথম খুতবা (যেকোনো জুমা)",b:[K.open,K.ammaBad,K.qala,{q:"3:102"},{q:"59:18"},K.close1,{note:"এখানে কিছুক্ষণ বসুন (তিন আয়াত পরিমাণ), তারপর দ্বিতীয় খুতবা।"}]},
{id:"k-second",t:"দ্বিতীয় খুতবা (সব জুমায়)",b:SECOND},
...TOPICS.map(T=>({id:'k-'+T.id,t:'বড় খুতবা: '+T.t,b:[K.open,K.ammaBad,K.qala,...T.v.map(q=>({q})),K.qalaNabi,...T.h,K.close1,{note:"এরপর বসে দ্বিতীয় খুতবা পড়ুন। একই বিষয়ের বাংলা বয়ান: ‘বয়ান’ বিভাগে ‘"+T.t+"’।"}]})),
{id:"k-fitr",t:"ঈদুল ফিতরের খুতবা",b:[{h:"প্রথম খুতবা"},KX.eidTakbir,K.open,K.ammaBad,KX.eidFitr,K.qala,{q:"2:185"},K.qalaNabi,TOPICS.find(t=>t.id==='ramadan').h[0],K.close1,{h:"দ্বিতীয় খুতবা"},KX.eidTakbir,...SECOND]},
{id:"k-adha",t:"ঈদুল আযহার খুতবা",b:[{h:"প্রথম খুতবা"},KX.eidTakbir,K.open,K.ammaBad,KX.eidAdha,K.qala,{q:"22:37"},{q:"108:1-3"},K.qalaNabi,TOPICS.find(t=>t.id==='qurbani').h[0],{note:"খুতবায় তাকবীরে তাশরীকের কথা মনে করিয়ে দিন: ৯ যিলহজ ফজর থেকে ১৩ যিলহজ আসর পর্যন্ত প্রতি ফরজের পর।"},D.takbirTashriq,K.close1,{h:"দ্বিতীয় খুতবা"},KX.eidTakbir,...SECOND]},
{id:"k-nikah",t:"খুতবায়ে নিকাহ (বিয়ের খুতবা)",b:[K.open,K.qala,{q:"4:1"},{q:"3:102"},{q:"33:70-71"},KX.nikahHadith,KX.nikahDua,{note:"বিয়ে পড়ানোর পূর্ণ নিয়ম ‘ইমামতি’ বিভাগে।"}]}
];
const BAYAN_ALL=[...BAYAN,...TOPICS.map(T=>({id:'bt-'+T.id,t:'বয়ান: '+T.t,b:[
 {h:'১. শুরু'},{ar:"نَحْمَدُهُ وَنُصَلِّي عَلٰى رَسُولِهِ الْكَرِيمِ، أَمَّا بَعْدُ: فَأَعُوذُ بِاللهِ مِنَ الشَّيْطَانِ الرَّجِيمِ، بِسْمِ اللهِ الرَّحْمٰنِ الرَّحِيمِ",u:"নাহমাদুহূ ওয়া নুসাল্লী ‘আলা- রাসূলিহিল কারীম, আম্মা- বা‘দ: ফাআ‘ঊযু বিল্লা-হি মিনাশ শাইত্বা-নির রাজীম, বিসমিল্লা-হির রাহমা-নির রাহীম।"},
 {note:`“সম্মানিত মুসল্লি ভাইয়েরা! আসসালামু আলাইকুম ওয়া রাহমাতুল্লাহ। আজ আমরা আলোচনা করব ‘${T.t}’ সম্পর্কে। এ বিষয়টি আমাদের দুনিয়া ও আখিরাতের জন্য অত্যন্ত গুরুত্বপূর্ণ।”`},
 {h:'২. কুরআনের দলীল'},"আল্লাহ তাআলা ইরশাদ করেছেন:",...T.v.map(q=>({q})),
 {h:'৩. হাদীসের দলীল'},"রাসূলুল্লাহ ﷺ ইরশাদ করেছেন:",...T.h,
 {h:'৪. মূল আলোচনার পয়েন্ট'},{ol:T.p},
 {h:'৫. আমলের আহ্বান'},{note:T.a},
 {h:'৬. সমাপনী'},"“আল্লাহ তাআলা আমাদের সবাইকে আজকের আলোচনা আমল করার তাওফীক দান করুন। আমীন।”",{ar:"وَآخِرُ دَعْوَانَا أَنِ الْحَمْدُ لِلّٰهِ رَبِّ الْعَالَمِينَ",u:"ওয়া আ-খিরু দা‘ওয়া-না- আনিল হামদু লিল্লা-হি রাব্বিল ‘আ-লামীন।"},
 {note:'এই বিষয়ের আরবি খুতবা: ‘খুতবা’ বিভাগে ‘বড় খুতবা: '+T.t+'’।'}]}))];

const CATS=[
 {id:'namaz',g:0,t:'নামাজ শিক্ষা',ic:'🕌',d:'ওযু থেকে সালাম, সব নামাজ',list:NAMAZ},
 {id:'quran',g:0,t:'আল-কুরআন',ic:'📖',d:'১১৪ সূরা, আরবি ও বাংলা',go:'quran'},
 {id:'nsura',g:0,t:'নামাজের সূরা',ic:'🌙',d:'ছোট সূরা উচ্চারণসহ',go:'nsura'},
 {id:'dua',g:0,t:'দোয়া ও মুনাজাত',ic:'🤲',d:'মাসনূন ও লম্বা মুনাজাত',list:DUA},
 {id:'jumma',g:0,t:'জুমা',ic:'🕋',d:'জুমা পড়ানোর ধাপ',list:JUMMA},
 {id:'khutba',g:0,t:'খুতবা',ic:'🎙️',d:'ছোট, বড়, ঈদ, নিকাহ',list:KHUTBA},
 {id:'imam',g:0,t:'ইমামতি',ic:'👳',d:'জামাত, জানাযা, বিয়ে',list:IMAMATI},
 {id:'bayan',g:0,t:'বয়ান ও আলোচনা',ic:'🗣️',d:'বাংলায় শুরু থেকে শেষ',list:BAYAN_ALL},
 {id:'tajweed',g:0,t:'কুরআন শিক্ষা',ic:'🔤',d:'হরফ, মাখরাজ, তাজবীদ',list:TAJWEED},
 {id:'masail',g:0,t:'মাসআলা-মাসায়েল',ic:'❓',d:MASAIL.length+'+ প্রশ্নোত্তর',go:'masail'},
 {id:'alem',g:0,t:'আলেম-ইমাম হওয়ার পথ',ic:'🎓',d:'রোডম্যাপ ও চেকলিস্ট',list:ALEM},
 {id:'seerah',g:1,t:'সীরাতুন্নবী ﷺ',ic:'✨',d:'শেষ নবী মুহাম্মাদ ﷺ-এর পূর্ণ জীবনী',list:SEERAH},
 {id:'nabi',g:1,t:'নবী-রাসূলদের জীবনী',ic:'🌟',d:'কুরআনে উল্লেখিত ২৫ নবী',list:NABI},
 {id:'sahaba',g:1,t:'সাহাবিদের জীবনী',ic:'🌿',d:'খুলাফায়ে রাশেদীন থেকে মহিলা সাহাবি',list:SAHABA},
 {id:'imams',g:1,t:'ইমাম ও মনীষী',ic:'📚',d:'চার ইমাম, মুহাদ্দিস, বাংলার আউলিয়া',list:[...IMAMS,...HISTORY]},
 {id:'islam',g:1,t:'ইসলামী জ্ঞান',ic:'☪️',d:'ঈমান, কালিমা, ৯৯ নাম, হজ',list:ISLAM},
 {id:'times',g:2,t:'নামাজের সময়',ic:'⏰',d:'সব জেলা ও GPS',go:'times'},
 {id:'qibla',g:2,t:'কিবলা',ic:'🧭',d:'দিক নির্ণয়',go:'qibla'},
 {id:'tasbih',g:2,t:'তাসবীহ',ic:'📿',d:'ডিজিটাল কাউন্টার',go:'tasbih'},
 {id:'saved',g:2,t:'সংরক্ষিত',ic:'⭐',d:'বুকমার্ক',go:'saved'},
 {id:'settings',g:2,t:'সেটিংস',ic:'⚙️',d:'ফন্ট, থিম',go:'settings'}];
const GROUPS=['নামাজ, কুরআন ও ইমামতি','জীবনী ও ইসলামী জ্ঞান','সরঞ্জাম'];
const tile=c=>`<a class="tile" href="#/${c.go||'c/'+c.id}"><span class="ic">${c.ic}</span><b>${c.t}</b><small>${c.d}</small></a>`;
const SEERAH_BANNER=`<a class="seerahb" href="#/c/seerah"><div class="ari">مُحَمَّدٌ رَسُولُ اللهِ ﷺ</div><b>সীরাতুন্নবী ﷺ</b><small>শেষ নবী মুহাম্মাদ ﷺ-এর জন্ম থেকে ওফাত — পূর্ণাঙ্গ জীবনী, শামায়েল, আখলাক ও সুন্নত</small></a>`;
const catOf=id=>CATS.find(c=>c.id===id);

// ---------- নামাজের সময় ----------
const PLACES=[["ঢাকা",23.8103,90.4125],["গাজীপুর",23.9999,90.4203],["নারায়ণগঞ্জ",23.6238,90.5],["নরসিংদী",23.9322,90.7151],["মানিকগঞ্জ",23.8644,90.0047],["মুন্সীগঞ্জ",23.5422,90.5305],["টাঙ্গাইল",24.2513,89.9167],["কিশোরগঞ্জ",24.4449,90.7766],["ফরিদপুর",23.6071,89.8429],["রাজবাড়ী",23.7574,89.6445],["গোপালগঞ্জ",23.005,89.8266],["মাদারীপুর",23.1641,90.1896],["শরীয়তপুর",23.2423,90.4348],["চট্টগ্রাম",22.3569,91.7832],["কক্সবাজার",21.4272,92.0058],["কুমিল্লা",23.4607,91.1809],["ব্রাহ্মণবাড়িয়া",23.9571,91.1119],["চাঁদপুর",23.2333,90.6712],["নোয়াখালী",22.8696,91.0995],["ফেনী",23.0159,91.3976],["লক্ষ্মীপুর",22.9447,90.8282],["রাঙ্গামাটি",22.6574,92.1733],["বান্দরবান",22.1953,92.2184],["খাগড়াছড়ি",23.1193,91.9847],["সিলেট",24.8949,91.8687],["মৌলভীবাজার",24.4829,91.7774],["হবিগঞ্জ",24.3745,91.4155],["সুনামগঞ্জ",25.0658,91.395],["রাজশাহী",24.3745,88.6042],["নাটোর",24.4206,89.0003],["নওগাঁ",24.7936,88.9318],["চাঁপাইনবাবগঞ্জ",24.5965,88.2775],["পাবনা",24.0064,89.2372],["সিরাজগঞ্জ",24.4534,89.7007],["বগুড়া",24.8465,89.3773],["জয়পুরহাট",25.0968,89.0227],["রংপুর",25.7439,89.2752],["দিনাজপুর",25.6217,88.6354],["নীলফামারী",25.931,88.856],["ডোমার (নীলফামারী)",26.0997,88.8346],["সৈয়দপুর",25.7777,88.8916],["ঠাকুরগাঁও",26.0336,88.4616],["পঞ্চগড়",26.3411,88.5542],["লালমনিরহাট",25.9923,89.2847],["কুড়িগ্রাম",25.8054,89.6362],["গাইবান্ধা",25.3288,89.5296],["ময়মনসিংহ",24.7471,90.4203],["জামালপুর",24.9375,89.9378],["শেরপুর",25.0205,90.0153],["নেত্রকোনা",24.8709,90.7279],["খুলনা",22.8456,89.5403],["যশোর",23.1664,89.2081],["সাতক্ষীরা",22.7185,89.0705],["বাগেরহাট",22.6516,89.7859],["কুষ্টিয়া",23.9013,89.1203],["ঝিনাইদহ",23.545,89.1726],["মাগুরা",23.4873,89.4198],["নড়াইল",23.1725,89.5127],["চুয়াডাঙ্গা",23.6402,88.8418],["মেহেরপুর",23.7622,88.6318],["বরিশাল",22.701,90.3535],["গৌরনদী (বরিশাল)",22.9667,90.2333],["পটুয়াখালী",22.3596,90.3299],["ভোলা",22.6859,90.6482],["পিরোজপুর",22.5841,89.972],["ঝালকাঠি",22.6406,90.1987],["বরগুনা",22.0953,90.1121],["মক্কা মুকাররমা",21.4225,39.8262],["মদীনা মুনাওয়ারা",24.4672,39.6111]];
const rad=d=>d*Math.PI/180,deg=r=>r*180/Math.PI;
function sunPos(jd){const D=jd-2451545,g=rad((357.529+0.98560028*D)%360),q=(280.459+0.98564736*D)%360,L=rad(q+1.915*Math.sin(g)+0.020*Math.sin(2*g)),e=rad(23.439-0.00000036*D);
  let RA=deg(Math.atan2(Math.cos(e)*Math.sin(L),Math.cos(L)))/15;RA=((RA%24)+24)%24;let eqt=q/15-RA;eqt=eqt-24*Math.round(eqt/24);return {d:Math.asin(Math.sin(e)*Math.sin(L)),eqt}}
function prayerTimes(date,lat,lng,tz){
  const y=date.getFullYear(),m=date.getMonth()+1,d=date.getDate();
  let Y=y,Mo=m;if(Mo<=2){Y--;Mo+=12}const A=Math.floor(Y/100),B=2-A+Math.floor(A/4);
  const jd=Math.floor(365.25*(Y+4716))+Math.floor(30.6001*(Mo+1))+d+B-1524.5-lng/(15*24);
  const phi=rad(lat);
  const noon=t=>12-sunPos(jd+t/24).eqt;
  const ang=(a,t,ccw)=>{const s=sunPos(jd+t/24),n=12-s.eqt,c=(-Math.sin(rad(a))-Math.sin(s.d)*Math.sin(phi))/(Math.cos(s.d)*Math.cos(phi));const T=deg(Math.acos(Math.max(-1,Math.min(1,c))))/15;return n+(ccw?-T:T)};
  const asr=t=>{const s=sunPos(jd+t/24);const a=-deg(Math.atan(1/(2+Math.tan(Math.abs(phi-s.d)))));return ang(a,t)};
  let r={fajr:ang(18,5,1),sunrise:ang(0.833,6,1),dhuhr:noon(12),asr:asr(13),maghrib:ang(0.833,18),isha:ang(18,18)};
  r={fajr:ang(18,r.fajr,1),sunrise:ang(0.833,r.sunrise,1),dhuhr:noon(r.dhuhr),asr:asr(r.asr),maghrib:ang(0.833,r.maghrib),isha:ang(18,r.isha)};
  const adj={fajr:1,sunrise:-1,dhuhr:2,asr:1,maghrib:2,isha:1},out={};
  for(const k in r){const h=r[k]+tz-lng/15+adj[k]/60;const dt=new Date(y,m-1,d,0,0,0);dt.setSeconds(Math.round(h*3600));out[k]=dt}
  return out;
}
const PN={fajr:'ফজর',sunrise:'সূর্যোদয়',dhuhr:'যোহর',asr:'আসর (হানাফি)',maghrib:'মাগরিব',isha:'ইশা'};
const tzNow=()=>-new Date().getTimezoneOffset()/60;
function hm(d){let h=d.getHours(),m=d.getMinutes(),ap=h<4?'রাত':h<12?'সকাল':h<15?'দুপুর':h<18?'বিকাল':h<19?'সন্ধ্যা':'রাত';h=h%12||12;return bnNum(h)+':'+bnNum(String(m).padStart(2,'0'))+' '+ap}
function nextPrayer(){const now=new Date();for(const off of [0,1]){const d=new Date();d.setDate(d.getDate()+off);const t=prayerTimes(d,S.lat,S.lng,tzNow());for(const k of ['fajr','dhuhr','asr','maghrib','isha'])if(t[k]>now)return {k,t:t[k]}}}
function scheduleNotify(){
  if(!Native||!Native.setAlarms)return;
  if(!S.notify){Native.setAlarms('[]');return}
  const now=new Date(),list=[];
  for(const k of ['fajr','dhuhr','asr','maghrib','isha']){let t=prayerTimes(now,S.lat,S.lng,tzNow())[k];if(t<=now){const d=new Date();d.setDate(d.getDate()+1);t=prayerTimes(d,S.lat,S.lng,tzNow())[k]}
    list.push({id:'namaz-'+k,title:PN[k]+'ের সময় হয়েছে',text:S.city+' — '+hm(t)+'। হাইয়া আলাস সালাহ।',at:t.getTime()})}
  Native.setAlarms(JSON.stringify(list));
}

// ---------- পাতাসমূহ ----------
function head(title,back){return `<div class="top"><a class="back" href="${back||'#/'}">←</a><h2>${esc(title)}</h2></div>`}
function markBtn(key){const on=S.marks.includes(key);return `<button class="mini" data-mark="${esc(key)}">${on?'★ সংরক্ষিত':'☆ সংরক্ষণ'}</button>`}
function home(){
  const np=nextPrayer(),ld=new Date(),idx=(ld.getFullYear()*372+ld.getMonth()*31+ld.getDate())%6236;
  let c=0,s=0;while(c+QURAN[s][4].length<=idx){c+=QURAN[s][4].length;s++}const a=idx-c+1,v=QURAN[s][4][a-1];
  M.innerHTML=`<div class="hero"><div class="mut">${esc(S.city)} · পরবর্তী নামাজ</div><div class="big">${np?PN[np.k]+' — '+hm(np.t):''}</div><div class="mut" id="cd"></div></div>
  <input id="q" class="search" placeholder="🔍 সব বিষয়ে খুঁজুন (যেমন: সাহু সিজদা, জানাযা, যাকাত)">
  ${SEERAH_BANNER}${GROUPS.map((g,i)=>`<h3>${g}</h3><div class="grid">${CATS.filter(c=>c.g===i&&c.id!=='seerah').map(tile).join('')}</div>`).join('')}
  ${S.last?`<a class="card link" href="#/sura/${S.last[0]}/${S.last[1]}">📌 শেষ পড়া: সূরা ${esc(SNAME[S.last[0]-1])}, আয়াত ${bnNum(S.last[1])}</a>`:''}
  <div class="card"><b>আজকের আয়াত</b>${quranBlock(`${s+1}:${a}`)}</div>`;
  $('#q').onkeydown=e=>{if(e.key==='Enter'&&e.target.value.trim())location.hash='#/search/'+encodeURIComponent(e.target.value.trim())};
  if(np){const tick=()=>{const el=$('#cd');if(!el)return clearInterval(cdT);let ms=np.t-new Date();if(ms<0)return route();const h=Math.floor(ms/36e5),m=Math.floor(ms%36e5/6e4);el.textContent='বাকি '+bnNum(h)+' ঘণ্টা '+bnNum(m)+' মিনিট'};clearInterval(window.cdT);window.cdT=setInterval(tick,3e4);tick()}
}
function catPage(id){const c=catOf(id);M.innerHTML=head(c.t)+(id==='seerah'?`<div class="seerahb static"><div class="ari">مُحَمَّدٌ رَسُولُ اللهِ ﷺ</div><small>اللّٰهُمَّ صَلِّ عَلٰى مُحَمَّدٍ وَعَلٰى آلِ مُحَمَّدٍ</small></div>`:'')+`<div class="list">${c.list.map((x,i)=>`<a class="row" href="#/s/${id}/${x.id}"><span class="no">${bnNum(i+1)}</span><span>${esc(x.t)}</span></a>`).join('')}</div>`}
function secPage(cid,sid){
  const c=catOf(cid),list=c.list,i=list.findIndex(x=>x.id===sid),x=list[i];if(!x)return home();
  let extra='';
  if(x.harf)extra=`<div class="harf">${HARF.map(h=>`<button data-say="${h[0]}"><span class="ari">${h[0]}</span><b>${h[1]}</b><small>${esc(h[2])}</small></button>`).join('')}</div>`;
  if(x.check)extra=checklist();
  if(x.asma)extra=`<div class="harf asma">${ASMA.map((a,i)=>`<button data-say="${a[0]}"><small>${bnNum(i+1)}</small><span class="ari">${a[0]}</span><b>${a[1]}</b><small>${esc(a[2])}</small></button>`).join('')}</div>`;
  const kh=cid==='khutba'?`<button class="mini" id="km">${document.body.classList.contains('kmode')?'খুতবা মোড বন্ধ':'🎙️ খুতবা মোড'}</button>`:'';
  M.innerHTML=head(x.t,'#/c/'+cid)+`<div class="row2">${markBtn(cid+'/'+sid)} ${kh}</div><article class="${cid==='seerah'?'seerah':''}">${x.asma?blocks(x.b)+extra:extra+blocks(x.b)}</article>
  <div class="pn">${i>0?`<a href="#/s/${cid}/${list[i-1].id}">← ${esc(list[i-1].t)}</a>`:'<span></span>'}${i<list.length-1?`<a href="#/s/${cid}/${list[i+1].id}">${esc(list[i+1].t)} →</a>`:''}</div>`;
  if(kh)$('#km').onclick=()=>{document.body.classList.toggle('kmode');secPage(cid,sid)};
  scrollTo(0,0);
}
function checklist(){
  const groups=[...new Set(IMAM_CHECK.map(c=>c[0]))],done=IMAM_CHECK.filter((c,i)=>S.check[i]).length;
  return `<div class="card"><b>অগ্রগতি: ${bnNum(done)}/${bnNum(IMAM_CHECK.length)}</b><div class="bar"><i style="width:${done*100/IMAM_CHECK.length}%"></i></div></div>`+
  groups.map(g=>`<h3>${g}</h3>`+IMAM_CHECK.map((c,i)=>c[0]===g?`<label class="chk"><input type="checkbox" data-ck="${i}" ${S.check[i]?'checked':''}> ${esc(c[1])}</label>`:'').join('')).join('');
}
function jiboni(){M.innerHTML=head('জীবনী ও ইসলামী জ্ঞান')+SEERAH_BANNER+`<div class="grid">${CATS.filter(c=>c.g===1&&c.id!=='seerah').map(tile).join('')}</div>`}
function quranList(){
  M.innerHTML=head('আল-কুরআন')+`<input id="qs" class="search" placeholder="সূরার নাম বা নম্বর লিখুন"><div class="list" id="ql"></div>`;
  const draw=f=>{$('#ql').innerHTML=QURAN.map((s,i)=>({s,i})).filter(({s,i})=>!f||String(i+1)===f||bnNum(i+1)===f||SNAME[i].includes(f)||s[1].toLowerCase().includes(f.toLowerCase())).map(({s,i})=>`<a class="row" href="#/sura/${i+1}"><span class="no">${bnNum(i+1)}</span><span class="grow">${esc(SNAME[i])}<br><small class="mut">${esc(s[2])} · ${s[3]?'মাক্কী':'মাদানী'} · ${bnNum(s[4].length)} আয়াত</small></span><span class="ari">${esc(s[0])}</span></a>`).join('')};
  draw('');$('#qs').oninput=e=>draw(e.target.value.trim());
}
function nsura(){M.innerHTML=head('নামাজের সূরা (উচ্চারণসহ)')+`<p class="mut">নামাজে বেশি পড়া হয় এমন সূরা — আরবি, বাংলা উচ্চারণ ও অর্থসহ। আয়াতুল কুরসি ও শেষ দশ সূরা মুখস্থ করুন।</p><div class="list">${NAMAZ_SURAS.map(n=>`<a class="row" href="#/sura/${n}"><span class="no">${bnNum(n)}</span><span class="grow">সূরা ${esc(SNAME[n-1])}</span><span class="ari">${esc(QURAN[n-1][0])}</span></a>`).join('')}<a class="row" href="#/s/namaz/after"><span class="no">★</span><span class="grow">আয়াতুল কুরসি (সূরা বাকারা ২৫৫)</span></a></div>`}
function suraPage(n,a){
  const s=QURAN[n-1];if(!s)return quranList();
  const bis=n!==1&&n!==9?`<div class="ar center">بِسْمِ ٱللَّهِ ٱلرَّحْمَٰنِ ٱلرَّحِيمِ</div>`:'';
  M.innerHTML=head('সূরা '+SNAME[n-1],'#/quran')+`<div class="card center"><div class="ari big2">${esc(s[0])}</div><div class="mut">${esc(s[2])} · ${s[3]?'মাক্কী':'মাদানী'} · ${bnNum(s[4].length)} আয়াত</div><div class="row2" style="justify-content:center">${n>1?`<a class="mini" href="#/sura/${n-1}">← আগের সূরা</a>`:''}${n<114?`<a class="mini" href="#/sura/${n+1}">পরের সূরা →</a>`:''}</div></div>${bis}
  ${s[4].map((v,i)=>{const u=ayahU(n,i+1),k=n+':'+(i+1);return `<div class="ay" id="a${i+1}"><div class="ar">${esc(v[0])} <span class="an">﴿${arNum(i+1)}﴾</span></div>${u&&S.u?`<div class="u">${esc(u)}</div>`:''}${S.tr?`<div class="mn">${bnNum(i+1)}. ${esc(v[1])}</div>`:''}<div class="acts"><button class="mini" data-ay="${k}">${S.ayah.includes(k)?'★':'☆'}</button>${speakBtn(v[0])}<button class="mini" data-last="${n},${i+1}">📌 এখানে থামলাম</button></div></div>`}).join('')}`;
  if(a>1)setTimeout(()=>{const e=$('#a'+a);e&&e.scrollIntoView();e&&e.classList.add('hl')},50);else scrollTo(0,0);
}
let mcat=-1;
function masail(f){
  M.innerHTML=head('মাসআলা-মাসায়েল')+`<p class="mut">মানুষ সাধারণত ইমাম সাহেবকে যেসব প্রশ্ন করেন — হানাফি মাযহাব অনুযায়ী উত্তর। জটিল ব্যক্তিগত বিষয়ে (বিশেষত তালাক, উত্তরাধিকার) সরাসরি মুফতির কাছে জিজ্ঞেস করুন।</p><input id="ms" class="search" placeholder="প্রশ্ন খুঁজুন" value="${esc(f||'')}"><div class="chips"><button data-mc="-1" class="${mcat<0?'on':''}">সব</button>${MASAIL_CATS.map((c,i)=>`<button data-mc="${i}" class="${mcat===i?'on':''}">${c}</button>`).join('')}</div><div id="ml"></div>`;
  const draw=()=>{const q=$('#ms').value.trim();$('#ml').innerHTML=MASAIL.map((x,i)=>({x,i})).filter(({x})=>(mcat<0||x[0]===mcat)&&(!q||x[1].includes(q)||x[2].includes(q))).map(({x,i})=>`<details class="qa"><summary>${esc(x[1])}</summary><p>${esc(x[2])}</p><div class="mut">বিভাগ: ${MASAIL_CATS[x[0]]} ${markBtn('m/'+i)}</div></details>`).join('')||'<p class="mut">কিছু পাওয়া যায়নি</p>'};
  draw();$('#ms').oninput=draw;
  M.querySelector('.chips').onclick=e=>{const c=e.target.dataset.mc;if(c!==undefined){mcat=+c;masail($('#ms').value)}};
}
function times(){
  const t=prayerTimes(new Date(),S.lat,S.lng,tzNow()),tm=new Date();tm.setDate(tm.getDate()+1);const t2=prayerTimes(tm,S.lat,S.lng,tzNow());
  const mid=new Date((t.maghrib.getTime()+t2.fajr.getTime())/2);
  const opts=PLACES.map(p=>`<option ${p[0]===S.city?'selected':''}>${p[0]}</option>`).join('');
  M.innerHTML=head('নামাজের সময়')+`<div class="card"><label>এলাকা</label><select id="city">${opts}${PLACES.some(p=>p[0]===S.city)?'':`<option selected>${esc(S.city)}</option>`}</select><div class="row"><button id="gps">📍 আমার লোকেশন (GPS)</button></div><div class="mut">অক্ষাংশ ${S.lat.toFixed(3)}, দ্রাঘিমা ${S.lng.toFixed(3)}</div></div>
  <div class="card"><b>আজ — ${new Date().toLocaleDateString('bn-BD',{weekday:'long',day:'numeric',month:'long',year:'numeric'})}</b><table>${Object.keys(PN).map(k=>`<tr><td>${PN[k]}</td><td><b>${hm(t[k])}</b></td></tr>`).join('')}
  <tr><td>সাহরির শেষ সময়</td><td>${hm(new Date(t.fajr-6e4*3))}</td></tr><tr><td>ইফতার</td><td>${hm(t.maghrib)}</td></tr><tr><td>ইশার মুস্তাহাব সময় (মধ্যরাতের আগে)</td><td>${hm(mid)}</td></tr><tr><td>চাশত শুরু</td><td>${hm(new Date(t.sunrise.getTime()+20*6e4))}</td></tr></table></div>
  <div class="card"><b>নিষিদ্ধ সময়</b><ul><li>সূর্যোদয়: ${hm(t.sunrise)} থেকে প্রায় ১৫–২০ মিনিট</li><li>দ্বিপ্রহর (যাওয়াল): যোহরের প্রায় ৫–১০ মিনিট আগে</li><li>সূর্যাস্তের আগে প্রায় ১৫ মিনিট (মাগরিব ${hm(t.maghrib)})</li></ul></div>
  <div class="card"><label class="chk"><input type="checkbox" id="nt" ${S.notify?'checked':''}> নামাজের ওয়াক্ত হলে নোটিফিকেশন দিন</label><p class="mut">${Native&&Native.setAlarms?'প্রতিদিন সময় সামান্য বদলায়, তাই অ্যাপটি মাঝে মাঝে খুলুন — সময় নিজে থেকে ঠিক হয়ে যাবে।':'নোটিফিকেশন শুধু অ্যান্ড্রয়েড অ্যাপে কাজ করে।'}</p></div>
  <p class="mut">হিসাব: ফজর ও ইশা ১৮° (কারাচি পদ্ধতি — ইসলামিক ফাউন্ডেশন বাংলাদেশের অনুরূপ), আসর হানাফি (ছায়া দ্বিগুণ), কয়েক মিনিট সতর্কতাসহ। স্থানীয় মসজিদের সময়সূচির সাথে ১–৩ মিনিট পার্থক্য হতে পারে।</p>`;
  $('#city').onchange=e=>{const p=PLACES.find(p=>p[0]===e.target.value);if(p){S.city=p[0];S.lat=p[1];S.lng=p[2];save();scheduleNotify();times()}};
  $('#gps').onclick=()=>{if(!navigator.geolocation)return alert('এই ডিভাইসে লোকেশন পাওয়া যাচ্ছে না');navigator.geolocation.getCurrentPosition(p=>{S.lat=p.coords.latitude;S.lng=p.coords.longitude;S.city='আমার লোকেশন';save();scheduleNotify();times()},e=>alert('লোকেশন পাওয়া যায়নি। ফোনের Location চালু করে অনুমতি দিন।'),{timeout:15000})};
  $('#nt').onchange=e=>{S.notify=e.target.checked;save();scheduleNotify()};
}
function qibla(){
  const K1=rad(21.4225),K2=rad(39.8262),p=rad(S.lat),l=rad(S.lng);
  const b=(deg(Math.atan2(Math.sin(K2-l),Math.cos(p)*Math.tan(K1)-Math.sin(p)*Math.cos(K2-l)))+360)%360;
  const dist=6371*Math.acos(Math.sin(p)*Math.sin(K1)+Math.cos(p)*Math.cos(K1)*Math.cos(K2-l));
  M.innerHTML=head('কিবলা')+`<div class="card center"><div class="mut">${esc(S.city)} থেকে কাবা শরীফ</div><div class="big">${bnNum(b.toFixed(1))}° (উত্তর থেকে ঘড়ির কাঁটার দিকে)</div><div class="mut">দূরত্ব প্রায় ${bnNum(Math.round(dist))} কিমি</div>
  <div class="compass"><div class="dial" id="dial"><span class="n">উ</span><div class="needle" style="transform:rotate(${b}deg)">🕋</div></div></div><div class="mut" id="cs">ফোন সমতলে রেখে ঘোরান। কম্পাস না থাকলে: বাংলাদেশে কিবলা পশ্চিম দিক থেকে সামান্য উত্তরে।</div></div>
  <p class="mut">এলাকা বদলাতে ‘নামাজের সময়’ পাতায় জেলা বা GPS বেছে নিন। ধাতব বস্তু ও চুম্বকের কাছে কম্পাস ভুল দেখাতে পারে; মসজিদের মিহরাবের দিকই নির্ভরযোগ্য।</p>`;
  const on=e=>{const dial=$('#dial');if(!dial)return removeEventListener('deviceorientationabsolute',on);let h=e.webkitCompassHeading!=null?e.webkitCompassHeading:(e.alpha!=null?360-e.alpha:null);if(h==null)return;dial.style.transform=`rotate(${-h}deg)`;$('#cs').textContent='🕋 চিহ্নটি ফোনের উপরের দিকে আনুন — সেটিই কিবলা।'};
  addEventListener('deviceorientationabsolute',on);
}
const TAS=[['সুবহা-নাল্লা-হ','سُبْحَانَ اللهِ',33],['আলহামদু লিল্লা-হ','الْحَمْدُ لِلّٰهِ',33],['আল্লা-হু আকবার','اللهُ أَكْبَرُ',34],['লা- ইলা-হা ইল্লাল্লা-হ','لَا إِلٰهَ إِلَّا اللهُ',100],['আসতাগফিরুল্লা-হ','أَسْتَغْفِرُ اللهَ',100],['সুবহা-নাল্লা-হি ওয়া বিহামদিহী','سُبْحَانَ اللهِ وَبِحَمْدِهِ',100],['আল্লা-হুম্মা সাল্লি ‘আলা- মুহাম্মাদ','اللّٰهُمَّ صَلِّ عَلٰى مُحَمَّدٍ',100],['লা- হাওলা ওয়ালা- কুওয়াতা ইল্লা- বিল্লা-হ','لَا حَوْلَ وَلَا قُوَّةَ إِلَّا بِاللهِ',100]];
function tasbih(){
  const T=S.tasbih,x=TAS[T.i]||TAS[0];
  M.innerHTML=head('তাসবীহ')+`<select id="tz">${TAS.map((t,i)=>`<option value="${i}" ${i===T.i?'selected':''}>${t[0]}</option>`).join('')}</select>
  <div class="ar center">${x[1]}</div><button id="tb" class="tbtn"><span>${bnNum(T.n)}</span><small>/ ${bnNum(x[2])}</small></button>
  <div class="row" style="justify-content:center"><button id="tr">শূন্য করুন</button></div><p class="center mut">মোট গণনা: ${bnNum(T.total)} · লক্ষ্য পূর্ণ হলে ফোন কাঁপবে।</p>
  <div class="card"><b>তাসবীহে ফাতেমী</b><p class="mut">প্রতি নামাজের পর: সুবহানাল্লাহ ৩৩, আলহামদুলিল্লাহ ৩৩, আল্লাহু আকবার ৩৪ — এখানে ক্রমানুসারে নিজে থেকে পরেরটায় চলে যাবে।</p></div>`;
  $('#tz').onchange=e=>{T.i=+e.target.value;T.n=0;save();tasbih()};
  $('#tb').onclick=()=>{T.n++;T.total++;if(T.n>=x[2]){navigator.vibrate&&navigator.vibrate([200,100,200]);if(T.i<2){T.i++;T.n=0}}else navigator.vibrate&&navigator.vibrate(15);save();tasbih()};
  $('#tr').onclick=()=>{T.n=0;save();tasbih()};
}
function saved(){
  const secs=S.marks.filter(k=>!k.startsWith('m/')).map(k=>{const [c,s]=k.split('/'),cat=catOf(c),x=cat&&cat.list.find(y=>y.id===s);return x?`<a class="row" href="#/s/${c}/${s}"><span class="no">${cat.ic}</span>${esc(x.t)}</a>`:''}).join('');
  const ms=S.marks.filter(k=>k.startsWith('m/')).map(k=>{const x=MASAIL[+k.slice(2)];return x?`<details class="qa"><summary>${esc(x[1])}</summary><p>${esc(x[2])}</p></details>`:''}).join('');
  const ay=S.ayah.map(k=>quranBlock(k)).join('');
  M.innerHTML=head('সংরক্ষিত')+(secs?`<h3>অধ্যায়</h3><div class="list">${secs}</div>`:'')+(ms?`<h3>মাসআলা</h3>${ms}`:'')+(ay?`<h3>আয়াত</h3>${ay}`:'')+(!secs&&!ms&&!ay?'<p class="mut">এখনো কিছু সংরক্ষণ করা হয়নি। যেকোনো অধ্যায়ে ‘☆ সংরক্ষণ’ বা আয়াতের পাশে ☆ চাপুন।</p>':'');
}
function settings(){
  M.innerHTML=head('সেটিংস')+`<div class="card"><label>আরবি লেখার আকার: <b id="av">${bnNum(S.ar)}</b></label><input type="range" min="20" max="52" value="${S.ar}" id="ar"><div class="ar">بِسْمِ ٱللَّهِ ٱلرَّحْمَٰنِ ٱلرَّحِيمِ</div>
  <label>বাংলা লেখার আকার: <b id="bv">${bnNum(S.bn)}</b></label><input type="range" min="13" max="24" value="${S.bn}" id="bn">
  <label class="chk"><input type="checkbox" id="su" ${S.u?'checked':''}> বাংলা উচ্চারণ দেখান</label><label class="chk"><input type="checkbox" id="st" ${S.tr?'checked':''}> বাংলা অর্থ দেখান</label>
  <label>থিম</label><select id="th"><option value="auto">ফোন অনুযায়ী</option><option value="light">দিনের (সাদা)</option><option value="dark">রাতের (কালো)</option></select></div>
  ${backupCard('namaz',()=>S,d=>{Object.assign(S,d);save();applyStyle();settings()})}
  <div class="card"><b>অ্যাপ সম্পর্কে</b><p class="mut">কুরআনের আরবি: উসমানী লিপি (কুরআন এনসাইক্লোপিডিয়া/তানযীল)। বাংলা অনুবাদ: মাওলানা মুহিউদ্দীন খান রহ.। মাসআলা: হানাফি ফিকহ। সম্পূর্ণ অফলাইনে চলে। কোনো ভুল চোখে পড়লে বিজ্ঞ আলেমের সাথে মিলিয়ে নিন এবং ডেভেলপারকে জানান।</p></div>`;
  $('#th').value=S.theme;
  $('#ar').oninput=e=>{S.ar=+e.target.value;$('#av').textContent=bnNum(S.ar);applyStyle();save()};
  $('#bn').oninput=e=>{S.bn=+e.target.value;$('#bv').textContent=bnNum(S.bn);applyStyle();save()};
  $('#su').onchange=e=>{S.u=e.target.checked;save()};$('#st').onchange=e=>{S.tr=e.target.checked;save()};
  $('#th').onchange=e=>{S.theme=e.target.value;save();applyStyle()};
}
function flat(b){return b.map(x=>typeof x==='string'?x:x.h||x.note||x.m||x.u||(x.ul||x.ol||[]).join(' ')||(x.tb||[]).flat().join(' ')||'').join(' ')}
function search(q){
  const ql=q.toLowerCase();let out='',n=0;
  for(const c of CATS)if(c.list)for(const x of c.list){const txt=x.t+' '+flat(x.b);if(txt.toLowerCase().includes(ql)){n++;const i=txt.toLowerCase().indexOf(ql);out+=`<a class="row" href="#/s/${c.id}/${x.id}"><span class="no">${c.ic}</span><span class="grow">${esc(x.t)}<br><small class="mut">…${esc(txt.slice(Math.max(0,i-40),i+60))}…</small></span></a>`}}
  const ms=MASAIL.map((x,i)=>({x,i})).filter(({x})=>x[1].includes(q)||x[2].includes(q));
  const su=SNAME.map((s,i)=>({s,i})).filter(({s,i})=>s.includes(q)||QURAN[i][1].toLowerCase().includes(ql));
  const ay=[];for(let s=0;s<114&&ay.length<40;s++)QURAN[s][4].forEach((v,i)=>{if(ay.length<40&&v[1].includes(q))ay.push(`${s+1}:${i+1}`)});
  M.innerHTML=head('খোঁজ: '+q)+`<input id="q" class="search" value="${esc(q)}">`+(out?`<h3>অধ্যায় (${bnNum(n)})</h3><div class="list">${out}</div>`:'')+
  (su.length?`<h3>সূরা</h3><div class="list">${su.map(({s,i})=>`<a class="row" href="#/sura/${i+1}"><span class="no">${bnNum(i+1)}</span>${esc(s)}</a>`).join('')}</div>`:'')+
  (ms.length?`<h3>মাসআলা (${bnNum(ms.length)})</h3>${ms.map(({x})=>`<details class="qa"><summary>${esc(x[1])}</summary><p>${esc(x[2])}</p></details>`).join('')}`:'')+
  (ay.length?`<h3>কুরআনের অনুবাদে (${bnNum(ay.length)}${ay.length>=40?'+':''})</h3>${ay.map(k=>{const [s,a]=k.split(':');return `<a class="row" href="#/sura/${s}/${a}"><span class="grow"><small class="mut">সূরা ${esc(SNAME[s-1])} ${bnNum(a)}</small><br>${esc(QURAN[s-1][4][a-1][1])}</span></a>`}).join('')}`:'')+
  (!out&&!ms.length&&!su.length&&!ay.length?'<p class="mut">কিছু পাওয়া যায়নি। অন্য শব্দে চেষ্টা করুন।</p>':'');
  $('#q').onkeydown=e=>{if(e.key==='Enter')location.hash='#/search/'+encodeURIComponent(e.target.value.trim())};
}

// ---------- রাউটার ও ইভেন্ট ----------
function route(){
  const p=decodeURIComponent(location.hash.slice(2)).split('/');
  if(p[0]!=='s')document.body.classList.remove('kmode');
  switch(p[0]){
    case 'c':return catOf(p[1])&&catOf(p[1]).list?catPage(p[1]):home();
    case 's':return secPage(p[1],p[2]);
    case 'jiboni':return jiboni();
    case 'quran':return quranList();case 'nsura':return nsura();
    case 'sura':return suraPage(+p[1],+p[2]||1);
    case 'masail':return masail();case 'times':return times();case 'qibla':return qibla();
    case 'tasbih':return tasbih();case 'saved':return saved();case 'settings':return settings();
    case 'search':return search(p.slice(1).join('/'));
    default:return home();
  }
}
addEventListener('hashchange',()=>{route();if(!location.hash.startsWith('#/sura/')||!location.hash.split('/')[3])scrollTo(0,0)});
document.addEventListener('click',e=>{
  const t=e.target.closest('[data-say],[data-mark],[data-ay],[data-last]');if(!t)return;
  if(t.dataset.say!==undefined){Native&&Native.speakLang&&Native.speakLang(t.dataset.say,'ar');return}
  if(t.dataset.mark){const k=t.dataset.mark,i=S.marks.indexOf(k);i<0?S.marks.push(k):S.marks.splice(i,1);save();t.textContent=S.marks.includes(k)?'★ সংরক্ষিত':'☆ সংরক্ষণ';return}
  if(t.dataset.ay){const k=t.dataset.ay,i=S.ayah.indexOf(k);i<0?S.ayah.push(k):S.ayah.splice(i,1);save();t.textContent=S.ayah.includes(k)?'★':'☆';return}
  if(t.dataset.last){S.last=t.dataset.last.split(',').map(Number);save();t.textContent='✓ সংরক্ষিত';}
});
document.addEventListener('change',e=>{const c=e.target.dataset&&e.target.dataset.ck;if(c!==undefined){S.check[c]=e.target.checked;if(!e.target.checked)delete S.check[c];save();const x=location.hash.split('/'),y=scrollY;secPage(x[2],x[3]);scrollTo(0,y)}});
function tabbar(){const h=location.hash||'#/';document.querySelectorAll('#tabs a').forEach(a=>a.classList.toggle('on',a.getAttribute('href')===h||(a.dataset.p&&h.startsWith(a.dataset.p))))}
document.body.insertAdjacentHTML('beforeend',`<div id="tabs"><a href="#/">🏠<span>হোম</span></a><a href="#/c/seerah" data-p="#/s/seerah">✨<span>সীরাত</span></a><a href="#/quran" data-p="#/sura">📖<span>কুরআন</span></a><a href="#/jiboni">📚<span>জীবনী</span></a><a href="#/times">⏰<span>সময়</span></a></div>`);
addEventListener('hashchange',tabbar);
route();tabbar();scheduleNotify();
