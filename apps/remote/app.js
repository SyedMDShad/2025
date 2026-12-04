const KEY='remote';let db=Store.load(KEY,{url:location.protocol.startsWith('http')&&!location.host.endsWith('github.io')?location.origin:'',token:'',mac:''});
let path='';
const m=$('#m');
async function api(p,opt={}){
  const r=await fetch(db.url.replace(/\/+$/,'')+p,{...opt,headers:{'X-Token':db.token,...(opt.headers||{})}});
  if(!r.ok)throw new Error(r.status===401?'টোকেন ভুল':r.status===429?'অনেকবার ভুল চেষ্টা, কিছুক্ষণ পরে করুন':'ত্রুটি '+r.status);return r;
}
const fail=e=>{const o=$('#out');if(o)o.innerHTML=`<div class="card bad">সংযোগ হয়নি: ${esc(e.message)}</div>`};
const size=b=>b>1073741824?bn(b/1073741824)+' GB':bn(b/1048576)+' MB';
async function status(){try{const s=await(await api('/api/status')).json();$('#out').innerHTML=`<div class="card"><b>${esc(s.host)}</b> <span class="mut">${esc(s.os)}</span><p>ডিস্ক খালি: ${size(s.disk_free)} / ${size(s.disk_total)}</p><p>চালু আছে: ${s.uptime==null?'অজানা':bn(s.uptime/3600)+' ঘণ্টা'}</p></div>`}catch(e){fail(e)}}
async function files(){try{const r=await(await api('/api/list?path='+encodeURIComponent(path))).json();
  $('#out').innerHTML=`<div class="card"><div class="mut">/${esc(path)}</div>${path?'<div class="row"><button onclick="up()">⬅ উপরে</button></div>':''}<table>${r.items.map(i=>`<tr><td style="word-break:break-all">${i.dir?'📁':'📄'} ${esc(i.name)}</td><td>${i.dir?'':size(i.size)}</td><td><button data-n="${esc(i.name)}" onclick="${i.dir?'openDir':'get'}(this.dataset.n)">${i.dir?'খুলুন':'নামান'}</button></td></tr>`).join('')}</table></div>
  <div class="card"><label>এই ফোল্ডারে ফাইল পাঠান</label><input type="file" onchange="send(this.files[0])"></div>`}catch(e){fail(e)}}
const join=n=>path?path+'/'+n:n;
window.openDir=n=>{path=join(n);files()};
window.up=()=>{path=path.split('/').slice(0,-1).join('/');files()};
window.get=async n=>{try{const q='/api/file?path='+encodeURIComponent(join(n));
  if(Native&&Native.download)return Native.download(db.url.replace(/\/+$/,'')+q,db.token,n);
  const b=await(await api(q)).blob();const a=document.createElement('a');a.href=URL.createObjectURL(b);a.download=n;a.click()}catch(e){alert(e.message)}};
window.send=async f=>{if(!f)return;try{await api('/api/upload?path='+encodeURIComponent(join(f.name)),{method:'POST',body:f});files()}catch(e){alert('পাঠানো যায়নি: '+e.message)}};
window.power=async(a,label)=>{if(!confirm(`PC ${label} করবেন?`))return;try{await api('/api/power',{method:'POST',body:JSON.stringify({action:a})});alert('নির্দেশ পাঠানো হয়েছে')}catch(e){alert(e.message)}};
window.wake=()=>{if(!db.mac)return alert('সেটিংসে PC-র MAC ঠিকানা দিন');if(!Native||!Native.wol)return alert('PC চালু করা শুধু Android অ্যাপ থেকে সম্ভব');alert(Native.wol(db.mac)?'Wake সিগন্যাল পাঠানো হয়েছে':'পাঠানো যায়নি')};
window.saveCfg=()=>{db={url:$('#url').value.trim(),token:$('#token').value.trim(),mac:$('#mac').value.trim()};Store.save(KEY,db);show('status')};
function render(tab){
  if(tab==='set'){m.innerHTML=`<div class="card"><label>PC-র ঠিকানা</label><input id="url" placeholder="http://192.168.0.10:8765" value="${esc(db.url)}"><label>টোকেন (PC-তে সার্ভার চালালে দেখাবে)</label><input id="token" type="password" value="${esc(db.token)}"><label>MAC ঠিকানা (Wake-on-LAN, ঐচ্ছিক)</label><input id="mac" value="${esc(db.mac)}"><div class="row"><button class="pri" onclick="saveCfg()">সেভ</button></div><p class="mut">রাউটারে পোর্ট খুলে ইন্টারনেটে উন্মুক্ত করবেন না। বাইরে থেকে চাইলে Tailscale ব্যবহার করুন।</p></div>`;return}
  if(tab==='power'){m.innerHTML=`<div class="card"><div class="row"><button class="pri" onclick="wake()">চালু (Wake)</button><button onclick="power('lock','লক')">লক</button><button onclick="power('sleep','স্লিপ')">স্লিপ</button><button onclick="power('restart','রিস্টার্ট')">রিস্টার্ট</button><button class="bad" onclick="power('shutdown','বন্ধ')">শাটডাউন</button></div><p class="mut">Wake কাজ করতে PC-র BIOS/নেটওয়ার্কে Wake-on-LAN চালু থাকতে হবে এবং ফোন একই নেটওয়ার্কে থাকতে হবে।</p></div><div id="out"></div>`;return}
  m.innerHTML='<div id="out"><div class="card">লোড হচ্ছে…</div></div>';
  if(!db.url){$('#out').innerHTML='<div class="card">আগে "সেটিংস" ট্যাবে PC-র ঠিকানা ও টোকেন দিন।</div>';return}
  tab==='status'?status():files();
}
const show=tabs([['status','অবস্থা'],['files','ফাইল'],['power','পাওয়ার'],['set','সেটিংস']],render);
