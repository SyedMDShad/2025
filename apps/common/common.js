// Shared helpers: storage, escaping, tabs, backup, Android bridge, credit footer.
const $=s=>document.querySelector(s);
const esc=s=>String(s??'').replace(/[&<>"']/g,c=>({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'}[c]));
const uid=()=>Date.now().toString(36)+Math.random().toString(36).slice(2,6);
const bn=n=>Number(n||0).toLocaleString('bn-BD',{maximumFractionDigits:2});
const today=()=>{const d=new Date();return new Date(d-d.getTimezoneOffset()*6e4).toISOString().slice(0,10)};
const Store={
  load(k,d){try{const v=localStorage.getItem('shad.'+k);return v?Object.assign(d,JSON.parse(v)):d}catch(e){return d}},
  save(k,v){try{localStorage.setItem('shad.'+k,JSON.stringify(v))}catch(e){alert('ডেটা সেভ করা যায়নি: '+e.message)}}
};
const Native=window.Android||null;
function saveFile(name,text,type='application/json'){
  if(Native&&Native.saveFile){Native.saveFile(name,text);return}
  const a=document.createElement('a');a.href=URL.createObjectURL(new Blob([text],{type}));a.download=name;a.click();
}
function printPage(){Native&&Native.print?Native.print():window.print()}
// Accept only a backup made by this app, with the same list/object shape.
function unwrap(key,cur,raw){
  const d=raw&&raw.app?(raw.app===key?raw.data:null):raw;
  const kind=v=>Array.isArray(v)?'array':v===null?'null':typeof v;
  if(!d||kind(d)!=='object')throw 0;
  const shared=Object.keys(cur).filter(k=>k in d);
  if(!shared.length||shared.some(k=>kind(d[k])!==kind(cur[k])))throw 0;
  if(!(raw&&raw.app)&&Object.keys(cur).some(k=>k!=='marks'&&!(k in d)))throw 0;
  return d;
}
function backupCard(key,get,set){
  window.__backup=()=>saveFile(key+'-backup-'+today()+'.json',JSON.stringify({app:key,data:get()}));
  window.__restore=f=>{if(!f)return;const r=new FileReader();r.onload=()=>{try{const d=unwrap(key,get(),JSON.parse(r.result));if(confirm('বর্তমান ডেটা মুছে ব্যাকআপ বসানো হবে। ঠিক আছে?'))set(d)}catch(e){alert('ফাইলটি সঠিক ব্যাকআপ নয়')}};r.readAsText(f)};
  return `<div class="card noprint"><b>ব্যাকআপ</b><p class="mut">ডেটা শুধু এই ডিভাইসে থাকে। নিয়মিত ব্যাকআপ রাখুন।</p><div class="row"><button onclick="__backup()">ব্যাকআপ নিন</button></div><label>ব্যাকআপ ফেরত আনুন</label><input type="file" accept=".json,application/json" onchange="__restore(this.files[0])"></div>`;
}
function tabs(list,render){
  let cur=list[0][0];const nav=$('nav');
  function show(id){cur=id||cur;nav.innerHTML=list.map(([i,t])=>`<button class="${i===cur?'on':''}" data-t="${i}">${t}</button>`).join('');render(cur)}
  nav.onclick=e=>{const t=e.target.dataset.t;if(t)show(t)};
  show();return show;
}
addEventListener('DOMContentLoaded',()=>{
  const f=document.createElement('footer');
  f.textContent='Developed by Syed MD Shad / Shad.Linux@Gmail.Com / +8801756684429';
  document.body.appendChild(f);
});
