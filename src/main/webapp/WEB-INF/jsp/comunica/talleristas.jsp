<c:set var="titulo" value="Talleristas"/><c:set var="menu" value="Comunica"/>
<%@ include file="/WEB-INF/jsp/includes/top.jspf" %>
<section class="hero"><div class="titles"><span class="kicker">Team Comunica</span><h1>Talleristas</h1>
  <p>Quiénes han dictado talleres y si ya salieron en la historia destacada. Los que faltan van primero; sus fotos y descripción vienen del banco de fotos.</p></div>
  <span class="star"></span></section>
<c:set var="grupo" value="comunica"/><c:set var="sub" value="talleristas"/><%@ include file="/WEB-INF/jsp/includes/subtabs.jspf" %>

<div class="grid-4">
  <div class="card stat"><b class="c-primary">${fn:length(talleristas)}</b><span>talleristas${empty ciclo ? '' : ' en el ciclo '.concat(ciclo)}</span></div>
  <div class="card stat"><b class="c-verde">${enDestacada}</b><span>ya salieron en la destacada</span></div>
  <div class="card stat"><b class="c-rojo">${fn:length(talleristas) - enDestacada}</b><span>faltan</span></div>
</div>

<form class="inline" method="get" action="${ctx}/comunica/talleristas">
  <label class="small" for="ciclo">Ciclo</label>
  <select class="input" id="ciclo" name="ciclo" style="width:auto" onchange="this.form.submit()"><option value="">Todos</option>
    <c:forEach var="k" items="${ciclos}"><option ${k == ciclo ? 'selected' : ''}><c:out value="${k}"/></option></c:forEach></select>
  <noscript><button class="btn btn-ghost btn-sm">Ver</button></noscript>
</form>

<c:choose>
  <c:when test="${empty talleristas}"><div class="card"><p class="empty">Todavía no hay talleristas registrados${empty ciclo ? '' : ' en este ciclo'}. Salen de los talleres que arma el team Talleres.</p></div></c:when>
  <c:otherwise>
    <div class="card"><div class="scroll-x"><table class="table">
      <thead><tr><th>Tallerista</th><th>Fotos</th><th>Descripción</th><th class="r">Talleres</th><th>¿Salió en la destacada?</th></tr></thead><tbody>
      <c:forEach var="t" items="${talleristas}">
        <tr><td><b><c:out value="${t.nombre}"/></b><c:if test="${not empty t.apodo}"><small>“<c:out value="${t.apodo}"/>”</small></c:if>
              <c:if test="${not empty t.niveles}"><small><c:out value="${t.niveles}"/></small></c:if></td>
          <td><div class="mini-fotos">
            <c:choose><c:when test="${t.seria}"><a href="${ctx}/comunica/foto-img?id=${t.id}&t=s" target="_blank"><img src="${ctx}/comunica/foto-img?id=${t.id}&t=s" alt="Seria" loading="lazy"></a></c:when><c:otherwise><span class="sin" title="Sin foto seria">🙂</span></c:otherwise></c:choose>
            <c:choose><c:when test="${t.divertida}"><a href="${ctx}/comunica/foto-img?id=${t.id}&t=d" target="_blank"><img src="${ctx}/comunica/foto-img?id=${t.id}&t=d" alt="Divertida" loading="lazy"></a></c:when><c:otherwise><span class="sin" title="Sin foto divertida">🤪</span></c:otherwise></c:choose>
          </div>
          <c:if test="${not empty t.fotoEstado}"><span class="tag ${t.fotoEstado == 'APROBADA' ? 'ok' : (t.fotoEstado == 'RECHAZADA' ? 'bad' : 'warn')}">${t.fotoEstadoTexto}</span></c:if>
          <c:if test="${empty t.fotoEstado}"><span class="muted xs">No subió fotos</span></c:if></td>
          <td class="small" style="max-width:280px"><c:out value="${empty t.descripcion ? '—' : t.descripcion}"/></td>
          <td class="r"><b>${t.talleres}</b><small>último: ${t.ultimoTexto}</small></td>
          <td><form method="post" action="${ctx}/comunica/talleristas" class="inline"><input type="hidden" name="_csrf" value="${sessionScope.csrf}">
            <input type="hidden" name="id" value="${t.id}"><input type="hidden" name="ciclo" value="<c:out value='${ciclo}'/>">
            <c:choose>
              <c:when test="${t.destacada}"><span class="tag ok">⭐ Sí · ${t.destacadaTexto}</span><button class="btn btn-ghost btn-sm" name="action" value="no" title="Desmarcar">✕</button></c:when>
              <c:otherwise><button class="btn btn-secondary btn-sm" name="action" value="si">Marcar que ya salió</button></c:otherwise>
            </c:choose></form></td></tr>
      </c:forEach>
    </tbody></table></div></div>
  </c:otherwise>
</c:choose>
<%@ include file="/WEB-INF/jsp/includes/bottom.jspf" %>
