# NavBLOK

App Android de Edgar Giovani Escamilla (@_egxgio): navegador sin anuncios, gratis, además de bloqueadora de anuncios para todo el teléfono con
VPN local.
Solo intercepta consultas DNS (UDP 53): bloquea dominios de anuncios y
rastreadores con NXDOMAIN y reenvía el resto al DNS elegido (Cloudflare/Google/Quad9).
El resto del tráfico no pasa por la VPN.

- Paquete: `com.egxgio.sinanuncios`, versión 4.0, minSdk 26, targetSdk 34.
- Lista de bloqueo: `assets/blocklist.txt` (114,937 dominios en v1.3, actualizable en línea desde v2.0),
  fusión de StevenBlack/hosts + OISD small (descargadas el 2026-12-23)
  + `extra-blocklist.txt` propia, deduplicada y podada con
  `merge_lists.py` (bloqueo por sufijo).
- Sin librerías externas, solo framework Android. UI en español, negro/dorado.
- APK final: `~/workspace/your_files/NavBLOK.apk` (+ `NavBLOK.zip` de respaldo) (firmado con
  `debug.keystore` de este proyecto; guardar esa llave para futuras versiones).

## Recompilar

Herramientas en `~/workspace/android-tools/` (JDK 17 + platform/build-tools 34).
Solo correr:

```bash
~/workspace/egx-sin-anuncios/build.sh
```

## Limitaciones honestas

- No quita anuncios dentro de apps oficiales de video/redes (vienen de
  sus propios dominios); en el navegador NavBLOK sí puede acelerar y
  saltar anuncios web cuando el reproductor lo permite.
- Android permite una sola VPN a la vez: no va junto con Proton/WARP.
- DNS cifrado (DoH/DoT) dentro de apps puede saltarse el filtro.
- No probada en emulador ni en el HONOR todavía; lógica DNS sí probada en JVM.

## Novedades v4.0 (pestañas, cookies, ahorro y pausa en notificación)

- **Interfaz nueva combinada**: limpia y profesional, tarjetas
  suaves, iconos consistentes y navegador con barra redondeada,
  en negro/dorado NavBLOK.
- **Avisos de cookies fuera** en el navegador (solo se esconden,
  no se acepta nada por ti), con interruptor en Complementos.
- **Toca un sitio en el Registro** para bloquearlo o permitirlo
  al instante, con confirmación y Deshacer; las raíces
  protegidas no se pueden bloquear.
- **Datos y tiempo ahorrados** en Registro e Inicio, marcados
  como estimado.
- **Pestañas de verdad** con lista en tarjetas, pantalla
  completa en videos y subir archivos funcionando.
- **Pausa desde la notificación**: botón Pausar 5 min /
  Reanudar en la notificación permanente.
- Proyecto de Edgar Giovani Escamilla (@_egxgio).

## Novedades v3.9 (interfaz nueva limpia, cifras completas)

- **Interfaz rediseñada**: superficies oscuras planas, tarjetas
  limpias, dorado solo como acento y estadísticas con escudo y
  cifra grande de anuncios y rastreadores bloqueados en Inicio,
  Registro, navegador y widget.
- **Cifras completas siempre**: 15,764, 100,000 y más se ven
  enteras, sin cortarse con puntos ni partirse en dos renglones.

## Novedades v3.8 (anuncios de Draftea fuera, Draftea abre)

- **Sin anuncios en Draftea**: sus subdominios de anuncios/rastreo
  caen y los dominios de anuncios de terceros van en la lista
  propia. **Draftea sigue abriendo** (no es casino bloqueado).
  Anuncios propios desde su dominio principal no se pueden
  quitar por DNS sin tumbar la app.

## Novedades v3.7 (ya no se apaga solo, Registro arreglado)

- **Ya no se apaga en automático**: con señal débil, unas cuantas
  consultas fallidas ya no apagan el bloqueador. Ahora cuenta el
  tiempo seguido sin respuesta (reconstruye a los 30 s) y, si la red
  sigue caída a los 60 s, suelta el túnel para no dejarte sin
  internet pero sigue esperando y **vuelve solo** cuando la red
  responde, sin que tengas que encenderlo a mano.
- **Registro arreglado**: el número ya no se parte en dos renglones
  (15,764 se ve completo), la actividad reciente se guarda en el
  teléfono y ya no amanece vacía, y "Lo que más se bloquea (en
  total)" va en filas alineadas con el conteo dorado a la derecha.
