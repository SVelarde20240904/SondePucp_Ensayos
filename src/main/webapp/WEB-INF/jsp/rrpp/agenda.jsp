<c:set var="titulo" value="Agenda de casino"/><c:set var="menu" value="${esRrpp ? 'RRPP' : 'Agenda'}"/>
<%@ include file="/WEB-INF/jsp/includes/top.jspf" %>
<link rel="stylesheet" href="${ctx}/vendor/leaflet/leaflet.css">
<section class="hero"><div class="titles"><span class="kicker">${esRrpp ? 'Team RRPP' : 'Casino en Lima'}</span><h1>Agenda de casino</h1>
  <p>Dónde se baila casino en Lima esta semana, junto con lo de SDP (ensayos, talleres y visitas) para ver si algo se cruza.</p></div>
  <c:if test="${esRrpp}"><div class="actions"><a class="btn btn-primary" href="${ctx}/agenda/evento?tipo=UNICO">+ Evento</a><a class="btn btn-secondary" href="${ctx}/agenda/evento?tipo=FIJO">+ Evento fijo</a></div></c:if>
  <span class="star"></span></section>
<c:if test="${esRrpp}"><c:set var="grupo" value="rrpp"/><c:set var="sub" value="agenda"/><%@ include file="/WEB-INF/jsp/includes/subtabs.jspf" %></c:if>

<div class="inline semana-nav">
  <a class="btn btn-ghost btn-sm" href="${ctx}/agenda?semana=${anterior}">← Anterior</a>
  <b>Semana del ${semanaTexto}</b>
  <a class="btn btn-ghost btn-sm" href="${ctx}/agenda?semana=${siguiente}">Siguiente →</a>
  <c:if test="${not esEstaSemana}"><a class="pill-link" href="${ctx}/agenda">Esta semana</a></c:if>
  <span class="muted small">${deLima} evento${deLima == 1 ? '' : 's'} de casino<c:if test="${cruces gt 0}"> · <b class="c-rojo">${cruces} se cruza${cruces == 1 ? '' : 'n'} con SDP</b></c:if></span>
</div>

<div class="row top">
  <div class="grow agenda-dias">
    <c:forEach var="d" items="${dias}">
      <section class="card agenda-dia${d.hoy ? ' hoy' : ''}${d.pasado ? ' pasado' : ''}">
        <h3>${d.nombre} <span class="muted">${d.numero}</span><c:if test="${d.hoy}"> <span class="tag info">Hoy</span></c:if></h3>
        <c:choose>
          <c:when test="${empty d.eventos}"><p class="muted xs" style="margin:0">Nada registrado.</p></c:when>
          <c:otherwise>
            <c:forEach var="e" items="${d.eventos}">
              <div class="agenda-ev${e.sdp ? ' sdp' : ''}${e.cruce ? ' cruce' : ''}">
                <span class="hora">${e.horario}</span>
                <div><b><c:out value="${e.nombre}"/></b>
                  <c:if test="${not empty e.lugar}"><small>📍 <c:out value="${e.lugar}"/></small></c:if>
                  <c:if test="${not e.sdp}"><small><c:if test="${not empty e.repeticion}"><c:out value="${e.repeticion}"/></c:if><c:if test="${not empty e.costo}"> · <c:out value="${e.costo}"/></c:if><c:if test="${not empty e.organizador}"> · <c:out value="${e.organizador}"/></c:if></small></c:if>
                  <c:if test="${e.cruce}"><small class="c-rojo">⚠ Se cruza con: <c:forEach var="x" items="${e.cruces}" varStatus="s"><c:out value="${x}"/>${s.last ? '' : ', '}</c:forEach></small></c:if>
                  <div class="inline" style="gap:6px;margin-top:4px">
                    <c:if test="${not empty e.linkMapa}"><a class="small" href="${fn:escapeXml(e.linkMapa)}" target="_blank" rel="noopener noreferrer">Cómo llegar ↗</a></c:if>
                    <c:if test="${not empty e.linkInfo}"><a class="small" href="${fn:escapeXml(e.linkInfo)}" target="_blank" rel="noopener noreferrer">Más info ↗</a></c:if>
                    <c:if test="${esRrpp and not e.sdp}"><a class="small" href="${ctx}${e.url}">Editar</a></c:if>
                  </div>
                </div>
              </div>
            </c:forEach>
          </c:otherwise>
        </c:choose>
      </section>
    </c:forEach>
  </div>
  <div class="stack w-440">
    <div class="card"><h2>En el mapa</h2>
      <div class="mapa-leyenda"><span><i style="background:#D2462F"></i>Casino en Lima</span><span><i style="background:#2B2E63"></i>SDP</span><span><i class="anillo"></i>Se cruza</span></div>
      <div id="mapa" class="mapa" aria-label="Mapa de los eventos de la semana"></div>
      <p class="muted xs">Salen los eventos que tienen ubicación.<c:if test="${esRrpp}"> Para ver también las ruedas y academias del directorio, abre <a href="${ctx}/agenda/mapa">Mapa</a>.</c:if></p>
    </div>
    <c:if test="${esRrpp}">
      <div class="card"><div class="inline" style="justify-content:space-between"><h2>Eventos registrados</h2>
          <a class="small" href="${ctx}/agenda${param.inactivos == '1' ? '' : '?inactivos=1'}">${param.inactivos == '1' ? 'Solo activos' : 'Ver también ocultos y pasados'}</a></div>
        <c:choose>
          <c:when test="${empty eventos}"><p class="empty">Todavía no hay eventos. Empieza por los fijos: las ruedas que se bailan cada semana.</p></c:when>
          <c:otherwise>
            <ul class="lista-ev">
              <c:forEach var="e" items="${eventos}">
                <li><a href="${ctx}/agenda/evento?id=${e.id}"><b><c:out value="${e.nombre}"/></b></a>
                  <small>${e.tipo == 'FIJO' ? e.repeticion : e.fechaTexto} · ${e.horario}${e.ubicado ? ' · 📍' : ''}</small>
                  <c:if test="${not e.activo}"><span class="tag neutral">Oculto</span></c:if></li>
              </c:forEach>
            </ul>
          </c:otherwise>
        </c:choose>
      </div>
    </c:if>
    <c:if test="${not esRrpp}"><p class="muted xs">¿Sabes de un evento de casino que no está? Cuéntale a alguien de RRPP.</p></c:if>
  </div>
</div>
<script type="application/json" id="datos-mapa">${datosMapa}</script>
<script src="${ctx}/vendor/leaflet/leaflet.js"></script>
<script src="${ctx}/js/mapa.js"></script>
<script>sdpMapa(document.getElementById('mapa'), JSON.parse(document.getElementById('datos-mapa').textContent));</script>
<%@ include file="/WEB-INF/jsp/includes/bottom.jspf" %>
