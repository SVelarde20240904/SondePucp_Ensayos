<c:set var="titulo" value="Métricas de Comunica"/><c:set var="menu" value="Comunica"/>
<%@ include file="/WEB-INF/jsp/includes/top.jspf" %>
<section class="hero"><div class="titles"><span class="kicker">Team Comunica</span><h1>Métricas</h1>
  <p>Cuánto se publica, si sale a tiempo y cómo crecen las redes · desde el ${desdeTexto}</p></div>
  <span class="star"></span></section>
<c:set var="grupo" value="comunica"/><c:set var="sub" value="metricas"/><%@ include file="/WEB-INF/jsp/includes/subtabs.jspf" %>

<div class="inline">
  <c:forEach var="k" items="${[3, 6, 12]}"><a class="pill-link${meses == k ? ' on' : ''}" href="${ctx}/comunica/metricas?meses=${k}">Últimos ${k} meses</a></c:forEach>
</div>

<div class="grid-4">
  <div class="card stat"><b class="c-primary">${mx.publicadas}</b><span>publicaciones en el periodo</span></div>
  <div class="card stat"><b class="${empty mx.pctATiempo ? '' : (mx.pctATiempo ge 80 ? 'c-verde' : 'c-rojo')}">${empty mx.pctATiempo ? '—' : mx.pctATiempo.toString().concat('%')}</b>
    <span>a tiempo (${mx.aTiempo} de ${mx.conFecha} con fecha objetivo)${mx.vencidos gt 0 ? ' · '.concat(mx.vencidos).concat(' vencidos ahora') : ''}</span></div>
  <div class="card stat"><b class="${empty mx.pctSaludos ? '' : (mx.pctSaludos ge 80 ? 'c-verde' : 'c-rojo')}">${empty mx.pctSaludos ? '—' : mx.pctSaludos.toString().concat('%')}</b>
    <span>saludos de cumpleaños el mismo día (${mx.saludosDia} de ${mx.saludosTotal}${mx.saludosTarde gt 0 ? ', '.concat(mx.saludosTarde).concat(' tarde') : ''}${mx.saludosNo gt 0 ? ', '.concat(mx.saludosNo).concat(' sin publicar') : ''})</span></div>
  <div class="card stat"><b class="${empty mx.pctFotos ? '' : (mx.pctFotos ge 80 ? 'c-verde' : 'c-rojo')}">${empty mx.pctFotos ? '—' : mx.pctFotos.toString().concat('%')}</b>
    <span>fotos de talleres y eventos publicadas en 48 h (${mx.fotosOk} de ${mx.fotosTotal})</span></div>
</div>

<div class="grid-2">
  <div class="card"><h2>Publicaciones por mes</h2><div class="graf" id="g-mes" aria-label="Publicaciones por mes"></div></div>
  <div class="card"><h2>¿Qué se publica?</h2><p>Por tipo</p>
    <c:choose><c:when test="${empty mx.porTipo}"><p class="empty">Nada publicado en el periodo.</p></c:when>
      <c:otherwise><div class="graf" id="g-tipo" aria-label="Publicaciones por tipo"></div></c:otherwise></c:choose></div>
</div>

<div class="grid-2">
  <div class="card"><h2>📸 Fotos en 48 h</h2>
    <p class="muted small">Cada taller o evento realizado crea solo su proyecto «Fotos de…» con fecha objetivo a los 2 días.</p>
    <c:choose>
      <c:when test="${empty mx.fotos}"><p class="empty">Todavía no hay talleres ni eventos realizados desde que se mide.</p></c:when>
      <c:otherwise><ul class="lista-ev"><c:forEach var="f" items="${mx.fotos}">
        <li><a href="${ctx}/comunica/proyecto?id=${f.id}"><c:out value="${f.titulo}"/></a> <span class="tag ${f.tono}">${f.estadoTexto}</span><small>Fue el ${f.baseTexto}</small></li></c:forEach></ul></c:otherwise>
    </c:choose>
  </div>
  <div class="card"><h2>Promedio de vistas por tipo</h2>
    <c:choose>
      <c:when test="${empty mx.vistasTipo}"><p class="empty">Anota los números de cada publicación (en el proyecto, cuando ya está publicado) y aquí sale qué funciona mejor.</p></c:when>
      <c:otherwise><table class="table"><tbody><c:forEach var="e" items="${mx.vistasTipo}"><tr><td><c:out value="${e.key}"/></td><td class="r"><b>${e.value}</b> vistas</td></tr></c:forEach></tbody></table></c:otherwise>
    </c:choose>
    <c:if test="${mx.sinNumeros gt 0}"><p class="muted xs">${mx.sinNumeros} publicaci${mx.sinNumeros == 1 ? 'ón' : 'ones'} del periodo sin números todavía.</p></c:if>
  </div>
</div>

