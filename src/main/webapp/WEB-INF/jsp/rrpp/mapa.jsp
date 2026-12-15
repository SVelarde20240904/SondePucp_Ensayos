<c:set var="titulo" value="Mapa de RRPP"/><c:set var="menu" value="RRPP"/>
<%@ include file="/WEB-INF/jsp/includes/top.jspf" %>
<link rel="stylesheet" href="${ctx}/vendor/leaflet/leaflet.css">
<section class="hero"><div class="titles"><span class="kicker">Team RRPP</span><h1>Mapa de Lima</h1>
  <p>Las ruedas, academias y demás contactos del directorio, con los eventos de casino de esta semana. Se ubican solos con el link de Google Maps de cada contacto.</p></div>
  <span class="star"></span></section>
<c:set var="grupo" value="rrpp"/><c:set var="sub" value="mapa"/><%@ include file="/WEB-INF/jsp/includes/subtabs.jspf" %>

<div class="card">
  <div class="mapa-leyenda">
    <span><i style="background:#3C68C4"></i>Rueda</span><span><i style="background:#8A5CC2"></i>Academia</span><span><i style="background:#2E8B6E"></i>Centro federado</span>
    <span><i style="background:#C08A2A"></i>H / T</span><span><i style="background:#B04A8C"></i>Proveedor o lugar</span><span><i style="background:#6B6E82"></i>Otro</span>
    <span><i style="background:#D2462F"></i>Evento de esta semana</span><span><i style="background:#2B2E63"></i>SDP</span>
  </div>
  <div id="mapa" class="mapa grande" aria-label="Mapa de contactos y eventos de RRPP"></div>
  <p class="muted xs">${ubicados} de ${fn:length(contactos)} contactos están en el mapa. Haz clic en el mapa para hacer zoom con la rueda del mouse.</p>
</div>

<div class="card"><div class="inline" style="justify-content:space-between"><h2>Contactos sin ubicar</h2>
  <c:if test="${conLinkSinUbicar gt 0}"><form method="post" action="${ctx}/agenda/mapa"><input type="hidden" name="_csrf" value="${sessionScope.csrf}">
    <button class="btn btn-primary btn-sm" name="action" value="ubicar">Ubicar los ${conLinkSinUbicar} que tienen link</button></form></c:if></div>
  <p>Para que un contacto salga en el mapa, abre su ficha y pega el link de Google Maps (en Maps: Compartir → Copiar link) o las coordenadas.</p>
  <c:set var="faltan" value="${0}"/>
  <ul class="lista-ev">
    <c:forEach var="k" items="${contactos}"><c:if test="${not k.ubicado}"><c:set var="faltan" value="${faltan + 1}"/>
      <li><a href="${ctx}/rrpp/contacto?id=${k.id}"><b><c:out value="${k.nombre}"/></b></a>
        <small><c:out value="${k.categoriaTexto}"/>${empty k.linkMapa ? ' · sin link de Maps' : ' · tiene link, falta ubicarlo'}</small></li></c:if></c:forEach>
  </ul>
  <c:if test="${faltan == 0}"><p class="empty">¡Todos los contactos están en el mapa! 🗺️</p></c:if>
</div>
<script type="application/json" id="datos-mapa">${datosMapa}</script>
<script src="${ctx}/vendor/leaflet/leaflet.js"></script>
<script src="${ctx}/js/mapa.js"></script>
<script>sdpMapa(document.getElementById('mapa'), JSON.parse(document.getElementById('datos-mapa').textContent));</script>
<%@ include file="/WEB-INF/jsp/includes/bottom.jspf" %>
