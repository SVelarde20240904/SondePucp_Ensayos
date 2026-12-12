<c:set var="titulo" value="Banco de fotos"/><c:set var="menu" value="Comunica"/>
<%@ include file="/WEB-INF/jsp/includes/top.jspf" %>
<section class="hero"><div class="titles"><span class="kicker">Team Comunica</span><h1>Banco de fotos</h1>
  <p>Cada miembro sube desde <b>Mi perfil</b> (si quiere) una foto seria, una divertida y una descripción corta. Revísalas: si alguna no sirve, pídele que la cambie.</p></div>
  <span class="star"></span></section>
<c:set var="grupo" value="comunica"/><c:set var="sub" value="fotos"/><%@ include file="/WEB-INF/jsp/includes/subtabs.jspf" %>

<div class="inline">
  <a class="pill-link${empty estado ? ' on' : ''}" href="${ctx}/comunica/fotos">Todas</a>
  <a class="pill-link${estado == 'PENDIENTE' ? ' on' : ''}" href="${ctx}/comunica/fotos?estado=PENDIENTE">Por revisar<c:if test="${porRevisar gt 0}"> (${porRevisar})</c:if></a>
  <a class="pill-link${estado == 'APROBADA' ? ' on' : ''}" href="${ctx}/comunica/fotos?estado=APROBADA">Aprobadas</a>
  <a class="pill-link${estado == 'RECHAZADA' ? ' on' : ''}" href="${ctx}/comunica/fotos?estado=RECHAZADA">Por cambiar</a>
</div>

<c:choose>
  <c:when test="${empty fotos}"><div class="card"><p class="empty">${empty estado ? 'Todavía nadie ha subido fotos. Cuéntenle al grupo que pueden hacerlo desde Mi perfil (es opcional).' : 'No hay fotos en este grupo.'}</p></div></c:when>
  <c:otherwise>
    <div class="galeria fotos">
      <c:forEach var="f" items="${fotos}">
        <article class="gplantilla">
          <div class="par-fotos">
            <c:forEach var="t" items="s,d">
              <c:set var="hay" value="${t == 's' ? f.seria : f.divertida}"/>
              <c:choose>
                <c:when test="${hay}"><a class="gimg" href="${ctx}/comunica/foto-img?id=${f.id}&t=${t}" target="_blank" title="${t == 's' ? 'Seria' : 'Divertida'}">
                  <img src="${ctx}/comunica/foto-img?id=${f.id}&t=${t}" alt="Foto ${t == 's' ? 'seria' : 'divertida'} de ${fn:escapeXml(f.nombre)}" loading="lazy"></a></c:when>
                <c:otherwise><div class="gimg vacia" title="Sin foto ${t == 's' ? 'seria' : 'divertida'}">${t == 's' ? '🙂' : '🤪'}</div></c:otherwise>
              </c:choose>
            </c:forEach>
          </div>
          <div class="gtxt"><b><c:out value="${f.nombre}"/><c:if test="${not empty f.apodo}"> “<c:out value="${f.apodo}"/>”</c:if></b>
            <div class="kmeta"><span class="tag ${f.estado == 'APROBADA' ? 'ok' : (f.estado == 'RECHAZADA' ? 'bad' : 'warn')}">${f.estadoTexto}</span><span class="tag neutral">${f.fechaTexto}</span></div>
            <c:if test="${not empty f.descripcion}"><small><c:out value="${f.descripcion}"/></small></c:if>
            <c:if test="${f.estado == 'RECHAZADA' and not empty f.nota}"><small>✏️ <c:out value="${f.nota}"/></small></c:if>
            <form method="post" action="${ctx}/comunica/fotos" class="stack" style="gap:6px"><input type="hidden" name="_csrf" value="${sessionScope.csrf}">
              <input type="hidden" name="id" value="${f.id}"><input type="hidden" name="estado" value="${estado}">
              <c:if test="${f.estado != 'APROBADA'}"><button class="btn btn-primary btn-sm" name="action" value="aprobar">✓ Aprobar</button></c:if>
              <details><summary class="small">Pedir que la cambie</summary>
                <input class="input" name="nota" maxlength="200" placeholder="Ej: la seria con fondo liso, que se vea tu cara">
                <button class="btn btn-ghost btn-sm" name="action" value="rechazar">Enviar</button></details>
            </form>
          </div>
        </article>
      </c:forEach>
    </div>
  </c:otherwise>
</c:choose>
<%@ include file="/WEB-INF/jsp/includes/bottom.jspf" %>
