// A small list manager: each section is a form plus a searchable list with totals.
function crudApp(key,sections){
  const blank=()=>Object.fromEntries(sections.map(s=>[s.id,[]]));
  let db=Store.load(key,blank()),editing=null,q='',current=sections[0].id;
  const m=$('#m'),save=()=>Store.save(key,db),sec=()=>sections.find(s=>s.id===current);
  const show1=(f,v)=>f.type==='number'&&v!==''?bn(v):esc(v);
  function rows(){const s=sec();const list=db[s.id].filter(r=>Object.values(r).join(' ').toLowerCase().includes(q.toLowerCase()));
    const d=s.fields.find(f=>f.type==='date');if(d)list.sort((a,b)=>String(a[d.k]).localeCompare(String(b[d.k])));
    return list.map(r=>`<div class="card">${s.fields.filter(f=>r[f.k]!==''&&r[f.k]!=null).map((f,i)=>i?`<div class="mut">${f.t}: ${show1(f,r[f.k])}</div>`:`<b>${show1(f,r[f.k])}</b>`).join('')}<div class="row"><button data-a="edit" data-i="${esc(r.id)}">বদলান</button><button class="bad" data-a="del" data-i="${esc(r.id)}">মুছুন</button></div></div>`).join('')||'<div class="card">এখনো কিছু নেই।</div>'}
  function render(tab){
    if(tab==='_b'){m.innerHTML=backupCard(key,()=>db,d=>{db=Object.assign(blank(),d);save();show(sections[0].id)});return}
    if(tab!==current){editing=null;q=''}
    current=tab;const s=sec(),r=db[s.id].find(x=>x.id===editing)||{};
    m.innerHTML=(s.summary?`<div class="card">${s.summary(db)}</div>`:'')+`<form class="card" id="f">${s.fields.map(f=>{const v=r[f.k]??(f.type==='date'?today():'');
      return `<label>${f.t}</label>`+(f.options?`<select name="${f.k}">${f.options.map(o=>`<option ${o===v?'selected':''}>${o}</option>`).join('')}</select>`:`<input name="${f.k}" type="${f.type||'text'}" ${f.type==='number'?'step="any"':''} value="${esc(v)}">`)}).join('')}<div class="row"><button class="pri">${editing?'পরিবর্তন সেভ':'যোগ করুন'}</button></div></form><div class="card"><input id="q" placeholder="খুঁজুন" value="${esc(q)}"></div><div id="rows">${rows()}</div>`;
    $('#q').oninput=e=>{q=e.target.value;$('#rows').innerHTML=rows()};
    $('#f').onsubmit=e=>{e.preventDefault();const o=Object.fromEntries(new FormData(e.target));
      if(!String(o[s.fields[0].k]).trim())return alert(s.fields[0].t+' দিন');
      const i=db[s.id].findIndex(x=>x.id===editing);if(i<0)db[s.id].push({id:uid(),...o});else db[s.id][i]={id:editing,...o};editing=null;save();show()};
  }
  m.addEventListener('click',e=>{const {a,i}=e.target.dataset;if(!a)return;
    if(a==='edit'){editing=i;render(current);scrollTo(0,0)}
    if(a==='del'&&confirm('মুছে ফেলবেন?')){db[current]=db[current].filter(r=>r.id!==i);save();show()}});
  const show=tabs([...sections.map(s=>[s.id,s.title]),['_b','ব্যাকআপ']],render);
}
const total=(list,k,filter=()=>true)=>list.filter(filter).reduce((a,r)=>a+(+r[k]||0),0);