- **Draftea con candado** (v3.7; en v3.8 sus anuncios sí caen):
  el núcleo draftea.mx, draftea.com y draftea.me no se bloquea,
  aunque la lista de casinos descargada lo trajera. El candado ahora cubre también la lista principal para
  bancos, redes, gobierno y servicios (incluye googlevideo.com,
  cdninstagram.com, google.com.mx, bbva.com y banorte.com.mx).
- **Bloqueo completo apagado = lista ligera al instante** (antes
  apagarlo no hacía nada) y una actualización parcial con mala red
  ya no encoge la lista buena.
- **Navegador**: Traducir y Lector limpio ya se ven (el diálogo se
  cierra antes), la pausa de 5 minutos también pausa el navegador,
  sus bloqueos cuentan en Hoy/Registro, girar el teléfono ya no
  pierde la página ni el modo privado, los anuncios rapidísimos
  solo aceleran el video con anuncio y un casino conocido también
  se bloquea como página principal.
- **Widget y contador honestos**: el widget se refresca al apagar
  y al abrir la app, su número no se parte, y el contador ya no
  retrocede si el teléfono mata la app.
- Gracias a los reportes seguimos actualizando.

## Novedades v3.6 (bloqueo todavía más potente)

- **Bloqueo completo** sube de HaGeZi Pro a **HaGeZi Ultimate**,
  manteniendo la unión con OISD big, AdGuard DNS filter, StevenBlack,
  la lista propia NavBLOK y los dominios aprendidos en el teléfono.
- **Casinos y apuestas también**: Ultimate no incluye la lista
  Gambling de HaGeZi (es aparte), así que se suma **HaGeZi Gambling
  medium** (~115,712 dominios) en cada actualización, también en
  modo normal, más una semilla embebida de casinos conocidos
  (caliente.mx, codere.mx, bet365, 1xbet, stake…) para bloquear
  desde la instalación. Unión total medida el 2026-12-23:
  **645,852 dominios** deduplicados y podados. Draftea abre sin
  anuncios; no se
  bloquea.
- Protección intacta: bancos, redes, gobierno, Spotify, YouTube y
  HONOR nunca se bloquean por raíz; la lista activa nunca se encoge y
  el fail-open sigue absoluto para no dejarte sin internet.
- Navegador reforzado con reglas cosméticas seguras propias para
  esconder huecos y marcos de anuncios conocidos, sin comodines
  amplios que escondan contenido bueno. Reversible al apagarlo.
- Honesto: Ultimate es más estricta y alguna página puede pedir
  Pausar 5 minutos o lista blanca. Gracias a los reportes seguimos
  actualizando.

## Novedades v3.5 (anuncios rapidísimos en el navegador)

- Nuevo complemento **⚡ Anuncios rapidísimos**, encendido por defecto
  en Complementos del navegador: en páginas de video web detecta el
  anuncio por marcas visibles del reproductor, lo silencia, lo pone a
  8x y pulsa Saltar cuando ese botón existe y está visible. Al
  terminar restaura velocidad, volumen y silencio originales; el
  video normal no se acelera.
- Honesto: solo funciona dentro del navegador de NavBLOK, no en apps
  oficiales. Si un sitio cambia su reproductor, puede no detectarlo.
- Implementación propia, sin copiar código de otros proyectos.
- Gracias a los reportes seguimos actualizando.

## Novedades v3.4 (bloqueo completo, lista propia y aprendizaje)

- Configuración ganadora guardada en `docs/BLOQUEO-CONFIG.md`
  (93% verificado en el teléfono; techo DNS ~97%, no 100%).
- **Bloqueo completo** (encendido): descarga en el teléfono las
  listas públicas más grandes (OISD big, HaGeZi Pro, AdGuard DNS
  filter y StevenBlack) y las combina con la lista propia
  `navblok-blocklist.txt`: ~470,000 dominios, deduplicados y podados.
  Bancos, redes, gobierno y servicios conocidos nunca se bloquean.
  Apagado = lista ligera de siempre.
- **Lista propia NavBLOK** (`navblok-blocklist.txt`, MIT): dominios
  descubiertos y verificados por el proyecto; crece con reportes
  confirmados, sin subir datos de usuarios. Las listas públicas se
  descargan de su proyecto; no se copian en el repo.
- **Aprendizaje local**: descubre subdominios con pinta de anuncio
  que se repiten. Solo bloquea solo lo obvio (5+ veces); lo demás
  aparece en Ajustes → Descubiertos para Bloquear/Permitir de un
  toque. Todo queda en el teléfono y se puede borrar.