<div class="card"><h2>🏆 Lo que más se vio</h2>
  <c:choose>
    <c:when test="${empty mx.top}"><p class="empty">Sin números anotados en el periodo.</p></c:when>
    <c:otherwise><div class="scroll-x"><table class="table"><thead><tr><th>Publicación</th><th class="r">Vistas</th><th class="r">Me gusta</th><th class="r">Coment.</th><th class="r">Compart.</th><th class="r">Guard.</th></tr></thead><tbody>
      <c:forEach var="t" items="${mx.top}"><tr><td>${t.icono} <a href="${ctx}/comunica/proyecto?id=${t.id}#metricas"><b><c:out value="${t.titulo}"/></b></a><small>${t.red} · ${t.fechaTexto}</small></td>
        <td class="r"><b>${empty t.vistas ? '—' : t.vistas}</b></td><td class="r">${empty t.likes ? '—' : t.likes}</td><td class="r">${empty t.comentarios ? '—' : t.comentarios}</td>
        <td class="r">${empty t.compartidos ? '—' : t.compartidos}</td><td class="r">${empty t.guardados ? '—' : t.guardados}</td></tr></c:forEach>
    </tbody></table></div></c:otherwise>
  </c:choose>
</div>

<div class="row top" id="seguidores">
  <div class="stack grow">
    <c:choose>
      <c:when test="${empty mx.seguidores}"><div class="card"><h2>📈 Seguidores</h2><p class="empty">Anota cuántos seguidores hay en cada red (una vez al mes basta) y aquí se ve cómo crecen.</p></div></c:when>
      <c:otherwise>
        <c:forEach var="e" items="${mx.seguidores}">
          <div class="card"><div class="inline" style="justify-content:space-between"><h2>📈 ${e.key == 'INSTAGRAM' ? 'Instagram' : (e.key == 'TIKTOK' ? 'TikTok' : 'Telegram')}</h2>
            <b>${e.value[fn:length(e.value) - 1].seguidores} seguidores</b></div>
            <c:if test="${fn:length(e.value) gt 1}"><div class="graf" id="g-seg-${e.key}" aria-label="Seguidores en ${e.key}"></div></c:if>
            <details class="small"><summary class="muted">Ver registros</summary>
              <ul class="lista-ev"><c:forEach var="x" items="${e.value}">
                <li><b>${x.seguidores}</b> el ${x.fechaLarga}<c:if test="${not empty x.cambio}"> <span class="${x.cambio ge 0 ? 'c-verde' : 'c-rojo'}">(${x.cambio ge 0 ? '+' : ''}${x.cambio})</span></c:if>
                  <form method="post" action="${ctx}/comunica/metricas" class="inline-form" style="margin-left:auto"><input type="hidden" name="_csrf" value="${sessionScope.csrf}"><input type="hidden" name="red" value="${e.key}"><input type="hidden" name="fecha" value="${x.fecha}">
                    <button class="btn btn-ghost btn-sm" name="action" value="borrarSeg" aria-label="Borrar" onclick="return confirm('¿Borrar este registro?')">✕</button></form></li>
              </c:forEach></ul></details>
          </div>
        </c:forEach>
      </c:otherwise>
    </c:choose>
  </div>
  <form class="card w-440" method="post" action="${ctx}/comunica/metricas"><input type="hidden" name="_csrf" value="${sessionScope.csrf}">
    <h2>Anotar seguidores</h2>
    <div class="form-row">
      <div class="field"><label for="s-red">Red</label><select class="input" id="s-red" name="red">
        <c:forEach var="r" items="${redes}"><option value="${r}">${r == 'INSTAGRAM' ? 'Instagram' : (r == 'TIKTOK' ? 'TikTok' : 'Telegram')}</option></c:forEach></select></div>
      <div class="field"><label for="s-fecha">Fecha</label><input class="input" type="date" id="s-fecha" name="fecha" value="${hoy}" max="${hoy}" required></div>
    </div>
    <div class="field"><label for="s-n">Seguidores</label><input class="input" type="number" min="0" id="s-n" name="seguidores" placeholder="Ej: 1250" required></div>
    <div><button class="btn btn-primary" name="action" value="seguidores">Anotar</button></div>
  </form>
</div>

<script type="application/json" id="datos-com">${datosGraficas}</script>
<script src="${ctx}/js/graficas.js"></script>
<script>
(function () {
  var D = JSON.parse(document.getElementById('datos-com').textContent);
  function n(v) { return Math.round(v).toLocaleString('es-PE'); }
  function dibujar() {
    grafColumnas(document.getElementById('g-mes'), D.meses.map(function (m) { return m.mes; }),
      [{ nombre: 'Publicaciones', valores: D.meses.map(function (m) { return m.n; }) }], { fmt: n, fmtEje: n, minMax: 4 });
    var t = document.getElementById('g-tipo');
    if (t) grafBarras(t, D.tipos, { fmt: n });
    Object.keys(D.seguidores).forEach(function (red) {
      var el = document.getElementById('g-seg-' + red), s = D.seguidores[red];
      if (el) grafLinea(el, s.map(function (x) { return x.f; }), s.map(function (x) { return x.n; }), { nombre: 'Seguidores', fmt: n, fmtEje: n });
    });
  }
  dibujar();
  var k; window.addEventListener('resize', function () { clearTimeout(k); k = setTimeout(dibujar, 150); });
})();
</script>
<%@ include file="/WEB-INF/jsp/includes/bottom.jspf" %>
