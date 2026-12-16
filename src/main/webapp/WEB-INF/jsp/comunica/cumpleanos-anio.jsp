<c:set var="titulo" value="Cumpleaños ${anio}"/><c:set var="menu" value="Comunica"/>
<%@ include file="/WEB-INF/jsp/includes/top.jspf" %>
<section class="hero"><div class="titles"><span class="kicker">Team Comunica</span><h1>Cumpleaños ${anio}</h1>
  <p>Todos los cumpleaños del año de un vistazo, sacados de la fecha de nacimiento de cada miembro activo. El rol de saludos (quién lo prepara) se arma solo con un mes de anticipación.</p></div>
  <span class="star"></span></section>
<c:set var="grupo" value="comunica"/><c:set var="sub" value="cumpleanos"/><%@ include file="/WEB-INF/jsp/includes/subtabs.jspf" %>

<div class="card">
  <div class="sec-head"><h2>${total} cumpleaños en ${anio}</h2>
    <div class="inline">
      <a class="btn btn-ghost btn-sm" href="${ctx}/comunica/cumpleanos?vista=anio&a=${anio - 1}">← ${anio - 1}</a>
      <c:if test="${not esAnioActual}"><a class="btn btn-ghost btn-sm" href="${ctx}/comunica/cumpleanos?vista=anio">Este año</a></c:if>
      <a class="btn btn-ghost btn-sm" href="${ctx}/comunica/cumpleanos?vista=anio&a=${anio + 1}">${anio + 1} →</a>
      <a class="btn btn-secondary btn-sm" href="${ctx}/comunica/cumpleanos">Ver por mes (rol de saludos)</a>
    </div></div>
  <label class="field cum-buscar" aria-label="Buscar cumpleañero">
    <input class="input" type="search" id="cumBuscar" placeholder="Buscar a alguien (nombre o apodo)…" autocomplete="off"></label>
</div>

<div class="cum-anio" id="cumAnio">
  <c:forEach var="mes" items="${meses}">
    <section class="card cum-mes${mes.actual ? ' actual' : ''}">
      <div class="cum-mes-head"><h2><a href="${ctx}/comunica/cumpleanos?m=${mes.mes}"><c:out value="${mes.mesTexto}"/></a></h2>
        <span class="muted small">${fn:length(mes.items)}</span></div>
      <c:choose>
        <c:when test="${empty mes.items}"><p class="muted small">Nadie cumple este mes.</p></c:when>
        <c:otherwise>
          <ul class="cum-items">
            <c:forEach var="p" items="${mes.items}">
              <li class="cum-item${p.hoy ? ' hoy' : ''}${p.pasado ? ' pasado' : ''}" data-buscar="${fn:escapeXml(fn:toLowerCase(p.nombre))} ${fn:escapeXml(fn:toLowerCase(p.apodo))}">
                <span class="cum-dia"><b>${p.dia}</b><small>${p.diaSemana}</small></span>
                <span class="cum-quien">
                  <c:choose>
                    <c:when test="${not empty p.idSaludo and p.idMiembro != u.idMiembro}"><a href="${ctx}/comunica/saludo?id=${p.idSaludo}"><b><c:out value="${p.nombre}"/></b></a></c:when>
                    <c:otherwise><b><c:out value="${p.nombre}"/></b></c:otherwise>
                  </c:choose>
                  <small><c:if test="${not empty p.apodo}">«<c:out value="${p.apodo}"/>» · </c:if>cumple ${p.cumpleAnios}<c:if test="${not empty p.cuando}"> · <span class="${p.hoy ? 'c-rojo' : ''}">${p.cuando}</span></c:if></small>
                </span>
                <c:if test="${not empty p.estadoTexto and p.idMiembro != u.idMiembro}"><span class="tag ${p.tono}" title="${empty p.responsable ? 'Sin responsable' : fn:escapeXml(p.responsable)}">${p.estadoTexto}</span></c:if>
              </li>
            </c:forEach>
          </ul>
        </c:otherwise>
      </c:choose>
    </section>
  </c:forEach>
</div>
<p class="empty" id="cumNada" hidden>Nadie con ese nombre tiene fecha de cumpleaños registrada.</p>

<c:if test="${not empty sinFecha}">
  <div class="card">
    <h2>Sin fecha de nacimiento (${fn:length(sinFecha)})</h2>
    <p class="muted small">A estos miembros activos no les sale cumpleaños ni saludo. Que completen su fecha en Mi perfil, o pásasela a un admin.</p>
    <div class="cumple-lista">
      <c:forEach var="p" items="${sinFecha}">
        <div class="cumple"><span class="avatar">${p.iniciales}</span><span><b><c:out value="${p.nombre}"/></b><c:if test="${not empty p.apodo}"><small>«<c:out value="${p.apodo}"/>»</small></c:if></span></div>
      </c:forEach>
    </div>
  </div>
</c:if>

<script>
(function () {
  var q = document.getElementById('cumBuscar'), nada = document.getElementById('cumNada');
  if (!q) return;
  q.addEventListener('input', function () {
    var t = q.value.trim().toLowerCase().normalize('NFD').replace(/[\u0300-\u036f]/g, ''), hay = 0;
    document.querySelectorAll('#cumAnio .cum-mes').forEach(function (mes) {
      var vis = 0;
      mes.querySelectorAll('.cum-item').forEach(function (li) {
        var s = (li.getAttribute('data-buscar') || '').normalize('NFD').replace(/[\u0300-\u036f]/g, '');
        var ok = !t || s.indexOf(t) >= 0; li.hidden = !ok; if (ok) vis++;
      });
      mes.hidden = !!t && vis === 0; hay += vis;
    });
    nada.hidden = !t || hay > 0;
  });
})();
</script>
<%@ include file="/WEB-INF/jsp/includes/bottom.jspf" %>
