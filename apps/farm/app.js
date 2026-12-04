crudApp('farm',[
 {id:'animals',title:'পশু',fields:[{k:'tag',t:'নাম বা ট্যাগ'},{k:'kind',t:'ধরন',options:['গরু','ছাগল','হাঁস','মুরগি','অন্যান্য']},{k:'count',t:'সংখ্যা',type:'number'},{k:'date',t:'কেনার তারিখ',type:'date'},{k:'price',t:'কেনা দাম',type:'number'},{k:'weight',t:'ওজন (কেজি)',type:'number'},{k:'note',t:'নোট'}]},
 {id:'money',title:'খরচ ও আয়',fields:[{k:'desc',t:'বিবরণ'},{k:'kind',t:'ধরন',options:['খাবার','চিকিৎসা','অন্য খরচ','দুধ/ডিম বিক্রি','পশু বিক্রি']},{k:'amount',t:'টাকা',type:'number'},{k:'date',t:'তারিখ',type:'date'}],
  summary:db=>{const inc=r=>r.kind.includes('বিক্রি');const i=total(db.money,'amount',inc),o=total(db.money,'amount',r=>!inc(r)),buy=total(db.animals,'price');return `আয় ${bn(i)} · চালানোর খরচ ${bn(o)} · পশু কেনা ${bn(buy)}<br><b>এখন পর্যন্ত আয় − সব খরচ: ${bn(i-o-buy)}</b><div class="mut">হাতে থাকা পশুর বর্তমান দাম এতে ধরা নেই।</div>`}},
 {id:'health',title:'টিকা ও চিকিৎসা',fields:[{k:'what',t:'টিকা / ওষুধ'},{k:'animal',t:'কোন পশু'},{k:'date',t:'তারিখ',type:'date'},{k:'next',t:'পরের তারিখ',type:'date'}],
  summary:()=>'টিকার সময়সূচি পশু চিকিৎসকের কাছ থেকে নিন।'}
]);
