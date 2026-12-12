<c:set var="titulo" value="Grabación"/><c:set var="menu" value="Comunica"/>
<%@ include file="/WEB-INF/jsp/includes/top.jspf" %>
<section class="hero"><div class="titles"><span class="kicker"><a href="${ctx}/comunica/grabaciones">← Convocatorias de grabación</a></span>
  <h1>🎬 <c:out value="${g.titulo}"/></h1>
  <p>${g.cuando}<c:if test="${not empty g.lugar}"> · <c:out value="${g.lugar}"/></c:if></p></div>
  <span class="star"></span></section>
<c:set var="grupo" value="comunica"/><c:set var="sub" value="grabaciones"/><%@ include file="/WEB-INF/jsp/includes/subtabs.jspf" %>

<div class="row top">
  <div class="stack grow">
    <div class="card">
      <div class="inline" style="justify-content:space-between"><h2>Quiénes se apuntaron</h2>
        <span class="tag ${g.abierta ? 'ok' : (g.estado == 'CANCELADA' ? 'bad' : 'neutral')}">${g.estadoTexto}</span></div>
      <p>${g.inscritos}${empty g.cupos ? '' : ' de '.concat(g.cupos).concat(' cupos')}
        <c:if test="${not empty g.cierreTexto}"> · inscripciones hasta el ${g.cierreTexto}</c:if></p>
      <c:choose>
        <c:when test="${empty inscritos}"><p class="empty">Nadie se ha apuntado todavía. Les sale en Inicio y en Pendientes.</p></c:when>
        <c:otherwise>
          <div class="scroll-x"><table class="table"><thead><tr><th>#</th><th>Nombre</th><th>Rol</th><th>Nivel</th><th>Nota</th><th>Se apuntó</th><th></th></tr></thead><tbody>
            <c:forEach var="i" items="${inscritos}" varStatus="st">
              <tr><td>${st.count}</td><td><b><c:out value="${i.nombre}"/></b></td><td>${i.rol}</td><td><sdp:chip color="${i.nivel}"/></td>
                <td><c:out value="${i.nota}"/></td><td class="muted small">${i.fechaTexto}</td>
                <td class="r"><form method="post" action="${ctx}/comunica/grabacion" class="inline-form"><input type="hidden" name="_csrf" value="${sessionScope.csrf}">
                  <input type="hidden" name="id" value="${g.id}"><input type="hidden" name="idMiembro" value="${i.id}">
                  <button class="btn btn-ghost btn-sm" name="action" value="quitar" title="Quitar de la lista" onclick="return confirm('¿Quitar a esta persona de la lista?')">✕</button></form></td></tr>
            </c:forEach>
          </tbody></table></div>
        </c:otherwise>
      </c:choose>
      <form method="post" action="${ctx}/grabacion" class="inline"><input type="hidden" name="_csrf" value="${sessionScope.csrf}">
        <input type="hidden" name="id" value="${g.id}"><input type="hidden" name="volver" value="comunica">
        <c:choose>
          <c:when test="${g.apuntado}"><span class="tag ok">Estás apuntado(a)</span><button class="btn btn-ghost btn-sm" name="action" value="salir">Borrarme</button></c:when>
          <c:when test="${g.abierta and not g.lleno}"><button class="btn btn-secondary btn-sm" name="action" value="apuntar">Apuntarme yo también</button></c:when>
        </c:choose>
      </form>
    </div>
    <div class="card"><h2>Estado</h2>
      <form method="post" action="${ctx}/comunica/grabacion" class="inline"><input type="hidden" name="_csrf" value="${sessionScope.csrf}"><input type="hidden" name="id" value="${g.id}">
        <input type="hidden" name="action" value="estado">
        <c:if test="${g.estado != 'ABIERTA'}"><button class="btn btn-secondary btn-sm" name="estado" value="ABIERTA">Reabrir inscripciones</button></c:if>
        <c:if test="${g.estado == 'ABIERTA'}"><button class="btn btn-secondary btn-sm" name="estado" value="CERRADA">Cerrar inscripciones</button></c:if>
        <c:if test="${g.estado != 'GRABADA'}"><button class="btn btn-primary btn-sm" name="estado" value="GRABADA">✓ Ya se grabó</button></c:if>
        <c:if test="${g.estado != 'CANCELADA'}"><button class="btn btn-ghost btn-sm" name="estado" value="CANCELADA" onclick="return confirm('¿Cancelar esta grabación? Deja de salirle a todos en Inicio.')">Cancelar</button></c:if>
      </form>
      <c:if test="${puedeModerar}">
        <form method="post" action="${ctx}/comunica/grabacion"><input type="hidden" name="_csrf" value="${sessionScope.csrf}"><input type="hidden" name="id" value="${g.id}">
          <button class="btn btn-ghost btn-sm" name="action" value="eliminar" onclick="return confirm('¿Eliminar la convocatoria y su lista? No se puede deshacer.')">Eliminar</button></form>
      </c:if>
    </div>
  </div>
  <div class="stack w-440">
    <form class="card" method="post" action="${ctx}/comunica/grabacion"><input type="hidden" name="_csrf" value="${sessionScope.csrf}"><input type="hidden" name="id" value="${g.id}">
      <h2>Editar</h2>
      <c:set var="gf" value="${g}"/><%@ include file="/WEB-INF/jsp/comunica/grabacion-campos.jspf" %>
      <div class="inline"><button class="btn btn-primary" name="action" value="guardar">Guardar</button>
        <c:if test="${not empty g.linkReferencia}"><a class="btn btn-ghost" href="${fn:escapeXml(g.linkReferencia)}" target="_blank" rel="noopener noreferrer">Ver referencia ↗</a></c:if></div>
    </form>
  </div>
</div>
<%@ include file="/WEB-INF/jsp/includes/bottom.jspf" %>
