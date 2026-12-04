const KEY='hisab';const blank=()=>({tx:[],split:{a:'আমি',b:'পার্টনার',income:'',cost:'',taxA:'',taxB:'',pct:50,due:''}});
let db=Store.load(KEY,blank());const save=()=>Store.save(KEY,db);let mon=today().slice(0,7);
window.addTx=()=>{const a=+$('#a').value,d=$('#d').value.trim();if(!(a>0)||!d)return alert('বিবরণ ও টাকা দিন');db.tx.push({id:uid(),date:$('#dt').value||today(),kind:$('#k').value,desc:d,amount:a,who:$('#w').value.trim()});save();show()};
window.delTx=id=>{if(confirm('মুছবেন?')){db.tx=db.tx.filter(t=>t.id!==id);save();show()}};
window.setMon=v=>{mon=v;show()};
window.csv=()=>saveFile('hisab-'+today()+'.csv','﻿তারিখ,ধরন,বিবরণ,ব্যক্তি,টাকা\n'+db.tx.map(t=>[t.date,t.kind,t.desc,t.who,t.amount].map(v=>{v=String(v??'');if(/^[=+\-@]/.test(v))v="'"+v;return '"'+v.replace(/"/g,'""')+'"'}).join(',')).join('\n'),'text/csv');
// Shared costs come off first, the rest is split, then each side pays tax on its own share.
function calc(){const s=db.split,n=v=>+v||0;const net=n(s.income)-n(s.cost);const sa=net*n(s.pct)/100,sb=net-sa;
  const a=sa*(1-n(s.taxA)/100),b=sb*(1-n(s.taxB)/100),due=n(s.due);
  $('#out').innerHTML=`খরচ বাদে: <b>${bn(net)}</b><br>${esc(s.a)}: <b>${bn(a+due)}</b><br>${esc(s.b)}: <b>${bn(b-due)}</b><div class="mut">হিসাব: খরচ বাদ → ভাগ → যার যার ভাগে ট্যাক্স → বকেয়া সমন্বয়। আপনাদের নিয়ম আলাদা হলে বলবেন।</div>`}
window.sp=(k,v)=>{db.split[k]=v;save();calc()};
function render(tab){const m=$('#m');
  if(tab==='tx'){const list=db.tx.filter(t=>t.date.startsWith(mon));const tot=k=>list.filter(t=>t.kind===k).reduce((a,t)=>a+t.amount,0);
    m.innerHTML=`<div class="card"><input type="month" value="${mon}" onchange="setMon(this.value)"><p>আয় ${bn(tot('আয়'))} · খরচ ${bn(tot('খরচ'))} · <b>বাকি ${bn(tot('আয়')-tot('খরচ'))}</b></p><p class="mut">ধার দিয়েছি ${bn(tot('ধার দিলাম'))} · ধার নিয়েছি ${bn(tot('ধার নিলাম'))}</p></div><div class="card"><select id="k">${['খরচ','আয়','ধার দিলাম','ধার নিলাম'].map(k=>`<option>${k}</option>`).join('')}</select><label>বিবরণ</label><input id="d"><label>টাকা</label><input id="a" type="number" min="0"><label>ব্যক্তি (ঐচ্ছিক)</label><input id="w"><label>তারিখ</label><input id="dt" type="date" value="${today()}"><div class="row"><button class="pri" onclick="addTx()">যোগ করুন</button></div></div><div class="card"><table>${list.slice().sort((a,b)=>b.date.localeCompare(a.date)).map(t=>`<tr><td>${t.date.slice(5)}</td><td>${esc(t.kind)}: ${esc(t.desc)} ${esc(t.who)}</td><td>${bn(t.amount)}</td><td><button class="bad" onclick="delTx('${t.id}')">✕</button></td></tr>`).join('')}</table><div class="row"><button onclick="csv()">সব হিসাব CSV নামান</button></div></div>`}
  if(tab==='split'){const s=db.split;const f=(k,t,type='number')=>`<label>${t}</label><input type="${type}" value="${esc(s[k])}" oninput="sp('${k}',this.value)">`;
    m.innerHTML=`<div class="card">${f('a','প্রথম জনের নাম','text')}${f('b','দ্বিতীয় জনের নাম','text')}${f('income','মোট আয়')}${f('cost','শেয়ার করা খরচ')}${f('pct','প্রথম জনের ভাগ (%)')}${f('taxA','প্রথম জনের ট্যাক্স (%)')}${f('taxB','দ্বিতীয় জনের ট্যাক্স (%)')}${f('due','দ্বিতীয় জনের কাছে প্রথম জনের বকেয়া')}</div><div class="card" id="out"></div>`;calc()}
  if(tab==='b')m.innerHTML=backupCard(KEY,()=>db,d=>{db=Object.assign(blank(),d);save();show('tx')});
}
const show=tabs([['tx','খাতা'],['split','ভাগ হিসাব'],['b','ব্যাকআপ']],render);
