# Configuración de bloqueo ganadora (guardada 2026-12-23)

Resultado verificado en el teléfono de Edgar con v3.3:
**93% (121/130)** en adblock.turtlecute.org, tras corregir la
regresión que lo había bajado a 15% y 6%. Antes: 97% (126/130),
el techo práctico del bloqueo por DNS (4 pruebas son cosméticas/
de script y ningún filtro DNS las puede pasar; no se promete 100%).

## Qué NO se debe romper

1. **Unión de listas, nunca reemplazo**: la lista activa es
   embebida (114,937) + suplementaria + lista NavBLOK + actualizada
   útil. Una descarga chica/corrupta se descarta
   (`NetPolicy.updatedListUsable`, umbral 50,000). La lista activa
   jamás encoge.
2. **Anti-salto por nombre e IP**: nombres DoH conocidos bloqueados
   en DNS y navegador; solo IPs públicas conocidas de servicios DNS
   reciben RST/UDP-443. Nunca tráfico general, nunca el DNS 53
   protegido de NavBLOK.
3. **Fail-open**: si ningún DNS responde, error rápido (SERVFAIL),
   respaldos 1.1.1.1/8.8.8.8/9.9.9.9, timeouts cortos, vigilante de
   red que reconstruye el túnel al cambiar WiFi/datos y apagado
   limpio. La app nunca deja el teléfono sin internet.
4. **Diagnóstico** en Ajustes → Listas: tamaño/origen de la lista,
   seguridad, aprendidos, fecha, DNS privado, apps excluidas,
   anti-salto y DNS cifrado.
5. **Raíces protegidas**: bancos MX, redes, gobierno, correo,
   Spotify, YouTube, HONOR y actualizaciones nunca se bloquean;
   las listas externas se filtran contra eso al descargar.

## v3.4: bloqueo completo + aprendizaje local

- Interruptor **Bloqueo completo** (encendido): descarga en el
  teléfono OISD big + HaGeZi Pro + AdGuard DNS filter + StevenBlack
  + lista NavBLOK propia, deduplicado y podado por sufijos
  (~470,000 dominios medidos 2026-12-23). Apagado = lista ligera
  ganadora de siempre (OISD small + StevenBlack).
- **Aprendizaje local**: candidatos por patrón (ads/analytics/
  tracking/banner/popunder…) repetidos; auto-bloqueo solo
  subdominios obvios vistos 5+ veces; lo demás se pregunta en
  Ajustes → Descubiertos (Bloquear/Permitir). Nada sale del
  teléfono; lo aprendido se puede borrar.
- **Lista propia** `navblok-blocklist.txt` (MIT, curaduría del
  proyecto) versionada en el repo; crece con reportes confirmados,
  sin subir datos de usuarios.

## Listas evaluadas (2026-12-23)

| Lista | Dominios | Licencia | Decisión |
|---|---|---|---|
| OISD big | 218,101 | GPL-3.0 | ✅ descarga en el teléfono |
| HaGeZi Pro | 239,886 | GPL-3.0 | ✅ descarga en el teléfono |
| AdGuard DNS filter | 207,982 | GPL-3.0 | ✅ descarga en el teléfono |
| StevenBlack hosts | 91,975 | MIT | ✅ ya estaba |
| OISD small | 69,666 | GPL-3.0 | ✅ modo normal |
| EasyList/EasyPrivacy | — | GPL/CC | ❌ reglas cosméticas; sus dominios ya vienen en AdGuard DNS |
| Peter Lowe | 3,580 | uso no comercial | ❌ licencia incompatible y chica |
| URLhaus | — | pide clave | ❌ ya hay anti-phishing/minería |

Las listas GPL no se copian al repo ni al APK: la app las descarga
directo del proyecto de cada una en el teléfono del usuario, como
hacen los bloqueadores conocidos. La lista embebida y la lista
NavBLOK propia son del proyecto.
