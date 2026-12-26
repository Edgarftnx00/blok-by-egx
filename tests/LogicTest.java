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
        check("navegador: página principal normal no se bloquea",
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


        // --- v3.0: actualización desde GitHub ---
        check("v3: 3.0 es más nueva que 2.7",
                V3Policy.isNewer("v3.0", "2.7"));
        check("v3: 2.6.1 no es más nueva que 3.0",
                !V3Policy.isNewer("v2.6.1", "3.0"));
        check("v3: misma versión no avisa",
                !V3Policy.isNewer("v3.0", "3.0"));
        check("v3: 3.0.1 gana a 3.0",
                V3Policy.compareVersions("3.0.1", "3.0") > 0);
        check("v3: versión rara no avisa",
                !V3Policy.isNewer("basura", "3.0")
                        && !V3Policy.isNewer(null, "3.0"));
        String releaseJson = "{\"tag_name\":\"v3.1\",\"assets\":[{"
                + "\"browser_download_url\":\"https://github.com/Edgarftnx00/"
                + "navblok/releases/download/v3.1/NavBLOK.apk\"}]}";
        check("v3: lee tag del release",
                "v3.1".equals(V3Policy.releaseTag(releaseJson)));
        check("v3: lee APK del release solo de github.com",
                V3Policy.releaseApkUrl(releaseJson).endsWith("NavBLOK.apk")
                        && V3Policy.releaseApkUrl(
                                "{\"browser_download_url\":\"https://malo.com/x.apk\"}")
                                == null);
        check("v3: JSON roto no crashea",
                V3Policy.releaseTag("{roto") == null
                        && V3Policy.releaseApkUrl(null) == null);
        // --- v3.3: botón de actualización visible y estados ---
        check("v3.3: con APK hay botón Descargar e instalar",
                V3Policy.updateUiState("v3.2", "3.1",
                        "https://github.com/Edgarftnx00/navblok/releases/"
                                + "download/v3.2/NavBLOK.apk") == 1);
        check("v3.3: sin APK se abre página de descarga",
                V3Policy.updateUiState("v3.2", "3.1", "") == 2
                        && V3Policy.updateUiState("v3.2", "3.1",
                                "https://malo.com/x.apk") == 2);
        check("v3.3: misma versión no muestra botón",
                V3Policy.updateUiState("v3.3", "3.3",
                        "https://github.com/x/NavBLOK.apk") == 0
                        && V3Policy.updateUiState(null, "3.3", null) == 0);
        check("v3.3: URL del release solo con tag válido",
                "https://github.com/Edgarftnx00/navblok/releases/tag/v3.2"
                        .equals(V3Policy.releasePageUrl("v3.2"))
                        && V3Policy.releasePageUrl("basura") == null
                        && V3Policy.releasePageUrl(null) == null);
        check("v3.3: progreso de descarga",
                V3Policy.downloadPercent(0, 1000) == 0
                        && V3Policy.downloadPercent(500, 1000) == 50
                        && V3Policy.downloadPercent(2000, 1000) == 100
                        && V3Policy.downloadPercent(10, 0) == -1);
        check("v3.3: 3.2 ya no avisa en 3.3 (sin aviso eterno)",
                !V3Policy.isNewer("v3.2", "3.3")
                        && V3Policy.isNewer("v3.4", "3.3"));
        check("v3: revisión automática máximo 1 vez al día",
                V3Policy.updateCheckDue(0, 1000)
                        && !V3Policy.updateCheckDue(1000, 1000 + 3600000)
                        && V3Policy.updateCheckDue(1000, 1000 + 86400000));

        // --- v3.0: DNS cifrado con respaldo ---
        check("v3: DoH Cloudflare/Google/Quad9",
                V3Policy.dohUrl(0).contains("1.1.1.1")
                        && V3Policy.dohUrl(1).contains("8.8.8.8")
                        && V3Policy.dohUrl(2).contains("9.9.9.9")
                        && V3Policy.dohUrl(99) == null);
        byte[] dohResp = NetPolicy.buildErrorResponse(q, 0);
        check("v3: respuesta DoH válida con mismo ID",
                V3Policy.validDnsResponse(dohResp, 0x1234));
        check("v3: respuesta DoH con otro ID se rechaza y cae a DNS normal",
                !V3Policy.validDnsResponse(dohResp, 0x9999)
                        && !V3Policy.validDnsResponse(new byte[3], 1)
                        && !V3Policy.validDnsResponse(null, 1));

        // --- v3.0: anti-phishing / anti-minería ---
        check("v3: seguridad bloquea phishing listado",
                V3Policy.shouldBlockSecurity(true, "banco-falso.example.com", true));
        check("v3: seguridad apagada no bloquea",
                !V3Policy.shouldBlockSecurity(false, "banco-falso.example.com", true));
        check("v3: bancos y redes protegidos nunca caen por seguridad",
                !V3Policy.shouldBlockSecurity(true, "bbva.mx", true)
                        && !V3Policy.shouldBlockSecurity(true, "www.banamex.com", true)
                        && !V3Policy.shouldBlockSecurity(true, "instagram.com", true)
                        && !V3Policy.shouldBlockSecurity(true, "web.whatsapp.com", true)
                        && !V3Policy.shouldBlockSecurity(true, "mercadolibre.com.mx", true));
        check("v3: parecido a banco no queda protegido por error",
                !V3Policy.isProtectedDomain("bbva-mx-seguro.example.com")
                        && V3Policy.shouldBlockSecurity(
                                true, "bbva-mx-seguro.example.com", true));
        if (args.length > 1) {
            Set<String> sec = new HashSet<>();
            for (String line : Files.readAllLines(Paths.get(args[1]))) {
                line = line.trim();
                if (!line.isEmpty() && !line.startsWith("#")) sec.add(line);
            }
            check("v3: semilla de seguridad embebida real", sec.size() > 300);
            String[] mustPassSec = {"bbva.mx", "banamex.com", "banorte.com",
                    "instagram.com", "facebook.com", "whatsapp.com",
                    "tiktok.com", "google.com", "youtube.com", "github.com",
                    "mercadolibre.com.mx", "x.com"};
            boolean secClean = true;
            for (String good : mustPassSec) {
                if (BlockList.matchesSuffix(good, sec)
                        && V3Policy.shouldBlockSecurity(true, good, true)) {
                    secClean = false;
                }
            }
            check("v3: semilla no bloquea bancos ni redes", secClean);
        }

        // --- v3.0: favoritos e historial ---
        String fav = V3Policy.addEntry("", "Ejemplo", "https://ejemplo.com/", 100);
        fav = V3Policy.addEntry(fav, "Otro", "https://otro.com/pagina", 100);
        check("v3: favoritos reciente primero",
                V3Policy.parseEntries(fav).size() == 2
                        && V3Policy.parseEntries(fav).get(0)[1]
                                .equals("https://otro.com/pagina"));
        fav = V3Policy.addEntry(fav, "Ejemplo 2", "https://ejemplo.com/", 100);
        check("v3: favorito duplicado no se repite",
                V3Policy.parseEntries(fav).size() == 2
                        && V3Policy.parseEntries(fav).get(0)[0].equals("Ejemplo 2"));
        check("v3: quitar favorito",
                V3Policy.parseEntries(
                        V3Policy.removeEntry(fav, "https://ejemplo.com/")).size() == 1);
        check("v3: historial recorta al máximo",
                V3Policy.parseEntries(V3Policy.addEntry(
                        "A\thttps://a.com\nB\thttps://b.com",
                        "C", "https://c.com", 2)).size() == 2);
        check("v3: líneas corruptas de historial se ignoran",
                V3Policy.parseEntries("basura\nX\tno-es-url\nY\thttps://y.com")
                        .size() == 1);
        check("v3: modo privado no guarda historial",
                !V3Policy.shouldRecordHistory(true, "https://ejemplo.com")
                        && V3Policy.shouldRecordHistory(false, "https://ejemplo.com")
                        && !V3Policy.shouldRecordHistory(false, "about:blank"));
        check("v3: título con saltos no rompe el guardado",
                V3Policy.parseEntries(V3Policy.addEntry(
                        "", "Hola\nmundo\tx", "https://ejemplo.com", 10)).size() == 1);

        // --- REGRESIÓN Edgar: que no quite el internet ---
        check("regresión: apagar datos (sin red) responde error rápido, no cuelga",
                NetPolicy.buildErrorResponse(q, 2).length >= 12);
        check("regresión: encender datos / WiFi->datos reconstruye túnel",
                NetPolicy.shouldRebuildTunnel(true, 10, 20)
                        && NetPolicy.shouldRebuildTunnel(true, 20, 10));
        check("regresión: fail-open con respaldos DNS si el elegido cae",
                NetPolicy.upstreamOrder(new String[]{"1.1.1.1"},
                        new String[]{"8.8.8.8", "9.9.9.9"}).size() == 3);
        check("regresión: DNS privado Automático NO avisa, hostname sí",
                !NetPolicy.shouldWarnPrivateDns("opportunistic", null)
                        && NetPolicy.shouldWarnPrivateDns("hostname", "dns.x.com"));
        check("regresión: pausa vigente no se pierde y vencida reanuda",
                NetPolicy.restoreAction(NetPolicy.DESIRED_PAUSED, 9000, 1000)
                        == NetPolicy.DESIRED_PAUSED
                        && NetPolicy.restoreAction(NetPolicy.DESIRED_PAUSED, 500, 1000)
                        == NetPolicy.DESIRED_ON);
        check("regresión: apagado limpio no se reenciende solo",
                NetPolicy.restoreAction(NetPolicy.DESIRED_OFF, 0, 1000)
                        == NetPolicy.DESIRED_OFF);
        check("regresión: contador/NXDOMAIN conserva ID de la consulta",
                nx[0] == 0x12 && nx[1] == 0x34);
        check("regresión: navegador no bloquea página principal",
                !NetPolicy.shouldBlockBrowserRequest(
                        "https://ejemplo.com", true, true));
        check("regresión: descargar/compartir sigue solo directo público",
                NetPolicy.downloadDecision("https://cdn.ejemplo.com/v.mp4")
                        == NetPolicy.DOWNLOAD_DIRECT
                        && NetPolicy.downloadDecision(
                                "https://www.tiktok.com/@x/video/1")
                        == NetPolicy.DOWNLOAD_SOCIAL);
        check("regresión: modo privado no guarda y limpia al salir",
                !NetPolicy.browserSavesData(true)
                        && NetPolicy.clearBrowserDataOnExit(true)
                        && NetPolicy.browserSavesData(false));

        // --- v3.1: anti-salto DoH de Chrome (prueba 6% de Edgar) ---
        check("v3.1: dns.google es endpoint DoH",
                NetPolicy.isDohDomain("dns.google"));
        check("v3.1: mozilla/chrome.cloudflare-dns.com caen por sufijo",
                NetPolicy.isDohDomain("mozilla.cloudflare-dns.com")
                        && NetPolicy.isDohDomain("chrome.cloudflare-dns.com"));
        check("v3.1: quad9/opendns/nextdns DoH detectados",
                NetPolicy.isDohDomain("dns.quad9.net")
                        && NetPolicy.isDohDomain("doh.opendns.com")
                        && NetPolicy.isDohDomain("dns.nextdns.io"));
        check("v3.1: servicios raíz NO se bloquean",
                !NetPolicy.isDohDomain("google.com")
                        && !NetPolicy.isDohDomain("www.google.com")
                        && !NetPolicy.isDohDomain("cloudflare.com")
                        && !NetPolicy.isDohDomain("quad9.net")
                        && !NetPolicy.isDohDomain("opendns.com")
                        && !NetPolicy.isDohDomain("nextdns.io")
                        && !NetPolicy.isDohDomain("whatsapp.net")
                        && !NetPolicy.isDohDomain("bbva.mx"));
        check("v3.1: anti-salto respeta interruptor y lista blanca",
                NetPolicy.shouldBlockDohBypass(true, "dns.google", false)
                        && !NetPolicy.shouldBlockDohBypass(false, "dns.google", false)
                        && !NetPolicy.shouldBlockDohBypass(true, "dns.google", true));
        check("v3.1: navegador intercepta subrecurso DoH, no página principal",
                NetPolicy.shouldBlockBrowserRequest(
                        "https://dns.google/dns-query", false, true)
                        && !NetPolicy.shouldBlockBrowserRequest(
                                "https://dns.google/", true, true));

        // --- v3.2: anti-salto por IP + regresión lista 97% ---
        check("v3.2: IPs DoH conocidas detectadas v4/v6",
                NetPolicy.isDohIp("8.8.8.8") && NetPolicy.isDohIp("1.1.1.1")
                        && NetPolicy.isDohIp("208.67.222.222")
                        && NetPolicy.isDohIp("2620:fe::fe")
                        && NetPolicy.isDohIp("2620:00fe:0000:0000:0000:0000:0000:00fe"));
        check("v3.2: RST solo 443 a IP DoH con anti-salto, nunca general",
                NetPolicy.shouldRstTcp("8.8.8.8", 443, true)
                        && !NetPolicy.shouldRstTcp("8.8.8.8", 443, false)
                        && !NetPolicy.shouldRstTcp("142.250.80.46", 443, true)
                        && !NetPolicy.shouldRstTcp("8.8.8.8", 80, true));
        check("v3.2: UDP 443 DoH se descarta, DNS 53 protegido no se corta",
                NetPolicy.shouldDropUdp443("1.1.1.1", 443, true)
                        && !NetPolicy.shouldDropUdp443("1.1.1.1", 53, true)
                        && !NetPolicy.shouldDropUdp443("1.1.1.1", 443, false));
        check("v3.2: lista actualizada chica no reemplaza embebida 97%",
                !NetPolicy.updatedListUsable(2000, 114937)
                        && !NetPolicy.updatedListUsable(49999, 114937)
                        && NetPolicy.updatedListUsable(113322, 114937));
        check("v3.2: regresión internet/fail-open/cambio red/pausa",
                NetPolicy.buildErrorResponse(nx, 2).length >= 12
                        && NetPolicy.shouldRebuildTunnel(true, 1, 2)
                        && !NetPolicy.shouldRebuildTunnel(true, 2, 2)
                        && NetPolicy.restoreAction(NetPolicy.DESIRED_PAUSED,
                                9000, 1000) == NetPolicy.DESIRED_PAUSED);


        // --- v3.4: aprendizaje local seguro ---
        check("v3.4: subdominio obvio es fuerte",
                LearnPolicy.score("adserver.ejemplo-ads.com") == 2
                        && LearnPolicy.score("popunder.red-rara.net") == 2);
        check("v3.4: analytics repetido es candidato, no auto",
                LearnPolicy.isCandidate("analytics.sitio.com", 3)
                        && !LearnPolicy.shouldAutoBlock("analytics.sitio.com", 99));
        check("v3.4: auto solo obvio y 5+ veces",
                LearnPolicy.shouldAutoBlock("adserver.red-rara.com", 5)
                        && !LearnPolicy.shouldAutoBlock("adserver.red-rara.com", 4));
        check("v3.4: nunca raíces ni servicios conocidos",
                LearnPolicy.score("ejemplo.com") == 0
                        && LearnPolicy.score("ads.google.com") == 0
                        && LearnPolicy.score("metrics.data.hicloud.com") == 0
                        && LearnPolicy.score("analytics.spotify.com") == 0
                        && LearnPolicy.score("tracking.bbva.mx") == 0
                        && LearnPolicy.score("ads.whatsapp.net") == 0
                        && LearnPolicy.score("banner.gob.mx") == 0
                        && LearnPolicy.score("click.mercadolibre.com.mx") == 0);
        check("v3.4: dominio normal no es candidato",
                LearnPolicy.score("www.noticias.com.mx") == 0
                        && LearnPolicy.score("api.clima.com") == 0
                        && LearnPolicy.score("correo.universidad.edu.mx") == 0);
        check("v3.4: lista externa no tumba raíces protegidas",
                LearnPolicy.breaksProtectedRoot("google.com")
                        && LearnPolicy.breaksProtectedRoot("com.mx")
                        && LearnPolicy.breaksProtectedRoot("bbva.mx")
                        && !LearnPolicy.breaksProtectedRoot("ads.doubleclick.net")
                        && !LearnPolicy.breaksProtectedRoot("metrics.data.hicloud.com"));
        check("v3.4: falsos positivos amplios protegidos",
                !LearnPolicy.breaksProtectedRoot("telemetry.ejemplo.com")
                        && V3Policy.isProtectedDomain("open.spotify.com")
                        && V3Policy.isProtectedDomain("www.youtube.com")
                        && V3Policy.isProtectedDomain("web.whatsapp.com")
                        && V3Policy.isProtectedDomain("www.banorte.com")
                        && V3Policy.isProtectedDomain("www.gob.mx")
                        && V3Policy.isProtectedDomain("www.honor.com"));


        // --- v3.4 fail-open absoluto (reporte: sin internet otra vez) ---
        check("v3.4: TCP al DNS falso se rechaza rápido, no cuelga",
                NetPolicy.shouldRstTcp("10.0.0.1", 53, true)
                        && NetPolicy.shouldRstTcp("10.0.0.1", 853, true)
                        && NetPolicy.shouldRstTcp("fd00::1", 853, false));
        check("v3.4: TCP normal jamás se corta",
                !NetPolicy.shouldRstTcp("142.250.80.46", 443, true)
                        && !NetPolicy.shouldRstTcp("142.250.80.46", 53, true)
                        && !NetPolicy.shouldRstTcp("10.0.0.2", 443, true));
        check("v3.4: salud DNS por tiempo sostenido (v3.7)",
                NetPolicy.dnsHealthAction(1000, 1000 + 29000, false, true) == 0
                && NetPolicy.dnsHealthAction(1000, 1000 + 30000, false, true) == 1
                && NetPolicy.dnsHealthAction(1000, 1000 + 45000, true, true) == 0
                && NetPolicy.dnsHealthAction(1000, 1000 + 60000, true, true) == 2);

        // --- v3.5: anuncios rapidísimos solo en navegador ---
        String fastOn = BrowserAddons.fastAdsScript(true);
        check("v3.5: detecta anuncio por marcas visibles",
                fastOn.contains("ad-showing")
                        && fastOn.contains(".ytp-ad-player-overlay")
                        && fastOn.contains("adForVideo(v)"));
        check("v3.5: silencia y acelera solo con anuncio activo",
                fastOn.contains("if(!visible(v)||!adForVideo(v))")
                        && fastOn.contains("v.muted=true")
                        && fastOn.contains("v.playbackRate=8"));
        check("v3.5: pulsa Saltar solo visible y habilitado",
                fastOn.contains(".ytp-skip-ad-button")
                        && fastOn.contains("visible(skipBtns[i])")
                        && fastOn.contains("!skipBtns[i].disabled")
                        && fastOn.contains("skipBtns[i].click()"));
        check("v3.5: restaura velocidad volumen y silencio",
                fastOn.contains("__navblokOrig")
                        && fastOn.contains("v.playbackRate=v.__navblokOrig.rate")
                        && fastOn.contains("v.volume=v.__navblokOrig.volume")
                        && fastOn.contains("v.muted=v.__navblokOrig.muted"));
        check("v3.5: vigilante idempotente y reversible al apagar",
                fastOn.contains("window.__navblokFastAds.timer")
                        && fastOn.contains("setInterval(tick,250)")
                        && BrowserAddons.fastAdsScript(false)
                                .contains("clearInterval")
                        && BrowserAddons.fastAdsScript(false)
                                .contains("restoreAll()"));
        check("v3.5: se aplica al cargar y script protegido",
                BrowserAddons.applyOnLoadScript(false, false, true)
                        .contains("__navblokFastAds")
                        && !BrowserAddons.applyOnLoadScript(false, false, false)
                                .contains("setInterval(tick,250)")
                        && fastOn.contains("try{")
                        && fastOn.contains("catch(e)"));

        // --- v3.6: bloqueo máximo sin romper raíces ni internet ---
        String gaps36 = BrowserAddons.hideAdGapsScript(true);
        check("v3.6: cosméticos seguros ampliados",
                gaps36.contains("ad-container")
                        && gaps36.contains("data-google-query-id")
                        && gaps36.contains("amazon-adsystem.com")
                        && gaps36.contains("taboola.com")
                        && !gaps36.contains("[class*='ad']")
                        && BrowserAddons.hideAdGapsScript(false)
                                .contains("old.remove()"));
        check("v3.6: raíces protegidas no se rompen",
                LearnPolicy.breaksProtectedRoot("facebook.com")
                        && LearnPolicy.breaksProtectedRoot("google.com")
                        && !LearnPolicy.breaksProtectedRoot("ads.example.com"));

        // --- v3.6: casinos y apuestas ---
        // Semilla embebida en la lista propia: bloquea desde la
        // instalación; la lista grande Gambling se descarga al
        // actualizar. Draftea (app de Edgar) no va en la semilla.
        Set<String> ownList = new HashSet<>();
        for (String path : new String[]{"navblok-blocklist.txt",
                "assets/navblok-blocklist.txt"}) {
            try {
                for (String line : Files.readAllLines(Paths.get(path))) {
                    line = line.trim().toLowerCase();
                    if (!line.isEmpty() && !line.startsWith("#")) {
                        ownList.add(line);
                    }
                }
            } catch (Exception ignored) {}
        }
        check("v3.6 casino: semilla embebida presente",
                ownList.contains("caliente.mx")
                        && ownList.contains("codere.mx")
                        && ownList.contains("bet365.com")
                        && ownList.contains("1xbet.com")
                        && ownList.contains("stake.com"));
        check("v3.6 casino: bloqueo por sufijo de subdominios",
                BlockList.matchesSuffix("ads.bet365.com", ownList)
                        && BlockList.matchesSuffix("m.caliente.mx", ownList)
                        && !BlockList.matchesSuffix("ejemplo.com", ownList));
        check("v3.8: núcleo Draftea abre, sus anuncios caen en lista",
                !ownList.contains("draftea.mx")
                        && !ownList.contains("draftea.com")
                        && BlockList.matchesSuffix("ads.draftea.mx", ownList)
                        && BlockList.matchesSuffix("tracking.draftea.com", ownList)
                        && ownList.contains("applovin.com")
                        && ownList.contains("doubleclick.net"));
        boolean seedBreaksProtected = false;
        for (String d : ownList) {
            if (LearnPolicy.breaksProtectedRoot(d)) seedBreaksProtected = true;
        }
        check("v3.6 casino: semilla no rompe raíces protegidas",
                !seedBreaksProtected
                        && !V3Policy.isProtectedDomain("bet365.com"));

        // --- v3.7: errores de la auditoría + apagado automático ---
        check("v3.7: ráfaga con señal débil ya no apaga solo",
                NetPolicy.dnsHealthAction(5000, 5000 + 5000, false, true) == 0
                && NetPolicy.dnsHealthAction(5000, 5000 + 15000, false, true) == 0);
        check("v3.7: sin red no se apaga por salud DNS (vuelve solo)",
                NetPolicy.dnsHealthAction(1000, 1000 + 300000, true, false) == 0
                && NetPolicy.dnsHealthAction(0, 999999, false, true) == 0);
        check("v3.8: núcleo Draftea protegido (abre sin anuncios)",
                V3Policy.isProtectedDomain("draftea.mx")
                && V3Policy.isProtectedDomain("www.draftea.mx")
                && V3Policy.isProtectedDomain("api.draftea.com")
                && V3Policy.isProtectedDomain("draftea.me")
                && LearnPolicy.breaksProtectedRoot("draftea.mx"));
        check("v3.7: raíces/CDN que faltaban protegidas",
                V3Policy.isProtectedDomain("rr1.googlevideo.com")
                && V3Policy.isProtectedDomain("scontent.cdninstagram.com")
                && V3Policy.isProtectedDomain("www.google.com.mx")
                && V3Policy.isProtectedDomain("www.bbva.com")
                && V3Policy.isProtectedDomain("www.banorte.com.mx")
                && !V3Policy.isProtectedDomain("bet365.com"));
        check("v3.7: actualización parcial no encoge lista buena",
                !NetPolicy.shouldAcceptUpdatedList(true, 200000, 645852, 1, 3)
                && !NetPolicy.shouldAcceptUpdatedList(true, 400000, 645852, 3, 3)
                && NetPolicy.shouldAcceptUpdatedList(true, 600000, 645852, 2, 3)
                && NetPolicy.shouldAcceptUpdatedList(true, 645852, 645852, 3, 3));
        check("v3.7: primera vez y cambio de modo sí aceptan",
                NetPolicy.shouldAcceptUpdatedList(true, 500000, 0, 3, 3)
                && NetPolicy.shouldAcceptUpdatedList(false, 120000, 0, 1, 1)
                && !NetPolicy.shouldAcceptUpdatedList(false, 40000, 0, 1, 1));
        check("v3.7: pausa también pausa el navegador",
                !NetPolicy.shouldBlockBrowserRequest(
                        "https://doubleclick.net/ad.js", false, true, true, false)
                && !NetPolicy.shouldBlockBrowserRequest(
                        "https://bet365.com/", true, true, true, true));
        check("v3.7: casino principal bloqueado, sitio normal no",
                NetPolicy.shouldBlockBrowserRequest(
                        "https://www.bet365.com/", true, true, false, true)
                && !NetPolicy.shouldBlockBrowserRequest(
                        "https://ejemplo.com/", true, true, false, false)
                && NetPolicy.shouldBlockBrowserRequest(
                        "https://doubleclick.net/ad.js", false, true, false, false));
        // Registro persistente: ida y vuelta del texto guardado.
        java.util.List<QueryLog.Entry> sample = QueryLog.decode(
                "18:20:01|1|ads.ejemplo.com\n18:19:55|0|ejemplo.com\nbasura");
        check("v3.7: registro se guarda y se lee sin perder entradas",
                sample.size() == 2
                && sample.get(0).blocked
                && "ads.ejemplo.com".equals(sample.get(0).domain)
                && !sample.get(1).blocked
                && QueryLog.decode(QueryLog.encode(sample)).size() == 2);
        check("v3.7: rapidísimos sin atajo global de página",
                !fastOn.contains("globalAd")
                && fastOn.contains("adForVideo(v)")
                && fastOn.contains("getBoundingClientRect"));
        // Semilla de casinos embebida para el navegador.
        Set<String> casinoSeed = new HashSet<>();
        try {
            for (String line : Files.readAllLines(
                    Paths.get("assets/casino-blocklist.txt"))) {
                line = line.trim().toLowerCase();
                if (!line.isEmpty() && !line.startsWith("#")) casinoSeed.add(line);
            }
        } catch (Exception ignored) {}
        check("v3.7: semilla casino navegador sin Draftea",
                casinoSeed.contains("bet365.com")
                && casinoSeed.contains("caliente.mx")
                && !BlockList.matchesSuffix("draftea.mx", casinoSeed)
                && !BlockList.matchesSuffix("www.draftea.mx", casinoSeed));

        // --- v3.8: anuncios de Draftea fuera, Draftea abre ---
        check("v3.8: subdominios de anuncios de Draftea bloqueados",
                V3Policy.isDrafteaAdDomain("ads.draftea.mx")
                && V3Policy.isDrafteaAdDomain("tracking.draftea.com")
                && V3Policy.isDrafteaAdDomain("analytics.draftea.me")
                && V3Policy.isDrafteaAdDomain("ad-server.draftea.mx")
                && V3Policy.isDrafteaAdDomain("x.ads.draftea.mx"));
        check("v3.8: núcleo y servicios de Draftea no son anuncios",
                !V3Policy.isDrafteaAdDomain("draftea.mx")
                && !V3Policy.isDrafteaAdDomain("www.draftea.mx")
                && !V3Policy.isDrafteaAdDomain("api.draftea.com")
                && !V3Policy.isDrafteaAdDomain("app.draftea.mx")
                && !V3Policy.isDrafteaAdDomain("ads.ejemplo.com")
                && !V3Policy.isDrafteaAdDomain(null));
        check("v3.8: WhatsApp, bancos y Google siguen pasando",
                V3Policy.isProtectedDomain("web.whatsapp.com")
                && V3Policy.isProtectedDomain("www.bbva.mx")
                && V3Policy.isProtectedDomain("www.banorte.com")
                && V3Policy.isProtectedDomain("www.google.com")
                && !V3Policy.isDrafteaAdDomain("web.whatsapp.com"));
        check("v3.8: Draftea no es casino en el navegador (abre)",
                !BlockList.matchesSuffix("draftea.mx", casinoSeed)
                && !BlockList.matchesSuffix("www.draftea.mx", casinoSeed)
                && BlockList.matchesSuffix("www.caliente.mx", casinoSeed));

        // --- v3.9: cifras completas, nunca cortadas con elipsis ---
        // Ancho estimado en negrita: ~0.58 x tamaño por carácter.
        check("v3.9: 15,764 cabe completo en su columna",
                "15,764".length() * 0.58
                        * NumberFit.statTextSizeSp("15,764".length()) <= 96);
        check("v3.9: 100,000 cabe completo en su columna",
                "100,000".length() * 0.58
                        * NumberFit.statTextSizeSp("100,000".length()) <= 96);
        check("v3.9: 1,000,000 cabe completo en su columna",
                "1,000,000".length() * 0.58
                        * NumberFit.statTextSizeSp("1,000,000".length()) <= 96);
        check("v3.9: cifra chica se ve grande (301)",
                NumberFit.statTextSizeSp(3) >= 24
                && NumberFit.heroTextSizeSp(3) == 56);
        check("v3.9: héroe 100,000 y 1,000,000 caben en la tarjeta",
                "100,000".length() * 0.58
                        * NumberFit.heroTextSizeSp(7) <= 300
                && "1,000,000".length() * 0.58
                        * NumberFit.heroTextSizeSp(9) <= 300);
        check("v3.9: escudo navegador 15,764 y 100,000 caben",
                NumberFit.shieldTextSizeSp(8) <= 12
                && NumberFit.shieldTextSizeSp(10) <= 11);
        check("v3.9: a más dígitos, letra igual o menor (nunca mayor)",
                NumberFit.statTextSizeSp(3) >= NumberFit.statTextSizeSp(6)
                && NumberFit.statTextSizeSp(6) >= NumberFit.statTextSizeSp(7)
                && NumberFit.statTextSizeSp(7) >= NumberFit.statTextSizeSp(9)
                && NumberFit.heroTextSizeSp(5) >= NumberFit.heroTextSizeSp(9));


        // --- v4.0: 1, 4, 6, 7, 10 + interfaz nueva ---
        // 1. Avisos de cookies: esconde, no acepta por el usuario.
        String cookiesOn = BrowserAddons.cookieConsentScript(true);
        check("v4.0 cookies: esconde banners conocidos",
                cookiesOn.contains("onetrust-banner-sdk")
                && cookiesOn.contains("qc-cmp2-container")
                && cookiesOn.contains("CybotCookiebotDialog")
                && cookiesOn.contains("cookie-consent"));
        check("v4.0 cookies: detecta aviso flotante por texto",
                cookiesOn.contains("consentimiento")
                && cookiesOn.contains("aceptar")
                && cookiesOn.contains("position")
                && cookiesOn.contains("MutationObserver"));
        check("v4.0 cookies: nunca pulsa Aceptar",
                !cookiesOn.contains(".click()"));
        check("v4.0 cookies: apagar restaura lo escondido",
                BrowserAddons.cookieConsentScript(false).contains("restore")
                && BrowserAddons.cookieConsentScript(false)
                        .contains("old.remove()"));
        check("v4.0 cookies: va en los complementos al cargar",
                BrowserAddons.applyOnLoadScript(false, false, false, true)
                        .contains("navblok-cookies")
                && !BrowserAddons.applyOnLoadScript(false, false, false, false)
                        .contains("#onetrust-banner-sdk"));

        // 4. Tocar un dominio del Registro: bloquear/permitir.
        check("v4.0 dominio: permitido ofrece bloquear",
                DomainActionPolicy.offer(false, false)
                        == DomainActionPolicy.OFFER_BLOCK);
        check("v4.0 dominio: bloqueado ofrece permitir",
                DomainActionPolicy.offer(true, false)
                        == DomainActionPolicy.OFFER_ALLOW);
        check("v4.0 dominio: raíz protegida no se toca",
                DomainActionPolicy.offer(false, true)
                        == DomainActionPolicy.PROTECTED
                && DomainActionPolicy.stateLabel(false, true, false, false)
                        .contains("protegido"));
        check("v4.0 dominio: bloqueado por ti se puede deshacer/permitir",
                DomainActionPolicy.stateLabel(true, false, true, false)
                        .contains("Tú lo bloqueaste")
                && NetPolicy.shouldBlockBrowserRequest(
                        "https://ejemplo.com/", true, false, false, false, true)
                && !NetPolicy.shouldBlockBrowserRequest(
                        "https://ejemplo.com/", true, false, true, false, true));

        // 6. Datos y tiempo ahorrados (estimado honesto).
        check("v4.0 ahorro: cero bloqueos = cero",
                SavingsPolicy.estimatedBytes(0) == 0
                && "0 MB".equals(SavingsPolicy.formatData(0))
                && "0 min".equals(SavingsPolicy.formatTime(0)));
        check("v4.0 ahorro: 15,764 bloqueos estimado razonable",
                "462 MB".equals(SavingsPolicy.formatData(15764))
                && "1 h 6 min".equals(SavingsPolicy.formatTime(15764)));
        check("v4.0 ahorro: cifras grandes en GB y horas",
                SavingsPolicy.formatData(100000).endsWith("GB")
                && SavingsPolicy.formatTime(100000).contains("h")
                && SavingsPolicy.estimatedBytes(-5) == 0);

        // 7. Pestañas/pantalla completa/archivos: la decisión de
        // bloqueo sigue igual en cada pestaña y en pausa no bloquea.
        check("v4.0 pestañas: subrecurso bloqueado, principal no",
                NetPolicy.shouldBlockBrowserRequest(
                        "https://doubleclick.net/ad.js", false, true,
                        false, false, false)
                && !NetPolicy.shouldBlockBrowserRequest(
                        "https://ejemplo.com/", true, true,
                        false, false, false));

        // 10. Pausa desde la notificación.
        check("v4.0 notificación: botón Pausar 5 min / Reanudar",
                "Pausar 5 min".equals(NetPolicy.notificationPauseLabel(false))
                && "Reanudar".equals(NetPolicy.notificationPauseLabel(true))
                && NetPolicy.notificationPauseAction(false).endsWith(".PAUSE")
                && NetPolicy.notificationPauseAction(true).endsWith(".RESUME"));
        check("v4.0 notificación: minutos restantes de pausa",
                NetPolicy.pauseRemainingMinutes(1000 + 5 * 60000, 1000) == 5
                && NetPolicy.pauseRemainingMinutes(1000 + 30000, 1000) == 1
                && NetPolicy.pauseRemainingMinutes(1000, 2000) == 0);

        // Regresión: Draftea abre, casinos caen, raíces protegidas.
        check("v4.0 regresión: Draftea abre y sus anuncios caen",
                V3Policy.isProtectedDomain("www.draftea.mx")
                && V3Policy.isDrafteaAdDomain("ads.draftea.mx")
                && !V3Policy.isProtectedDomain("bet365.com")
                && V3Policy.isProtectedDomain("web.whatsapp.com"));

        System.out.println("Tests: " + pass + " pass / " + fail + " fail");
        if (fail > 0) System.exit(1);
    }
}
