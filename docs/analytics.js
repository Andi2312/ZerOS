/* ZerOS — статистика сайта.
 *
 * GoatCounter: код сайта — это часть адреса до .goatcounter.com
 * (например, для https://zerosos.goatcounter.com код — "zerosos").
 * Пока код пустой, счётчик не подключается и никаких запросов нет.
 */
(function () {
  var code = '';

  if (!code) return;

  var s = document.createElement('script');
  s.async = true;
  s.src = 'https://gc.zgo.at/count.js';
  s.setAttribute('data-goatcounter', 'https://' + code + '.goatcounter.com/count');
  document.head.appendChild(s);
})();
