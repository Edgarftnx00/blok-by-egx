package com.egxgio.sinanuncios;

import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Tests de lógica en JVM (sin dispositivo): java LogicTest [ruta blocklist] */
public class LogicTest {
    static int pass = 0, fail = 0;

    static void check(String name, boolean ok) {
        if (ok) { pass++; } else { fail++; System.out.println("FAIL: " + name); }
    }

    static byte[] dnsQuery(String domain, int id) {
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        out.write(id >> 8); out.write(id & 0xFF);
        out.write(0x01); out.write(0x00);
        out.write(0); out.write(1);
        out.write(0); out.write(0); out.write(0); out.write(0); out.write(0); out.write(0);
        for (String label : domain.split("\\.")) {
            out.write(label.length());
            for (char c : label.toCharArray()) out.write(c);
        }
        out.write(0); out.write(0); out.write(1); out.write(0); out.write(1);
        return out.toByteArray();
    }

    public static void main(String[] args) throws Exception {
        // --- Estado deseado / reinicio del servicio ---
        check("apagado no se reenciende solo",
                NetPolicy.restoreAction(NetPolicy.DESIRED_OFF, 0, 1000) == NetPolicy.DESIRED_OFF);
        check("encendido se restaura",
                NetPolicy.restoreAction(NetPolicy.DESIRED_ON, 0, 1000) == NetPolicy.DESIRED_ON);
        check("pausa vigente sigue en pausa",
                NetPolicy.restoreAction(NetPolicy.DESIRED_PAUSED, 5000, 1000) == NetPolicy.DESIRED_PAUSED);
        check("pausa vencida reanuda",
                NetPolicy.restoreAction(NetPolicy.DESIRED_PAUSED, 500, 1000) == NetPolicy.DESIRED_ON);
        check("estado raro = apagado",
                NetPolicy.restoreAction(99, 0, 1000) == NetPolicy.DESIRED_OFF);

        // --- Cambio de red ---
        check("WiFi->datos reconstruye túnel",
                NetPolicy.shouldRebuildTunnel(true, 111, 222));
        check("misma red no reconstruye",
                !NetPolicy.shouldRebuildTunnel(true, 111, 111));
        check("apagado no reconstruye",
                !NetPolicy.shouldRebuildTunnel(false, 111, 222));
        check("primera red no reconstruye",
                !NetPolicy.shouldRebuildTunnel(true, 0, 222));
        check("sin red nueva no reconstruye",
                !NetPolicy.shouldRebuildTunnel(true, 111, 0));

        // --- Orden DNS con respaldos (fail-open) ---
        List<String> order = NetPolicy.upstreamOrder(
                new String[]{"9.9.9.9", "149.112.112.112"},
                new String[]{"1.1.1.1", "8.8.8.8", "9.9.9.9"});
        check("elegido primero, respaldos después, sin duplicados",
                order.equals(Arrays.asList("9.9.9.9", "149.112.112.112", "1.1.1.1", "8.8.8.8")));
        check("sin elegidos usa respaldos",
                NetPolicy.upstreamOrder(null, new String[]{"1.1.1.1"})
                        .equals(Arrays.asList("1.1.1.1")));
        check("nulos/vacíos ignorados",
                NetPolicy.upstreamOrder(new String[]{null, ""}, null).isEmpty());

        // --- Respuestas de error DNS ---
        byte[] q = dnsQuery("ejemplo.com", 0x1234);
        byte[] servfail = NetPolicy.buildErrorResponse(q, 2);
        check("SERVFAIL conserva ID", servfail[0] == 0x12 && servfail[1] == 0x34);
        check("SERVFAIL rcode=2", (servfail[3] & 0x0F) == 2);
        check("SERVFAIL es respuesta", (servfail[2] & 0x80) != 0);
        check("SERVFAIL sin respuestas", servfail[6] == 0 && servfail[7] == 0);
        byte[] nx = AdBlockVpnService.buildNxDomain(q);
        check("NXDOMAIN rcode=3", (nx[3] & 0x0F) == 3);
        check("parseo de dominio",
                "ads.ejemplo.com".equals(
                        AdBlockVpnService.parseQuestionName(dnsQuery("ads.ejemplo.com", 7))));
        check("paquete corrupto no crashea",
                NetPolicy.buildErrorResponse(new byte[]{1, 2, 3}, 2).length == 0);
        check("pregunta truncada no crashea",
                AdBlockVpnService.parseQuestionName(new byte[13]) == null);

        // --- Aviso de DNS privado: solo modo servidor/hostname ---
        check("automático activo no avisa",
                !NetPolicy.shouldWarnPrivateDns("opportunistic", null));
        check("automático con nombre residual no avisa",
                !NetPolicy.shouldWarnPrivateDns("opportunistic", "dns.ejemplo.com"));
        check("desactivado no avisa",
                !NetPolicy.shouldWarnPrivateDns("off", null));
        check("servidor especificado avisa",
                NetPolicy.shouldWarnPrivateDns("hostname", "dns.ejemplo.com"));
        check("servidor especificado avisa aunque falte nombre",
                NetPolicy.shouldWarnPrivateDns("hostname", null));
        check("sin modo pero nombre estricto avisa",
                NetPolicy.shouldWarnPrivateDns(null, "dns.ejemplo.com"));
        check("sin modo ni nombre no avisa",
                !NetPolicy.shouldWarnPrivateDns(null, null));
        check("nombre vacío no avisa",
                !NetPolicy.shouldWarnPrivateDns("", "  "));

        // --- Bloqueo por sufijo / falsos positivos ---
        Set<String> set = new HashSet<>(Arrays.asList("doubleclick.net", "ads.ejemplo.com"));
        check("subdominio bloqueado", BlockList.matchesSuffix("x.doubleclick.net", set));
        check("parecido no bloqueado", !BlockList.matchesSuffix("notdoubleclick.net", set));
        check("padre no bloqueado por hijo", !BlockList.matchesSuffix("ejemplo.com", set));

        // --- Lista real: raíces que nunca deben caer ---
        if (args.length > 0) {
            Set<String> real = new HashSet<>();
            for (String line : Files.readAllLines(Paths.get(args[0]))) {
                line = line.trim();
                if (!line.isEmpty() && !line.startsWith("#")) real.add(line);
            }
            check("lista real grande", real.size() > 50000);
            String[] mustPass = {"whatsapp.net", "instagram.com", "facebook.com",
                    "tiktok.com", "google.com", "youtube.com", "mercadolibre.com.mx",
                    "bbva.mx", "banamex.com", "banorte.com", "github.com",
                    "connectivitycheck.gstatic.com"};
            for (String d : mustPass) {
                check("pasa " + d, !BlockList.matchesSuffix(d, real));
            }
            String[] mustBlock = {"doubleclick.net", "googleadservices.com"};
            for (String d : mustBlock) {
                check("bloquea " + d, BlockList.matchesSuffix(d, real));
            }
        }

        // --- Navegador integrado: dirección/búsqueda y bloqueo ---
        check("navegador: dominio se abre con https",
                "https://ejemplo.com".equals(
                        NetPolicy.normalizeBrowserInput("ejemplo.com")));
        check("navegador: URL completa se respeta",
                "https://ejemplo.com/pagina".equals(
                        NetPolicy.normalizeBrowserInput("https://ejemplo.com/pagina")));
        check("navegador: texto se busca",
                NetPolicy.normalizeBrowserInput("playeras oversize")
                        .startsWith("https://duckduckgo.com/?q="));
        check("navegador: vacío no navega",
                NetPolicy.normalizeBrowserInput("   ") == null);
        check("navegador: host en minúsculas",
                "ads.ejemplo.com".equals(
                        NetPolicy.browserHost("https://ADS.Ejemplo.com/x.js")));
        check("navegador: data no tiene host",
                NetPolicy.browserHost("data:text/html,hola") == null);
        check("navegador: subrecurso de anuncios se bloquea",
                NetPolicy.shouldBlockBrowserRequest(
                        "https://doubleclick.net/ad.js", false, true));
        check("navegador: página principal nunca se bloquea",
                !NetPolicy.shouldBlockBrowserRequest(
                        "https://doubleclick.net/", true, true));
        check("navegador: sitio bueno pasa",
                !NetPolicy.shouldBlockBrowserRequest(
                        "https://ejemplo.com/logo.png", false, false));
        check("navegador: blob interno pasa",
                !NetPolicy.shouldBlockBrowserRequest(
                        "blob:https://ejemplo.com/123", false, true));

        // --- Buscador a elegir y modo privado ---
        check("buscador: DuckDuckGo por defecto",
                NetPolicy.searchUrl(0, "hola mundo")
                        .startsWith("https://duckduckgo.com/?q=hola"));
        check("buscador: Google",
                NetPolicy.searchUrl(1, "hola mundo")
                        .startsWith("https://www.google.com/search?q=hola"));
        check("buscador: Bing",
                NetPolicy.searchUrl(2, "hola mundo")
                        .startsWith("https://www.bing.com/search?q=hola"));
        check("buscador: índice raro cae a DuckDuckGo",
                NetPolicy.clampSearchEngine(99) == 0
                        && NetPolicy.clampSearchEngine(-1) == 0);
        check("buscador: texto usa el buscador elegido",
                NetPolicy.normalizeBrowserInput("playeras oversize", 1)
                        .startsWith("https://www.google.com/search?q="));
        check("buscador: dominio no se busca aunque haya buscador",
                "https://ejemplo.com".equals(
                        NetPolicy.normalizeBrowserInput("ejemplo.com", 2)));
        check("privado: no guarda datos",
                !NetPolicy.browserSavesData(true));
        check("normal: sí guarda datos",
                NetPolicy.browserSavesData(false));
        check("privado: borra todo al salir",
                NetPolicy.clearBrowserDataOnExit(true));
        check("normal: no borra al salir",
                !NetPolicy.clearBrowserDataOnExit(false));

        // --- Descargar: solo archivo directo público ---
        check("descargar: mp4 directo",
                NetPolicy.downloadDecision("https://ejemplo.com/video.mp4")
                        == NetPolicy.DOWNLOAD_DIRECT);
        check("descargar: webm con parámetros",
                NetPolicy.downloadDecision("https://cdn.ejemplo.com/v.webm?token=abc")
                        == NetPolicy.DOWNLOAD_DIRECT);
        check("descargar: instagram sin archivo directo avisa",
                NetPolicy.downloadDecision("https://www.instagram.com/reel/ABC123/")
                        == NetPolicy.DOWNLOAD_SOCIAL);
        check("descargar: tiktok sin archivo directo avisa",
                NetPolicy.downloadDecision("https://www.tiktok.com/@alguien/video/123")
                        == NetPolicy.DOWNLOAD_SOCIAL);
        check("descargar: x sin archivo directo avisa",
                NetPolicy.downloadDecision("https://x.com/alguien/status/123")
                        == NetPolicy.DOWNLOAD_SOCIAL);
        check("descargar: página normal no es video",
                NetPolicy.downloadDecision("https://ejemplo.com/pagina")
                        == NetPolicy.DOWNLOAD_INVALID);
        check("descargar: texto no es enlace",
                NetPolicy.downloadDecision("hola mundo")
                        == NetPolicy.DOWNLOAD_INVALID);
        check("descargar: nombre limpio",
                "mi-video.mp4".equals(NetPolicy.directVideoFileName(
                        "https://ejemplo.com/mi%20video.mp4")));
        check("descargar: sin nombre usa navblok-video",
                "navblok-video.webm".equals(NetPolicy.directVideoFileName(
                        "https://ejemplo.com/.webm")));
        check("descargar: extensión falsa no pasa",
                NetPolicy.directVideoFileName(
                        "https://ejemplo.com/video.mp4.exe") == null);

        // --- Compartir desde otra app: extraer enlace ---
        check("compartir: enlace entre texto",
                "https://ejemplo.com/video.mp4".equals(NetPolicy.extractFirstUrl(
                        "Mira esto https://ejemplo.com/video.mp4 está bueno")));
        check("compartir: quita punto final",
                "https://ejemplo.com/v.webm".equals(NetPolicy.extractFirstUrl(
                        "Descarga: https://ejemplo.com/v.webm.")));
        check("compartir: primer enlace gana",
                "https://a.com/1.mp4".equals(NetPolicy.extractFirstUrl(
                        "https://a.com/1.mp4 y https://b.com/2.mp4")));
        check("compartir: sin enlace devuelve null",
                NetPolicy.extractFirstUrl("solo texto sin enlace") == null);
        check("compartir: enlace social se extrae para avisar",
                "https://www.tiktok.com/@x/video/1".equals(
                        NetPolicy.extractFirstUrl(
                                "video https://www.tiktok.com/@x/video/1 #fyp")));

        // --- Complementos propios del navegador ---
        check("complementos: modo oscuro inyecta estilo reversible",
                BrowserAddons.darkModeScript(true).contains("navblok-dark")
                        && BrowserAddons.darkModeScript(true).contains("invert(1)"));
        check("complementos: apagar modo oscuro quita el estilo",
                BrowserAddons.darkModeScript(false).contains("remove()")
                        && !BrowserAddons.darkModeScript(false).contains("invert"));
        check("complementos: huecos usa selectores seguros",
                BrowserAddons.hideAdGapsScript(true).contains("adsbygoogle")
                        && BrowserAddons.hideAdGapsScript(true)
                                .contains("div-gpt-ad")
                        && !BrowserAddons.hideAdGapsScript(true)
                                .contains("[class*='ad']"));
        check("complementos: comillas de selectores van escapadas en JS",
                BrowserAddons.hideAdGapsScript(true)
                        .contains("[id^=\\'div-gpt-ad\\']"));
        check("complementos: apagar huecos quita el estilo",
                BrowserAddons.hideAdGapsScript(false).contains("remove()"));
        check("complementos: aplicar al cargar combina interruptores",
                BrowserAddons.applyOnLoadScript(true, false)
                        .contains("navblok-dark"));
        check("complementos: velocidad 1.5x en el script",
                BrowserAddons.videoSpeedScript(1.5).contains("playbackRate=1.5"));
        check("complementos: velocidad rara cae a 1x",
                BrowserAddons.clampVideoSpeed(9.0) == 1.0
                        && BrowserAddons.videoSpeedScript(9.0)
                                .contains("playbackRate=1;"));
        check("complementos: índice de velocidad raro cae a 1x",
                BrowserAddons.clampVideoSpeedIndex(99) == 0
                        && BrowserAddons.clampVideoSpeedIndex(2) == 2);
        check("complementos: traducir codifica la URL",
                BrowserAddons.translateUrl("https://ejemplo.com/a%20b?x=1&y=2")
                        .startsWith("https://translate.google.com/translate")
                        && BrowserAddons.translateUrl(
                                "https://ejemplo.com/a%20b?x=1&y=2")
                                .contains("tl=es"));
        check("complementos: no traduce páginas internas",
                BrowserAddons.translateUrl("about:blank") == null
                        && BrowserAddons.translateUrl("data:text/html,x") == null
                        && BrowserAddons.translateUrl(null) == null);
        check("complementos: lector extrae sin scripts externos",
                BrowserAddons.readerExtractScript().contains("querySelectorAll")
                        && !BrowserAddons.readerExtractScript().contains("http"));
        check("complementos: decodifica resultado JS con saltos",
                "Hola\nmundo".equals(BrowserAddons.decodeJsStringResult(
                        "\"Hola\\nmundo\"")));
        check("complementos: decodifica unicode y comillas",
                "á \"sí\"".equals(BrowserAddons.decodeJsStringResult(
                        "\"\\u00e1 \\\"s\\u00ed\\\"\"")));
        check("complementos: resultado nulo o raro no crashea",
                BrowserAddons.decodeJsStringResult("null").isEmpty()
                        && BrowserAddons.decodeJsStringResult(null).isEmpty()
                        && BrowserAddons.decodeJsStringResult("42").isEmpty());
        check("complementos: lector escapa HTML de la página",
                BrowserAddons.readerHtml("Título <b>x</b>\n\n"
                        + "Texto con <script>alert(1)</script> y & símbolos.")
                        .contains("&lt;script&gt;")
                        && !BrowserAddons.readerHtml("T\n\n<script>x</script>")
                                .contains("<script>"));
        check("complementos: lector sin texto avisa en simple",
                BrowserAddons.readerHtml("")
                        .contains("No se encontró texto"));
        check("complementos: scripts van protegidos con try/catch",
                BrowserAddons.darkModeScript(true).contains("try{")
                        && BrowserAddons.videoSpeedScript(2.0).contains("catch")
                        && BrowserAddons.readerExtractScript().contains("catch"));

        System.out.println("Tests: " + pass + " pass / " + fail + " fail");
        if (fail > 0) System.exit(1);
    }
}
