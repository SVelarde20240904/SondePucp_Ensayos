<c:set var="titulo" value="Calendario de publicaciones"/><c:set var="menu" value="Comunica"/>
<%@ include file="/WEB-INF/jsp/includes/top.jspf" %>
<section class="hero"><div class="titles"><span class="kicker">Team Comunica</span><h1>Calendario</h1>
  <p>Qué se publica cada día, los cumpleaños, las grabaciones y lo que pasa en SDP para cubrir.</p></div>
  <div class="actions"><a class="btn btn-primary" href="${ctx}/comunica/proyecto">+ Proyecto</a></div>
  <span class="star"></span></section>
<c:set var="grupo" value="comunica"/><c:set var="sub" value="calendario"/><%@ include file="/WEB-INF/jsp/includes/subtabs.jspf" %>

<div class="card">
  <div class="inline semana-nav">
    <a class="btn btn-ghost btn-sm" href="${ctx}/comunica/calendario?m=${mesAnt}" aria-label="Mes anterior">←</a>
    <h2 style="margin:0">${mesTexto}</h2>
    <a class="btn btn-ghost btn-sm" href="${ctx}/comunica/calendario?m=${mesSig}" aria-label="Mes siguiente">→</a>
    <c:if test="${not esteMes}"><a class="link small" href="${ctx}/comunica/calendario">Hoy</a></c:if>
  </div>
  <div class="cal-leyenda small muted">
    <span><i class="cal-dot ok"></i>Publicado</span><span><i class="cal-dot info"></i>Por publicar</span><span><i class="cal-dot warn"></i>Saludo pendiente</span>
    <span><i class="cal-dot bad"></i>Se pasó la fecha</span><span><i class="cal-dot neutral"></i>En SDP (para cubrir)</span>
  </div>
  <div class="cal" role="table" aria-label="Calendario de ${mesTexto}">
    <div class="cal-cab" role="row"><span>Lun</span><span>Mar</span><span>Mié</span><span>Jue</span><span>Vie</span><span>Sáb</span><span>Dom</span></div>
    <c:forEach var="sem" items="${semanas}">
      <div class="cal-sem" role="row">
        <c:forEach var="d" items="${sem}">
          <div class="cal-dia${d.delMes ? '' : ' fuera'}${d.hoy ? ' hoy' : ''}${empty d.items ? ' vacio' : ''}" role="cell">
            <div class="cal-num"><span class="cal-dtxt">${d.diaTexto}</span><b>${d.num}</b>
              <c:if test="${d.delMes}"><a class="cal-mas" href="${ctx}/comunica/proyecto?fecha=${d.fecha}" title="Nuevo proyecto para este día" aria-label="Nuevo proyecto para el ${d.diaTexto}">+</a></c:if></div>
            <c:forEach var="it" items="${d.items}">
              <c:choose>
                <c:when test="${not empty it.url}"><a class="cal-it ${it.tono}" href="${ctx}${it.url}" title="<c:out value='${it.texto}'/> · <c:out value='${it.detalle}'/>">${it.icono} <c:out value="${it.texto}"/></a></c:when>
                <c:otherwise><span class="cal-it ${it.tono}" title="<c:out value='${it.detalle}'/>">${it.icono} <c:out value="${it.texto}"/></span></c:otherwise>
              </c:choose>
            </c:forEach>
          </div>
        </c:forEach>
      </div>
    </c:forEach>
  </div>
</div>

<c:if test="${not empty sinFecha}">
  <div class="card"><h2>En desarrollo sin fecha</h2><p class="muted small">No salen en el calendario hasta que tengan fecha objetivo.</p>
    <ul class="lista-ev"><c:forEach var="p" items="${sinFecha}">
      <li>${p.icono} <a href="${ctx}/comunica/proyecto?id=${p.id}"><b><c:out value="${p.titulo}"/></b></a><small>${empty p.responsable ? 'Sin responsable' : p.responsable}</small></li></c:forEach></ul>
  </div>
</c:if>
<%@ include file="/WEB-INF/jsp/includes/bottom.jspf" %>
