package pe.sdp.util;

import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Saca las coordenadas de un link de Google Maps (para ponerlo en el mapa de OpenStreetMap).
 * Acepta links largos (…/@-12.07,-77.08,17z, …!3d-12.07!4d-77.08, ?q=-12.07,-77.08), las coordenadas pegadas tal cual
 * ("-12.0697, -77.0798") y links cortos maps.app.goo.gl: esos se abren (solo hacia Google) para ver a dónde llevan.
 */
public final class Mapas {

    private Mapas() { }

    private static final String NUM = "(-?\\d{1,3}\\.\\d+)";
    private static final Pattern LUGAR = Pattern.compile("!3d" + NUM + "!4d" + NUM);                    // el punto exacto del lugar
    private static final Pattern PARAM = Pattern.compile("[?&](?:q|query|ll|destination|center)=(?:loc:)?" + NUM + ",\\s*\\+?" + NUM);
    private static final Pattern ARROBA = Pattern.compile("@" + NUM + "," + NUM);                       // centro de la vista
    private static final Pattern SUELTO = Pattern.compile("^\\s*" + NUM + "\\s*,\\s*" + NUM + "\\s*$");

    /** {lat, lng} o null si no se encontraron (o están fuera de rango). */
    public static double[] coordenadas(String texto) {
        if (texto == null || texto.isBlank()) return null;
        String t = texto.trim();
        double[] r = buscar(t);
        if (r != null) return r;
        if (esCorto(t)) {
            String largo = expandir(t);
            if (largo != null) return buscar(largo);
        }
        return null;
    }

    private static double[] buscar(String t) {
        String d = URLDecoder.decode(t.replace("+", "%2B"), StandardCharsets.UTF_8);
        for (Pattern p : new Pattern[]{SUELTO, LUGAR, PARAM, ARROBA}) {
            Matcher m = p.matcher(d);
            if (m.find()) {
                try {
                    double lat = Double.parseDouble(m.group(1)), lng = Double.parseDouble(m.group(2));
                    if (Math.abs(lat) <= 90 && Math.abs(lng) <= 180 && !(lat == 0 && lng == 0)) return new double[]{lat, lng};
                } catch (NumberFormatException ignored) { }
            }
        }
        return null;
    }

    private static boolean esCorto(String t) {
        try {
            String h = URI.create(t).getHost();
            return h != null && (h.equalsIgnoreCase("maps.app.goo.gl") || h.equalsIgnoreCase("goo.gl"));
        } catch (IllegalArgumentException e) { return false; }
    }

    private static boolean deGoogle(String h) {
        h = h.toLowerCase(Locale.ROOT);
        return h.equals("maps.app.goo.gl") || h.equals("goo.gl") || h.equals("google.com") || h.endsWith(".google.com")
                || h.matches("(www\\.|maps\\.)?google\\.com\\.pe");
    }

    /** Sigue hasta 4 redirecciones, solo por dominios de Google, y devuelve el link final. */
    private static String expandir(String url) {
        String actual = url;
        for (int i = 0; i < 4; i++) {
            try {
                URI u = URI.create(actual);
                if (!"https".equalsIgnoreCase(u.getScheme()) || u.getHost() == null || !deGoogle(u.getHost())) return null;
                HttpURLConnection c = (HttpURLConnection) u.toURL().openConnection();
                c.setInstanceFollowRedirects(false);
                c.setConnectTimeout(4000); c.setReadTimeout(4000);
                c.setRequestMethod("GET");
                c.setRequestProperty("User-Agent", "Mozilla/5.0 (SDP)");
                int code = c.getResponseCode();
                String loc = c.getHeaderField("Location");
                c.disconnect();
                if (code / 100 != 3 || loc == null) return actual;
                if (buscar(loc) != null) return loc;
                actual = u.resolve(loc).toString();
            } catch (Exception e) { return null; }
        }
        return actual;
    }
}
