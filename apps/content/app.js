crudApp('content',[
 {id:'videos',title:'ভিডিও',fields:[{k:'title',t:'শিরোনাম'},{k:'page',t:'পেজ'},{k:'date',t:'পোস্টের তারিখ',type:'date'},{k:'stage',t:'ধাপ',options:['আইডিয়া','স্ক্রিপ্ট','শুট','এডিট','শিডিউল','পোস্ট হয়েছে']},{k:'who',t:'দায়িত্বে'},{k:'link',t:'লিংক',type:'url'},{k:'earn',t:'আয়',type:'number'}],
  summary:db=>`বাকি: <b>${bn(db.videos.filter(v=>v.stage!=='পোস্ট হয়েছে').length)}</b> · আজ পোস্টের তারিখ: <b>${bn(db.videos.filter(v=>v.date===today()).length)}</b> · মোট আয় ${bn(total(db.videos,'earn'))}`},
 {id:'topics',title:'টপিক ব্যাংক',fields:[{k:'topic',t:'টপিক'},{k:'hook',t:'হুক লাইন'},{k:'used',t:'অবস্থা',options:['ব্যবহার হয়নি','ব্যবহার হয়েছে']}]}
]);
