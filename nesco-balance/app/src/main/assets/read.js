(function () {
  var cust = '__CUST__';
  var out = { state: 'other' };
  try {
    var body = document.body ? document.body.innerText : '';
    var node = null;
    var w = document.createTreeWalker(document.body, NodeFilter.SHOW_TEXT);
    while (w.nextNode()) {
      if (w.currentNode.nodeValue.indexOf('অবশিষ্ট ব্যালেন্স') > -1) { node = w.currentNode; break; }
    }
    var all = document.querySelectorAll('input');
    var matched = false;
    for (var k = 0; k < all.length; k++) {
      if (all[k].disabled && (all[k].value || '').trim() === cust) { matched = true; break; }
    }
    if (node && matched) {
      var bal = '', asOf = '';
      for (var i = 0; i < all.length; i++) {
        if (node.compareDocumentPosition(all[i]) & Node.DOCUMENT_POSITION_FOLLOWING) {
          bal = (all[i].value || '').trim();
          break;
        }
      }
      var m = body.match(/(\d{1,2} [A-Za-z]+ \d{4} \d{1,2}:\d{2}:\d{2} [AP]M)/);
      if (m) asOf = m[1].trim();
      var d = body.match(/বিল\s*([\d,]+\.\d{2})\s*টাকা/);
      var rows = document.querySelectorAll('table tbody tr');
      var last = null;
      for (var j = 0; j < rows.length; j++) {
        var c = rows[j].querySelectorAll('td');
        if (c.length >= 14) {
          last = {
            paidDebt: c[7].innerText.trim(),
            amount: c[10].innerText.trim(),
            units: c[11].innerText.trim(),
            date: c[13].innerText.trim()
          };
          break;
        }
      }
      out = { state: 'result', balance: bal, asOf: asOf, dues: d ? d[1] : '', last: last };
    } else if (document.getElementById('cust_no')) {
      out.state = 'form';
    }
  } catch (e) {
    out = { state: 'other', error: String(e) };
  }
  return JSON.stringify(out);
})();
