<c:set var="titulo" value="Inventario"/><c:set var="menu" value="Logística"/>
<%@ include file="/WEB-INF/jsp/includes/top.jspf" %>
<section class="hero"><div class="titles"><span class="kicker">Team Logística</span><h1>Inventario</h1>
  <p>Todo lo de SDP: cuántos hay, en qué estado están, dónde se guardan y quién los tiene ahora.</p></div>
  <span class="star"></span></section>
<c:set var="grupo" value="logistica"/><c:set var="sub" value="inventario"/><%@ include file="/WEB-INF/jsp/includes/subtabs.jspf" %>

<div class="inline">
  <a class="pill-link${empty cat ? ' on' : ''}" href="${ctx}/logistica/inventario${bajas ? '?bajas=1' : ''}">Todo</a>
  <c:forEach var="k" items="${categorias}"><a class="pill-link${cat == k ? ' on' : ''}" href="${ctx}/logistica/inventario?cat=${k}${bajas ? '&bajas=1' : ''}">${k == 'SONIDO' ? '🔊 Sonido' : k == 'CABLES' ? '🔌 Cables' : k == 'DECORACION' ? '🎈 Decoración' : k == 'VESTUARIO' ? '👕 Vestuario' : k == 'MERCH' ? '📌 Merch' : k == 'COCINA' ? '🍫 Cocina' : k == 'PAPELERIA' ? '📝 Papelería' : k == 'LIMPIEZA' ? '🧹 Limpieza' : '📦 Otros'}</a></c:forEach>
  <a class="pill-link${bajas ? ' on' : ''}" href="${ctx}/logistica/inventario?${empty cat ? '' : 'cat='.concat(cat).concat('&')}${bajas ? '' : 'bajas=1'}">${bajas ? 'Ocultar' : 'Ver'} dadas de baja</a>
</div>

<div class="row top">
  <div class="card grow">
    <c:choose>
      <c:when test="${empty items}"><p class="empty">${empty cat ? 'El inventario está vacío. Agrega la primera cosa con el formulario (ej. el parlante).' : 'No hay nada en esta categoría.'}</p></c:when>
      <c:otherwise>
        <div class="scroll-x"><table class="table"><thead><tr><th>Cosa</th><th class="r">Cant.</th><th>Estado</th><th>Dónde está</th><th></th></tr></thead><tbody>
          <c:forEach var="it" items="${items}">
            <tr id="i${it.id}"><td>${it.icono} <a href="${ctx}/logistica/item?id=${it.id}"><b><c:out value="${it.nombre}"/></b></a>
                <c:if test="${it.seLleva}"><span class="tag info" title="Se lo lleva alguien después del taller">se lleva</span></c:if>
                <c:if test="${not empty it.notas}"><small><c:out value="${it.notas}"/></small></c:if></td>
              <td class="r">${it.cantidad}</td>
              <td><span class="tag ${it.tono}">${it.estadoTexto}</span></td>
              <td><c:choose>
                <c:when test="${not empty it.custodio}">🙋 <b><c:out value="${it.custodio}"/></b><small>desde el ${it.desdeTexto}</small></c:when>
                <c:when test="${not empty it.enEvento}">📦 <a href="${ctx}/logistica/evento?id=${it.idEnEvento}#cosas"><c:out value="${it.enEvento}"/></a></c:when>
                <c:otherwise><c:out value="${empty it.ubicacion ? '—' : it.ubicacion}"/></c:otherwise>
              </c:choose></td>
              <td class="r"><a class="btn btn-ghost btn-sm" href="${ctx}/logistica/item?id=${it.id}">Ver</a></td></tr>
          </c:forEach>
        </tbody></table></div>
      </c:otherwise>
    </c:choose>
  </div>
  <div class="stack w-440">
    <form class="card" method="post" action="${ctx}/logistica/inventario"><input type="hidden" name="_csrf" value="${sessionScope.csrf}">
      <h2>Agregar al inventario</h2>
      <c:set var="it" value="${null}"/><%@ include file="/WEB-INF/jsp/logistica/item-campos.jspf" %>
      <div><button class="btn btn-primary" name="action" value="crear">Agregar</button></div>
    </form>
    <div class="card"><h2>Resumen</h2>
      <ul class="icon-list small">
        <li>📦 ${inv.total} cosas · ${inv.unidades} unidades</li>
        <li>🙋 ${inv.enManos} en manos de alguien</li>
        <li>🛠️ ${inv.malogrados} malogradas · ${inv.perdidos} perdidas</li>
        <li>💰 S/ ${inv.valor} de valor referencial</li>
      </ul></div>
  </div>
</div>
<%@ include file="/WEB-INF/jsp/includes/bottom.jspf" %>
