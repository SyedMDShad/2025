crudApp('mahfil',[
 {id:'speakers',title:'বক্তা',fields:[{k:'name',t:'বক্তার নাম'},{k:'date',t:'তারিখ',type:'date'},{k:'time',t:'সময়',type:'time'},{k:'topic',t:'বিষয়'},{k:'phone',t:'মোবাইল',type:'tel'},{k:'status',t:'অবস্থা',options:['কথা চলছে','নিশ্চিত','আসতে পারবেন না']},{k:'hadia',t:'হাদিয়া ও যাতায়াত',type:'number'}],
  summary:db=>`নিশ্চিত বক্তা: <b>${bn(db.speakers.filter(r=>r.status==='নিশ্চিত').length)}</b> জন`},
 {id:'money',title:'চাঁদা ও খরচ',fields:[{k:'name',t:'দাতার নাম / খরচের বিবরণ'},{k:'kind',t:'ধরন',options:['চাঁদা পেয়েছি','ওয়াদা (বাকি)','খরচ']},{k:'amount',t:'টাকা',type:'number'},{k:'date',t:'তারিখ',type:'date'}],
  summary:db=>{const i=total(db.money,'amount',r=>r.kind==='চাঁদা পেয়েছি'),o=total(db.money,'amount',r=>r.kind==='খরচ');return `জমা ${bn(i)} · খরচ ${bn(o)} · <b>হাতে ${bn(i-o)}</b><br>ওয়াদা বাকি ${bn(total(db.money,'amount',r=>r.kind==='ওয়াদা (বাকি)'))}`}},
 {id:'tasks',title:'দায়িত্ব',fields:[{k:'work',t:'কাজ'},{k:'person',t:'দায়িত্বে'},{k:'date',t:'শেষ তারিখ',type:'date'},{k:'status',t:'অবস্থা',options:['বাকি','চলছে','শেষ']}],
  summary:db=>`বাকি কাজ: <b>${bn(db.tasks.filter(r=>r.status!=='শেষ').length)}</b>`}
]);
