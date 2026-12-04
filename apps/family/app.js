const KEY='family';let db=Store.load(KEY,{people:[],notes:''});const save=()=>Store.save(KEY,db);
const tel=n=>String(n).replace(/[^0-9+]/g,'');
const smsHelp=n=>`sms:${tel(n)}?body=${encodeURIComponent('আমার সাহায্য দরকার। দয়া করে ফোন করুন।')}`;
window.addP=()=>{const name=$('#n').value.trim(),phone=tel($('#p').value);if(!name||!phone)return alert('নাম ও নম্বর দিন');const f=$('#ph').files[0];
  const done=photo=>{db.people.push({id:uid(),name,phone,photo});save();show('call')};
  if(!f)return done('');const img=new Image();img.onload=()=>{const c=document.createElement('canvas'),s=Math.min(img.width,img.height);c.width=c.height=240;c.getContext('2d').drawImage(img,(img.width-s)/2,(img.height-s)/2,s,s,0,0,240,240);done(c.toDataURL('image/jpeg',.8))};img.onerror=()=>done('');img.src=URL.createObjectURL(f)};
window.delP=id=>{if(confirm('মুছবেন?')){db.people=db.people.filter(p=>p.id!==id);save();show()}};
window.saveNotes=v=>{db.notes=v;save()};
function render(tab){const m=$('#m');
  if(tab==='call')m.innerHTML=(db.people[0]?`<a class="card" style="display:block;text-align:center;font-size:28px;background:var(--bad);color:#fff;text-decoration:none" href="tel:${tel(db.people[0].phone)}">🆘 সাহায্য: ${esc(db.people[0].name)}</a>`:'<div class="card">"যোগ" ট্যাবে প্রথমে যাকে বিপদে ফোন করবেন তাকে যোগ করুন।</div>')+db.people.map(p=>`<div class="card" style="text-align:center">${/^data:image\/jpeg;base64,[A-Za-z0-9+/=]+$/.test(p.photo)?`<img src="${p.photo}" alt="" style="width:140px;height:140px;border-radius:50%">`:''}<div class="big">${esc(p.name)}</div><div class="row" style="justify-content:center"><a href="tel:${tel(p.phone)}"><button class="pri" style="font-size:24px">📞 কল</button></a><a href="${smsHelp(p.phone)}"><button style="font-size:24px">✉️ বার্তা</button></a></div></div>`).join('');
  if(tab==='card')m.innerHTML=`<div class="card"><b>জরুরি তথ্য</b><p class="mut">ঠিকানা, ডাক্তার, হাসপাতাল ইত্যাদি। ইন্টারনেট ছাড়াই দেখা যাবে।</p><textarea rows="10" style="font-size:19px" oninput="saveNotes(this.value)">${esc(db.notes)}</textarea></div>`;
  if(tab==='add')m.innerHTML=`<div class="card"><label>নাম / সম্পর্ক</label><input id="n"><label>ফোন নম্বর</label><input id="p" type="tel"><label>ছবি (ঐচ্ছিক)</label><input id="ph" type="file" accept="image/*"><div class="row"><button class="pri" onclick="addP()">যোগ করুন</button></div></div><div class="card"><table>${db.people.map(p=>`<tr><td>${esc(p.name)}</td><td>${esc(p.phone)}</td><td><button class="bad" onclick="delP('${p.id}')">✕</button></td></tr>`).join('')}</table></div>`+backupCard(KEY,()=>db,d=>{db={people:d.people||[],notes:d.notes||''};save();show('call')});
}
const show=tabs([['call','কল'],['card','জরুরি তথ্য'],['add','যোগ']],render);
