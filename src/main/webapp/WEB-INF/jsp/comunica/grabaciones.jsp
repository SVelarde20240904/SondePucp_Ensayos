<c:set var="titulo" value="Convocatorias de grabación"/><c:set var="menu" value="Comunica"/>
<%@ include file="/WEB-INF/jsp/includes/top.jspf" %>
<section class="hero"><div class="titles"><span class="kicker">Team Comunica</span><h1>Convocatorias de grabación</h1>
  <p>Publica el TikTok que quieren grabar, con la referencia y las indicaciones. A todos les sale en Inicio para apuntarse.</p></div>
  <span class="star"></span></section>
<c:set var="grupo" value="comunica"/><c:set var="sub" value="grabaciones"/><%@ include file="/WEB-INF/jsp/includes/subtabs.jspf" %>

<div class="inline"><a class="pill-link${verTodas ? '' : ' on'}" href="${ctx}/comunica/grabaciones">Vigentes</a><a class="pill-link${verTodas ? ' on' : ''}" href="${ctx}/comunica/grabaciones?todas=1">Todas</a></div>

<div class="row top">
  <div class="stack grow">
    <c:choose>
      <c:when test="${empty grabaciones}"><div class="card"><p class="empty">${verTodas ? 'Todavía no hay convocatorias.' : 'No hay convocatorias vigentes. Publica una con el formulario.'}</p></div></c:when>
      <c:otherwise>
        <c:forEach var="g" items="${grabaciones}">
          <article class="card grab">
            <div class="inline" style="justify-content:space-between;align-items:flex-start">
              <div><h2 style="margin:0">🎬 <c:out value="${g.titulo}"/></h2>
                <p class="muted small" style="margin:4px 0 0">${g.cuando}<c:if test="${not empty g.lugar}"> · <c:out value="${g.lugar}"/></c:if></p></div>
              <span class="tag ${g.abierta ? 'ok' : (g.estado == 'CANCELADA' ? 'bad' : 'neutral')}">${g.estadoTexto}</span>
            </div>
            <div class="kmeta">
              <span class="tag info">${g.inscritos}${empty g.cupos ? '' : ' / '.concat(g.cupos)} apuntado${g.inscritos == 1 ? '' : 's'}</span>
              <c:if test="${g.lleno}"><span class="tag warn">Cupos llenos</span></c:if>
              <c:if test="${not empty g.cierreTexto and g.abierta}"><span class="tag neutral">Hasta el ${g.cierreTexto}</span></c:if>
              <c:if test="${not empty g.proyecto}"><a class="tag info role" href="${ctx}/comunica/proyecto?id=${g.idProyecto}">Proyecto: <c:out value="${g.proyecto}"/></a></c:if>
            </div>
            <div class="inline">
              <a class="btn btn-primary btn-sm" href="${ctx}/comunica/grabacion?id=${g.id}">Ver inscritos y editar</a>
              <c:if test="${not empty g.linkReferencia}"><a class="btn btn-ghost btn-sm" href="${fn:escapeXml(g.linkReferencia)}" target="_blank" rel="noopener noreferrer">Ver referencia ↗</a></c:if>
            </div>
          </article>
        </c:forEach>
      </c:otherwise>
    </c:choose>
  </div>
  <div class="stack w-440">
    <form class="card" method="post" action="${ctx}/comunica/grabaciones"><input type="hidden" name="_csrf" value="${sessionScope.csrf}">
      <h2>Nueva convocatoria</h2>
      <c:set var="gf" value="${null}"/><%@ include file="/WEB-INF/jsp/comunica/grabacion-campos.jspf" %>
      <div><button class="btn btn-primary" name="action" value="crear">Publicar convocatoria</button></div>
      <p class="muted xs">Al publicarla, a todos les sale en Inicio y en Pendientes para apuntarse.</p>
    </form>
  </div>
</div>
<%@ include file="/WEB-INF/jsp/includes/bottom.jspf" %>
