(function () {
  var f = document.getElementById('cust_no');
  var b = document.getElementById('recharge_hist_button');
  if (!f || !b) return 'noform';
  f.value = '__CUST__';
  b.click();
  return 'ok';
})();
