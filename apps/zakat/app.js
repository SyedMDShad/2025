const KEY='zakat';let db=Store.load(KEY,{z:{},q:{price:'',extra:'',meat:'',kind:'cow',people:[]}});
const save=()=>Store.save(KEY,db);
const GOLD_G=87.48,SILVER_G=612.36;
const F=[['cash','নগদ ও ব্যাংকে জমা'],['goldValue','সোনার বর্তমান বাজারমূল্য'],['silverValue','রুপার বর্তমান বাজারমূল্য'],['goods','ব্যবসার পণ্য (বিক্রয়মূল্য)'],['recv','পাওনা টাকা (পাওয়ার আশা আছে)'],['other','অন্য যাকাতযোগ্য সম্পদ'],['debt','বাদ: এখনই পরিশোধযোগ্য ঋণ']];
const n=v=>Math.max(0,+v||0);
function zcalc(){
  const z=db.z;const net=F.slice(0,6).reduce((s,[k])=>s+n(z[k]),0)-n(z.debt);
  const basis=z.basis||'silver';const price=n(basis==='gold'?z.goldGram:z.silverGram);const nisab=price*(basis==='gold'?GOLD_G:SILVER_G);
  $('#zout').innerHTML=!price?'<span class="mut">নিসাব বের করতে প্রতি গ্রামের দাম দিন।</span>':`নিট সম্পদ: <b>${bn(net)}</b> টাকা<br>নিসাব: <b>${bn(nisab)}</b> টাকা<div class="big">${net>=nisab?'যাকাত: '+bn(net*0.025)+' টাকা':'নিসাব পূর্ণ হয়নি'}</div>`;
}
window.zset=(k,v)=>{db.z[k]=v;save();zcalc()};
const MAX={cow:7,camel:7,goat:1};
function qcalc(){
  const q=db.q;const shares=q.people.reduce((s,p)=>s+n(p.shares),0);const total=n(q.price)+n(q.extra);const per=shares?total/shares:0;
  const warn=shares>MAX[q.kind]?`<div class="bad">এই পশুতে সর্বোচ্চ ${bn(MAX[q.kind])} ভাগ। এখন ${bn(shares)} ভাগ।</div>`:'';
  $('#qout').innerHTML=warn+`মোট খরচ: <b>${bn(total)}</b> · মোট ভাগ: <b>${bn(shares)}</b> · প্রতি ভাগ: <b>${bn(per)}</b>
  <table><tr><th>নাম</th><th>ভাগ</th><th>দেবেন</th><th>দিয়েছেন</th><th>বাকি/ফেরত</th><th>গোশত (কেজি)</th></tr>${q.people.map(p=>{const due=per*n(p.shares),bal=due-n(p.paid);return `<tr><td>${esc(p.name)}</td><td>${bn(p.shares)}</td><td>${bn(due)}</td><td>${bn(p.paid)}</td><td>${bal>0.005?'বাকি '+bn(bal):bal<-0.005?'ফেরত '+bn(-bal):'শোধ'}</td><td>${n(q.meat)&&shares?bn(n(q.meat)*n(p.shares)/shares):'-'}</td></tr>`}).join('')}</table>`;
}
window.qset=(k,v)=>{db.q[k]=v;save();qcalc()};
window.pset=(i,k,v)=>{db.q.people[i][k]=v;save();qcalc()};
window.padd=()=>{db.q.people.push({name:'',shares:1,paid:''});save();show()};
window.pdel=i=>{db.q.people.splice(i,1);save();show()};
const num=(label,val,on)=>`<label>${label}</label><input type="number" inputmode="decimal" min="0" value="${esc(val)}" oninput="${on}">`;
function render(tab){
  const m=$('#m');
  if(tab==='z'){const z=db.z;
    m.innerHTML=`<div class="card">${num('সোনার দাম (প্রতি গ্রাম, টাকা)',z.goldGram,"zset('goldGram',this.value)")}${num('রুপার দাম (প্রতি গ্রাম, টাকা)',z.silverGram,"zset('silverGram',this.value)")}
    <label>নিসাব কোনটি ধরে</label><select onchange="zset('basis',this.value)"><option value="silver">রুপা (৬১২.৩৬ গ্রাম)</option><option value="gold" ${z.basis==='gold'?'selected':''}>সোনা (৮৭.৪৮ গ্রাম)</option></select></div>
    <div class="card">${F.map(([k,t])=>num(t,z[k],`zset('${k}',this.value)`)).join('')}</div><div class="card" id="zout"></div>
    <div class="card mut">নিসাব পরিমাণ সম্পদে চান্দ্র এক বছর পূর্ণ হলে ২.৫% হিসাব করা হয়েছে। কোন সম্পদ ও ঋণ ধরা হবে, এবং কোন নিসাব প্রযোজ্য, তা আপনার আলেমের কাছে নিশ্চিত করুন।</div>`;zcalc()}
  if(tab==='q'){const q=db.q;
    m.innerHTML=`<div class="card"><label>পশু</label><select onchange="qset('kind',this.value)">${[['cow','গরু/মহিষ'],['camel','উট'],['goat','ছাগল/ভেড়া']].map(([k,t])=>`<option value="${k}" ${q.kind===k?'selected':''}>${t}</option>`).join('')}</select>
    ${num('পশুর দাম',q.price,"qset('price',this.value)")}${num('অন্য খরচ (পরিবহন, খাবার ইত্যাদি)',q.extra,"qset('extra',this.value)")}${num('মোট গোশত, কেজি (পরে দিতে পারেন)',q.meat,"qset('meat',this.value)")}</div>
    <div class="card"><b>অংশীদার</b>${q.people.map((p,i)=>`<div class="row"><input class="grow" placeholder="নাম" value="${esc(p.name)}" oninput="pset(${i},'name',this.value)"><input style="width:70px" type="number" min="1" title="ভাগ" value="${esc(p.shares)}" oninput="pset(${i},'shares',this.value)"><input style="width:110px" type="number" placeholder="জমা" value="${esc(p.paid)}" oninput="pset(${i},'paid',this.value)"><button class="bad" onclick="pdel(${i})">✕</button></div>`).join('')}<div class="row"><button class="pri" onclick="padd()">অংশীদার যোগ</button></div></div>
    <div class="card" id="qout" style="overflow-x:auto"></div><div class="card mut">গোশত অনুমান করে নয়, ওজন করে ভাগ করুন।</div>`;qcalc()}
  if(tab==='b')m.innerHTML=backupCard(KEY,()=>db,d=>{db=Object.assign({z:{},q:{kind:'cow',people:[]}},d);save();show('z')});
}
const show=tabs([['z','যাকাত'],['q','কুরবানি ভাগ'],['b','ব্যাকআপ']],render);
