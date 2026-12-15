/* Mapa de Lima (OpenStreetMap + Leaflet) para la agenda y el mapa de RRPP.
   sdpMapa(elemento, datos): datos = {pucp:[lat,lng], contactos:[{nombre, cat, catTexto, lugar, horario, lat, lng}], eventos:[{nombre, sdp, dia, horario, lugar, cruce, lat, lng}]}
   Los textos vienen de la gente: siempre se escapan antes de ponerlos en el popup. */
(function (w) {
  'use strict';
  var COL = { RUEDA: '#3C68C4', ACADEMIA: '#8A5CC2', CENTRO_FEDERADO: '#2E8B6E', H_T: '#C08A2A', AUTORIDAD: '#6B6E82', PROVEEDOR: '#B04A8C', OTRO: '#6B6E82' };
  var EVENTO = '#D2462F', SDP = '#2B2E63';

  function esc(v) { return String(v == null ? '' : v).replace(/[&<>"']/g, function (c) { return { '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]; }); }
  function linea(t) { return t ? '<div>' + esc(t) + '</div>' : ''; }

  w.sdpMapa = function (el, D) {
    if (!el || !w.L) return null;
    var map = L.map(el, { scrollWheelZoom: false }).setView(D.pucp, 12);
    L.tileLayer('https://tile.openstreetmap.org/{z}/{x}/{y}.png', {
      maxZoom: 19, referrerPolicy: 'strict-origin-when-cross-origin',
      attribution: '&copy; <a href="https://www.openstreetmap.org/copyright" target="_blank" rel="noopener">OpenStreetMap</a>'
    }).addTo(map);
    var puntos = [];

    (D.contactos || []).forEach(function (c) {
      var m = L.circleMarker([c.lat, c.lng], { radius: 8, color: '#fff', weight: 2, fillColor: COL[c.cat] || COL.OTRO, fillOpacity: 1 })
        .bindPopup('<b>' + esc(c.nombre) + '</b>' + linea(c.catTexto) + linea(c.lugar) + linea(c.horario));
      m.addTo(map); puntos.push([c.lat, c.lng]);
    });

    // eventos: los que caen en el mismo punto se juntan en un solo popup (ej. todo lo de SDP en la PUCP)
    var grupos = {};
    (D.eventos || []).forEach(function (e) {
      var k = e.lat.toFixed(5) + ',' + e.lng.toFixed(5);
      (grupos[k] = grupos[k] || []).push(e);
    });
    Object.keys(grupos).forEach(function (k) {
      var es = grupos[k], e0 = es[0], todosSdp = es.every(function (e) { return e.sdp; }), cruce = es.some(function (e) { return e.cruce; });
      var html = es.map(function (e) {
        return '<div class="mapa-ev"><b>' + esc(e.nombre) + '</b>' + linea(e.dia + ' · ' + e.horario) + linea(e.lugar) + (e.cruce ? '<div class="mapa-cruce">⚠ Se cruza con otro evento</div>' : '') + '</div>';
      }).join('');
      L.circleMarker([e0.lat, e0.lng], { radius: todosSdp ? 11 : 10, color: cruce ? '#F2C94C' : '#fff', weight: cruce ? 4 : 2,
        fillColor: todosSdp ? SDP : EVENTO, fillOpacity: 1 }).bindPopup(html).addTo(map);
      puntos.push([e0.lat, e0.lng]);
    });

    if (puntos.length > 1) map.fitBounds(puntos, { padding: [30, 30], maxZoom: 15 });
    else if (puntos.length === 1) map.setView(puntos[0], 14);
    // la rueda del mouse no hace zoom hasta que se hace clic en el mapa (para no atrapar el scroll de la página)
    map.on('click', function () { map.scrollWheelZoom.enable(); });
    map.on('mouseout', function () { map.scrollWheelZoom.disable(); });
    return map;
  };
})(window);