- Sin pestaña de descarga de videos (no servía para enlaces de
  redes sociales): Inicio, Navegador, Registro y Ajustes.
- Gracias a los reportes seguimos actualizando.

## Novedades v3.3 (actualización de un toque)

- Botón **Descargar e instalar** visible en Inicio y en Ajustes cuando
  hay versión nueva, con progreso de descarga, reintento si falla y
  enlace a la página de descarga. Al volver de dar el permiso de
  instalar, la descarga sigue sola. Nunca se instala en silencio:
  Android siempre pide tu confirmación.
- La versión que compara es la real instalada, sin avisos eternos.
- Verificado en bucle: 150 tests x 1000 = 150,000 pass / 0 fail.

## Novedades v3.2 (anti-salto por IP y diagnóstico)

- Anti-salto v2: además de nombres DoH, se rutean solo IPs públicas
  conocidas de servicios DNS y se corta TCP/UDP 443 hacia ellas para
  que el navegador caiga al DNS filtrado. Nunca tráfico general ni el
  DNS 53 protegido de NavBLOK.
- La lista activa es unión de la embebida que daba 97% con la
  actualizada útil; una actualizada chica ya no la reemplaza.
- Diagnóstico en Ajustes → Listas: tamaño y origen de lista, fecha,
  DNS privado, apps excluidas, anti-salto y DNS cifrado.
- Suite en bucle: 144 tests x 1000 iteraciones = 144,000
  verificaciones, 0 fallos.

## Novedades v3.1 (navegador renovado y anti-salto de navegadores)

- **Navegador reconocible**: barra de dirección redondeada con candado
  y micrófono, escudo NavBLOK con contador de bloqueados, contador de
  pestañas (1), menú ⋮ y barra inferior compacta atrás/adelante/
  inicio/favorito/pestañas/menú. La página ocupa casi toda la pantalla.
  Complementos, modo privado, favoritos, historial y borrar datos
  viven en el menú ⋮, sin botones gigantes.
- **Anti-salto de navegadores**: la prueba de bloqueo salía baja en un navegador
  porque su DNS seguro (DoH) se brincaba el filtro. Ahora NavBLOK
  frena solo los nombres de endpoints DoH conocidos (dns.google,
  cloudflare-dns.com, dns.quad9.net, doh.opendns.com, etc.) para que
  los navegadores caigan al DNS filtrado. Interruptor en Ajustes →
  Servidor DNS, encendido por defecto; Google, Cloudflare y demás
  servicios raíz no se bloquean, y la lista blanca del usuario manda.
  Chrome puede tardar unos segundos en caer; si sigue bajo, apaga su
  DNS seguro o prueba en el navegador de NavBLOK.
- La lista sigue cubriendo los 126 hosts de la prueba
  adblock.turtlecute.org (126/130, el techo con DNS; 4 son cosméticos/
  scripts imposibles sin extensión).
- Tests de lógica: 141.

## Novedades v3.0 (actualización, seguridad y DNS cifrado)

- **Actualización desde la app**: revisa GitHub Releases de
  Edgarftnx00/navblok, avisa en Inicio si hay versión nueva y descarga
  el APK para instalarlo con tu permiso. Nunca se instala sola.
- **Anti-phishing y anti-minería**: bloquea sitios falsos y páginas que
  minan con tu teléfono. Semilla embebida (NoCoin + OpenPhish,
  verificadas 2026-12-23) y actualización en línea desde Phishing Army
  + NoCoin al actualizar listas. Interruptor en Ajustes; bancos y
  redes nunca se bloquean por esta lista.
- **DNS cifrado (DoH)**: interruptor en Ajustes → Servidor DNS, apagado
  por defecto. Si el cifrado falla, usa el DNS normal solo para no
  dejarte sin internet.
- **Favoritos e historial** en el navegador: guardar páginas, verlas y
  borrar historial. En modo privado no se guarda nada.
- **Interfaz renovada**: navegación inferior con íconos, tarjetas
  grandes con gradiente negro/dorado y accesos rápidos.
- **Firewall por app (quitarle internet a una app)**: siguiente fase.
  Exige un túnel completo distinto y no se finge en esta versión para
  no arriesgar la conexión general. Apps excluidas sigue igual.
- Regresión probada: cambio WiFi/datos, fail-open DNS, aviso de DNS
  privado solo con servidor especificado, pausa/reanudación, apagado
  limpio, navegador, complementos, descargar/compartir y modo privado.

