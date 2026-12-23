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

        System.out.println("Tests: " + pass + " pass / " + fail + " fail");
        if (fail > 0) System.exit(1);
    }
}
