crudApp('wiring',[
 {id:'points',title:'পয়েন্ট',fields:[{k:'name',t:'সুইচ / সকেট / লাইট'},{k:'room',t:'রুম (R1, R2, W1…)'},{k:'board',t:'কোন বোর্ডে'},{k:'breaker',t:'কোন ব্রেকার'},{k:'watt',t:'লোড (ওয়াট)',type:'number'},{k:'wire',t:'তারের সাইজ ও রং'},{k:'note',t:'তার কোন পথে গেছে'}],
  summary:db=>{const by={};db.points.forEach(p=>by[p.breaker||'অনির্ধারিত']=(by[p.breaker||'অনির্ধারিত']||0)+(+p.watt||0));return `<b>ব্রেকার অনুযায়ী লোড</b><br>${Object.entries(by).map(([k,v])=>`${esc(k)}: ${bn(v)} ওয়াট (২২০ ভোল্টে প্রায় ${bn(v/220)} অ্যাম্পিয়ার)`).join('<br>')||'—'}<div class="mut">আনুমানিক হিসাব। মোটর/এসি চালুর সময় বেশি টানে। তার ও ব্রেকারের সাইজ ইলেকট্রিশিয়ান দিয়ে নিশ্চিত করুন।</div>`}},
 {id:'devices',title:'যন্ত্র ও ওয়ারেন্টি',fields:[{k:'name',t:'যন্ত্রের নাম'},{k:'place',t:'কোথায়'},{k:'date',t:'কেনার তারিখ',type:'date'},{k:'warranty',t:'ওয়ারেন্টি শেষ',type:'date'},{k:'shop',t:'দোকান ও ফোন'},{k:'service',t:'সার্ভিসের ইতিহাস'}]}
]);