## Novedades v2.7 (complementos propios del navegador)

Nueva sección **Complementos de NavBLOK** en el navegador: poderes
extra hechos en la app, gratis, sin tienda y sin extensiones de
Chrome. Modo oscuro en páginas (reversible), quitar huecos de
anuncios bloqueados, velocidad de video 1x/1.5x/2x, traducir la
página a español con el traductor web público de Google (la dirección
se manda a ese traductor; páginas con sesión pueden no traducirse) y
lector limpio que muestra solo el texto del artículo en negro/dorado.
Los interruptores se guardan y se aplican al cargar cada página.
Scripts propios fijos, sin código remoto arbitrario. Tests de lógica:
100.

## Novedades v2.6.1 (nuevo nombre: NavBLOK)

La app se renombró a **NavBLOK**, sin EGX en el nombre, porque ya no
solo bloquea: es navegador sin anuncios,
gratis, además de bloqueador para todo el teléfono. Logo nuevo con la
letra N en el mismo escudo dorado. Paquete y llave de firma sin
cambios: se instala encima conservando contador y ajustes. Suma modo
privado en el navegador (no guarda historial, cookies ni caché; borra
todo al salir), buscador a elegir (DuckDuckGo, Google o Bing) y botón
para borrar datos del navegador. Anti-rastreo incluido vía lista de
bloqueo y cookies de terceros apagadas. No es VPN de otro país, no
acepta extensiones de otros navegadores y no trae IA. Tests de lógica: 82.

## Novedades v2.6

Interfaz más bonita y amigable, navegador integrado gratuito con la
misma lista de bloqueo dentro de las páginas y sección Descargar para
videos con enlace directo público mp4/webm, también compartiendo
desde otra app. Límite honesto: nada de sesión, historias privadas,
DRM ni saltar protecciones. Tests de lógica: 72.

## Novedades v2.0

Pestañas Inicio/Registro/Ajustes: pausa 5 min, registro en vivo con
buscador, estadísticas hoy/semana/total y top dominios, actualización de
listas automática semanal + manual, lista blanca editable, apps excluidas
del filtro, DNS a elegir, encendido al reiniciar y widget. Implementación
propia inspirada en funciones de Blokada, AdAway, personalDNSfilter,
DNS66, RethinkDNS y NetGuard (sin copiar su código). Firewall total por
app queda como fase siguiente (requiere túnel completo).

## Novedades v2.1 (fácil de usar)

Pensada para el usuario que la instala por primera vez: bienvenida de una
sola pantalla, permiso explicado antes de pedirlo, Inicio ultra simple
(estado en palabras claras, botón grande, pausa 5 minutos y contador),
Registro y Ajustes como acceso secundario abajo, ajustes agrupados con
explicación de una línea y avisos solo cuando importan, con acción clara.
Sin quitar ninguna función de v2.0.1.

## Novedades v2.2 (nuevo nombre y logo)

La app se renombró a **BLOK by EGX**, nombre corto estilo proyecto
open source. Logo nuevo: escudo geométrico dorado sobre negro con la
letra B y un corte diagonal que sugiere el bloqueo, como icono
adaptativo de Android (con versión monocroma para temas). El paquete
(`com.egxgio.sinanuncios`) y la llave de firma no cambiaron, así que
la v2.2 se instala encima de la anterior conservando contadores y
ajustes. Imagen del logo: `~/workspace/your_files/blok-logo.png`.

## Novedades v2.5 (que nunca te deje sin internet)

Corrección tras un reporte real: al apagar datos y la app, el teléfono
se quedó sin internet. Ahora el túnel se reconstruye solo al cambiar de
red (WiFi/datos), si ningún DNS responde se contesta error rápido con
servidores de respaldo (fail-open), un vigilante reinicia el túnel si
muere en silencio o apaga BLOK limpio avisando, el estado
encendido/pausado/apagado se guarda ante cierres del sistema, y la app
avisa si Android tiene activo "Bloquear conexiones sin VPN" (eso corta
el internet al apagar BLOK). Tests JVM en `tests/LogicTest.java`.

## Novedades v2.5.1

Corrección tras reporte con capturas: el aviso de DNS privado salía
aunque el ajuste ya estaba en Automático (en ese modo el bloqueo sí
funciona; solo un servidor especificado se lo salta). Ahora el aviso
solo aparece en ese caso. También se corrigió el título cortado arriba
en pantallas altas respetando las barras del sistema.
