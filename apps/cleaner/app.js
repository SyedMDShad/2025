const m=$('#m');let groups=[],big=[],handles=new Map(),sel=new Set(),busy='';
const size=b=>b>1073741824?bn(b/1073741824)+' GB':b>1048576?bn(b/1048576)+' MB':bn(b/1024)+' KB';
const canDirPick=!!window.showDirectoryPicker;
function view(){
  m.innerHTML=`<div class="card"><label>কত MB-এর বেশি হলে "বড় ফাইল"</label><input id="min" type="number" value="${localStorage.getItem('shad.minmb')||50}">
  <div class="row">${Native?'<button class="pri" onclick="scanNative()">ফোন স্ক্যান করুন</button>':canDirPick?'<button class="pri" onclick="pickDir()">ফোল্ডার বেছে স্ক্যান</button>':'<input type="file" webkitdirectory multiple onchange="fromInput(this.files)">'}</div>
  <p class="mut">${Native?'ডুপ্লিকেট মানে ফাইলের ভেতরের তথ্য হুবহু এক।':canDirPick?'ডিলিট করলে ফাইল রিসাইকেল বিনে যায় না, স্থায়ীভাবে মুছে যায়।':'এই ব্রাউজার থেকে ডিলিট করা যায় না, শুধু তালিকা পাবেন।'}</p><div id="busy">${esc(busy)}</div></div>`+
  (groups.length?`<div class="card"><b>ডুপ্লিকেট</b> · খালি করা সম্ভব ${size(groups.reduce((a,g)=>a+g[0].size*(g.length-1),0))}<div class="row"><button onclick="autoSelect()">প্রতিটির একটি রেখে বাকিগুলো বাছুন</button></div></div>`+groups.slice(0,200).map(g=>`<div class="card">${g.map(row).join('')}</div>`).join(''):'')+
  (big.length?`<div class="card"><b>বড় ফাইল</b>${big.slice(0,200).map(row).join('')}</div>`:'')+
  (groups.length||big.length?`<div class="card" style="position:sticky;bottom:0"><span id="count"></span><div class="row">${Native||canDirPick?'<button class="bad" onclick="del()">বাছাই করা ফাইল মুছুন</button>':''}<button onclick="exportList()">তালিকা নামান</button></div></div>`:'');
  count();
}
const row=f=>`<label style="display:flex;gap:8px;word-break:break-all"><input type="checkbox" ${sel.has(f.path)?'checked':''} data-p="${esc(f.path)}" onchange="tick(this)"><span>${esc(f.path)} <b>(${size(f.size)})</b></span></label>`;
const all=()=>new Map([...groups.flat(),...big].map(f=>[f.path,f]));
function count(){const a=all(),c=$('#count');if(c)c.textContent=`বাছাই: ${bn(sel.size)}টি, ${size([...sel].reduce((s,p)=>s+(a.get(p)?.size||0),0))}`}
window.tick=e=>{e.checked?sel.add(e.dataset.p):sel.delete(e.dataset.p);count()};
window.autoSelect=()=>{groups.forEach(g=>g.slice(1).forEach(f=>sel.add(f.path)));view()};
window.exportList=()=>saveFile('storage-report.txt','ডুপ্লিকেট\n'+groups.map(g=>g.map(f=>f.path).join('\n')).join('\n\n')+'\n\nবড় ফাইল\n'+big.map(f=>f.path+'\t'+f.size).join('\n'),'text/plain');
function status(t){busy=t;const b=$('#busy');if(b)b.textContent=t}
function minBytes(){const v=+$('#min').value||50;localStorage.setItem('shad.minmb',v);return v*1048576}
// Native (APK)
window.scanNative=()=>{if(!Native.hasStorage()){alert('"All files access" অনুমতি দিন, তারপর ফিরে এসে আবার স্ক্যান চাপুন।');Native.askStorage();return}const min=minBytes();status('স্ক্যান চলছে…');Native.scan(String(min))};
window.onScanProgress=t=>status(t);
window.onScan=r=>{groups=r.groups;big=r.big;sel.clear();busy=`শেষ: ${bn(r.total)}টি ফাইল দেখা হয়েছে`;view()};
window.onDeleted=r=>{drop(new Set(r.deleted));busy=`মোছা হয়েছে ${bn(r.deleted.length)}টি`+(r.failed?`, পারা যায়নি ${bn(r.failed)}টি`:'');view()};
// Browser
async function walk(dir,prefix,out){for await(const [name,h] of dir.entries()){const p=prefix+name;if(h.kind==='directory'){if(!name.startsWith('.'))await walk(h,p+'/',out)}else{const file=await h.getFile();out.push({path:p,size:file.size,file});handles.set(p,{dir,name})}}}
window.pickDir=async()=>{try{const d=await showDirectoryPicker({mode:'readwrite'});handles=new Map();const min=minBytes();status('ফাইল পড়া হচ্ছে…');const out=[];await walk(d,'',out);await analyze(out,min)}catch(e){if(e.name!=='AbortError')status('সমস্যা: '+e.message)}};
window.fromInput=list=>analyze([...list].map(f=>({path:f.webkitRelativePath||f.name,size:f.size,file:f})),minBytes());
async function analyze(files,min){
  const bySize={};files.forEach(f=>{if(f.size)(bySize[f.size]=bySize[f.size]||[]).push(f)});
  const found={};let n=0,skipped=0;
  for(const g of Object.values(bySize).filter(g=>g.length>1))for(const f of g){
    status(`মিলিয়ে দেখা হচ্ছে: ${bn(++n)}`);
    if(f.size>300*1048576){skipped++;continue}
    try{const h=await crypto.subtle.digest('SHA-256',await f.file.arrayBuffer());const k=f.size+':'+[...new Uint8Array(h)].map(x=>x.toString(16).padStart(2,'0')).join('');(found[k]=found[k]||[]).push(f)}catch(e){skipped++}
  }
  groups=Object.values(found).filter(g=>g.length>1).map(g=>g.map(({path,size})=>({path,size}))).sort((a,b)=>b[0].size*(b.length-1)-a[0].size*(a.length-1));
  big=files.filter(f=>f.size>=min).sort((a,b)=>b.size-a.size).map(({path,size})=>({path,size}));
  sel.clear();busy=`শেষ: ${bn(files.length)}টি ফাইল`+(skipped?`; ${bn(skipped)}টি খুব বড় বা পড়া যায়নি, তাই মেলানো হয়নি`:'');view();
}
function drop(done){big=big.filter(f=>!done.has(f.path));groups=groups.map(g=>g.filter(f=>!done.has(f.path))).filter(g=>g.length>1);done.forEach(p=>sel.delete(p))}
window.del=async()=>{
  if(!sel.size)return alert('আগে ফাইল বাছুন');
  const whole=groups.filter(g=>g.every(f=>sel.has(f.path))).length;
  if(!confirm(`${sel.size}টি ফাইল স্থায়ীভাবে মুছবেন? ফেরত আনা যাবে না।`+(whole?`\nসতর্কতা: ${whole}টি গ্রুপের সব কপিই বাছা আছে।`:'')))return;
  if(Native)return Native.deleteFiles(JSON.stringify([...sel]));
  const done=new Set();let failed=0;for(const p of sel){try{const h=handles.get(p);await h.dir.removeEntry(h.name);done.add(p)}catch(e){failed++}}
  window.onDeleted({deleted:[...done],failed});
};
document.querySelector('nav').remove();view();
