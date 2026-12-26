package com.egxgio.sinanuncios;

/**
 * Complementos propios del navegador NavBLOK (sin tienda, sin extensiones
 * de otros navegadores, sin código remoto): scripts fijos escritos en la app que se
 * inyectan en la página abierta. Todo va en try/catch y es reversible:
 * apagar el interruptor quita el estilo inyectado.
 * Clase pura (sin Android) para probarla en JVM.
 */
final class BrowserAddons {
    private BrowserAddons() {}

    // ---------- Velocidad de video ----------
    static final double[] VIDEO_SPEEDS = {1.0, 1.5, 2.0};
    static final String[] VIDEO_SPEED_LABELS = {"1x", "1.5x", "2x"};

    static int clampVideoSpeedIndex(int index) {
        return (index >= 0 && index < VIDEO_SPEEDS.length) ? index : 0;
    }

    /** Solo velocidades conocidas; cualquier otra cae a 1x. */
    static double clampVideoSpeed(double rate) {
        for (double allowed : VIDEO_SPEEDS) {
            if (Math.abs(rate - allowed) < 0.001) return allowed;
        }
        return 1.0;
    }

    // ---------- Scripts fijos ----------

    private static String styleScript(String id, String css) {
        // css e id son constantes de la app, nunca texto del usuario.
        // Aun así se escapan comillas/barras: los selectores CSS llevan
        // comillas simples y sin escapar romperían la cadena JS.
        String safeCss = css.replace("\\", "\\\\").replace("'", "\\'");
        return "(function(){try{var old=document.getElementById('" + id + "');"
                + "if(old)old.remove();"
                + "var s=document.createElement('style');s.id='" + id + "';"
                + "s.textContent='" + safeCss + "';"
                + "(document.head||document.documentElement).appendChild(s);"
                + "return 'ok';}catch(e){return 'error';}})()";
    }

    private static String removeStyleScript(String id) {
        return "(function(){try{var old=document.getElementById('" + id + "');"
                + "if(old)old.remove();return 'ok';}catch(e){return 'error';}})()";
    }

    /**
     * Modo oscuro en páginas: invierte colores con filtro CSS y vuelve a
     * invertir imágenes/video para que no se vean en negativo. Reversible.
     */
    static String darkModeScript(boolean on) {
        if (!on) return removeStyleScript("navblok-dark");
        return styleScript("navblok-dark",
                "html{filter:invert(1) hue-rotate(180deg)!important;"
                + "background:#111!important}"
                + "img,video,canvas,iframe,picture,svg{"
                + "filter:invert(1) hue-rotate(180deg)!important}");
    }

    /**
     * Quitar huecos de anuncios: oculta contenedores de anuncios muy
     * conocidos por selectores seguros. No usa comodines amplios tipo
     * [class*='ad'] para no esconder contenido bueno (header, shadow…).
     */
    static String hideAdGapsScript(boolean on) {
        if (!on) return removeStyleScript("navblok-hide-ads");
        return styleScript("navblok-hide-ads",
                "ins.adsbygoogle,.adsbygoogle,"
                + "[id^='div-gpt-ad'],[id^='google_ads_'],"
                + "iframe[src*='doubleclick.net'],"
                + "iframe[src*='googlesyndication.com'],"
                + "[class~='ad-banner'],[class~='adsbox'],"
                + "[class~='advertisement'],[data-ad-slot],"
                + "[aria-label='Advertisement'],"
                + "[class~='ad-container'],[class~='ad-wrapper'],"
                + "[class~='ad-slot'],[class~='ads-container'],"
                + "[id^='ad-container'],[id^='ad-wrapper'],"
                + "[data-google-query-id],[data-ad-client],"
                + "iframe[src*='amazon-adsystem.com'],"
                + "iframe[src*='adnxs.com'],"
                + "iframe[src*='criteo.com'],"
                + "iframe[src*='taboola.com'],"
                + "iframe[src*='outbrain.com']"
                + "{display:none!important;height:0!important;"
                + "min-height:0!important;margin:0!important;"
                + "padding:0!important}");
    }


    /**
     * Quitar avisos de cookies (v4.0): esconde los banners de
     * consentimiento conocidos y los avisos flotantes que hablan de
     * cookies con botones de aceptar/rechazar. Solo esconde: nunca
     * pulsa Aceptar por el usuario ni toca el resto de la página.
     * Reversible: apagarlo restaura lo escondido y quita el vigilante.
     */
    static String cookieConsentScript(boolean on) {
        if (!on) {
            return "(function(){try{var st=window.__navblokCookies;"
                    + "if(st){if(st.obs)st.obs.disconnect();"
                    + "if(st.timer)clearInterval(st.timer);"
                    + "if(st.restore)st.restore();"
                    + "window.__navblokCookies=null;}"
                    + "var old=document.getElementById('navblok-cookies');"
                    + "if(old)old.remove();"
                    + "return 'off';}catch(e){return 'error';}})()";
        }
        String css = "#onetrust-banner-sdk,#onetrust-consent-sdk,"
                + ".onetrust-pc-dark-filter,#qc-cmp2-container,"
                + ".qc-cmp2-container,.fc-consent-root,#didomi-host,"
                + ".didomi-popup-container,#CybotCookiebotDialog,"
                + "#cookiebot,.cookie-consent,#cookie-consent,"
                + ".cookie-banner,#cookie-banner,.cc-window,.cc-banner,"
                + "#gdpr-banner,.gdpr-banner,#consent-banner,"
                + ".consent-banner,[id*='cookie-consent'],"
                + "[class*='cookie-consent'],[id*='consent-banner'],"
                + "[class*='consent-banner'],[aria-label*='cookie' i]"
                + "{display:none!important}";
        String style = styleScript("navblok-cookies", css);
        String watcher = "(function(){try{"
            + "if(window.__navblokCookies)return 'on';"
            + "var hidden=[];"
            + "function restore(){for(var i=0;i<hidden.length;i++){try{"
            + "hidden[i].el.style.display=hidden[i].display;}catch(e){}}"
            + "hidden=[];}"
            + "var WORDS=/(cookie|cookies|consentimiento|consent)/i;"
            + "var ACT=/(aceptar|accept|rechazar|reject|permitir|allow|"
            + "configurar|preferences|privacidad|privacy)/i;"
            + "function looksLikeBanner(el){try{"
            + "var cs=window.getComputedStyle(el);"
            + "if(cs.display==='none'||cs.visibility==='hidden')return false;"
            + "if(cs.position!=='fixed'&&cs.position!=='sticky'"
            + "&&cs.position!=='absolute')return false;"
            + "var r=el.getBoundingClientRect();"
            + "if(r.width<200||r.height<40)return false;"
            + "if(r.height>window.innerHeight*0.65)return false;"
            + "var t=(el.innerText||el.textContent||'').slice(0,900);"
            + "if(t.length<20||!WORDS.test(t)||!ACT.test(t))return false;"
            + "var btns=el.querySelectorAll('button,a,[role=button]');"
            + "return btns.length>0;}catch(e){return false;}}"
            + "var lastSweep=0;"
            + "function sweep(){try{var now=Date.now();"
            + "if(now-lastSweep<300)return;lastSweep=now;"
            + "var nodes=document.querySelectorAll('div,section,aside,footer');"
            + "var hid=false;"
            + "for(var i=0;i<nodes.length;i++){var el=nodes[i];"
            + "if(el.__navblokCookieHidden)continue;"
            + "if(looksLikeBanner(el)){"
            + "hidden.push({el:el,display:el.style.display||''});"
            + "el.__navblokCookieHidden=true;"
            + "el.style.setProperty('display','none','important');"
            + "hid=true;}}"
            + "if(hid){try{document.documentElement.style.overflow='auto';"
            + "document.body.style.overflow='auto';}catch(e){}}"
            + "}catch(e){}}"
            + "sweep();"
            + "var obs=null;"
            + "try{obs=new MutationObserver(function(){sweep();});"
            + "obs.observe(document.documentElement,"
            + "{childList:true,subtree:true});}catch(e){}"
            + "var timer=setInterval(sweep,1500);"
            + "setTimeout(function(){clearInterval(timer);},20000);"
            + "window.__navblokCookies={obs:obs,timer:timer,restore:restore};"
            + "return 'on';}catch(e){return 'error';}})()";
        return style + ";" + watcher;
    }

    /** Aplica los interruptores persistentes al cargar cada página. */
    static String applyOnLoadScript(boolean darkMode, boolean hideAdGaps) {
        return applyOnLoadScript(darkMode, hideAdGaps, true);
    }

    static String applyOnLoadScript(boolean darkMode, boolean hideAdGaps,
                                    boolean fastAds) {
        return applyOnLoadScript(darkMode, hideAdGaps, fastAds, true);
    }

    static String applyOnLoadScript(boolean darkMode, boolean hideAdGaps,
                                    boolean fastAds, boolean cookieConsent) {
        return darkModeScript(darkMode) + ";" + hideAdGapsScript(hideAdGaps)
                + ";" + fastAdsScript(fastAds)
                + ";" + cookieConsentScript(cookieConsent);
    }

    /**
     * Anuncios rapidísimos (solo navegador NavBLOK, no apps oficiales):
     * vigila la página y, solo si hay marcas visibles de anuncio en un
     * reproductor web, silencia el video, lo pone a 8x y pulsa Saltar
     * cuando ese botón existe y está visible. Al terminar el anuncio
     * restaura velocidad, volumen y silencio originales; el video
     * normal nunca se acelera. Implementación propia, sin código de
     * otros proyectos. Apagarlo detiene el vigilante y restaura todo.
     */
    static String fastAdsScript(boolean on) {
        if (!on) {
            return "(function(){try{var st=window.__navblokFastAds;"
                    + "if(st){if(st.timer)clearInterval(st.timer);"
                    + "if(st.restoreAll)st.restoreAll();"
                    + "window.__navblokFastAds=null;}"
                    + "return 'off';}catch(e){return 'error';}})()";
        }
        return "(function(){try{"
            + "if(window.__navblokFastAds&&window.__navblokFastAds.timer)"
            + "return 'on';"
            + "var AD='.ytp-ad-player-overlay,.ytp-ad-text,"
            + ".ytp-ad-preview-text';"
            + "var SKIP='.ytp-skip-ad-button,.ytp-ad-skip-button,"
            + ".ytp-ad-skip-button-modern,.videoAdUiSkipButton,"
            + ".ima-skip-button,[class~=skip-ad-button]';"
            + "var touched=[];"
            + "function visible(el){try{if(!el)return false;"
            + "var r=el.getBoundingClientRect();"
            + "if(r.width<=0||r.height<=0)return false;"
            + "var cs=window.getComputedStyle(el);"
            + "return cs.display!=='none'&&cs.visibility!=='hidden'"
            + "&&cs.opacity!=='0';}catch(e){return false;}}"
            + "function anyVisible(sel){var n=document.querySelectorAll(sel);"
            + "for(var i=0;i<n.length;i++)if(visible(n[i]))return true;"
            + "return false;}"
            + "function restore(v){try{if(v&&v.__navblokOrig){"
            + "v.playbackRate=v.__navblokOrig.rate;"
            + "v.volume=v.__navblokOrig.volume;"
            + "v.muted=v.__navblokOrig.muted;"
            + "v.__navblokOrig=null;}}catch(e){}}"
            + "function restoreAll(){for(var i=0;i<touched.length;i++)"
            + "restore(touched[i]);touched=[];}"
            // v3.7: el anuncio debe estar en el MISMO reproductor que
            // este video (clase de anuncio en un ancestro cercano o
            // marca/botón Saltar dentro de un contenedor del tamaño
            // del video). Antes cualquier anuncio en la página
            // aceleraba y silenciaba TODOS los videos.
            + "function adForVideo(v){var el=v;var vr=v.getBoundingClientRect();"
            + "for(var i=0;i<7&&el;i++){"
            + "var c=' '+(el.className||'')+' ';"
            + "if(/[-_ ](ad-showing|ad-interrupting|ad-playing|video-ad)[-_ ]/"
            + ".test(c))return true;"
            + "if(i>0&&el.querySelector){var r=el.getBoundingClientRect();"
            + "if(r.width<=vr.width*1.6+60&&r.height<=vr.height*1.6+60){"
            + "var marks=el.querySelectorAll(AD+','+SKIP);"
            + "for(var k=0;k<marks.length;k++)if(visible(marks[k]))return true;}}"
            + "el=el.parentElement;}return false;}"
            + "function tick(){try{"
            + "var skipBtns=document.querySelectorAll(SKIP);"
            + "var skipVisible=false;"
            + "for(var i=0;i<skipBtns.length;i++){"
            + "if(visible(skipBtns[i])&&!skipBtns[i].disabled){"
            + "skipVisible=true;"
            + "try{skipBtns[i].click();}catch(e){}}}"
            + "var videos=document.querySelectorAll('video');"
            + "for(var j=0;j<videos.length;j++){var v=videos[j];"
            + "if(!visible(v)||!adForVideo(v)){restore(v);continue;}"
            + "if(!v.__navblokOrig){"
            + "v.__navblokOrig={rate:v.playbackRate||1,"
            + "volume:(typeof v.volume==='number'?v.volume:1),"
            + "muted:!!v.muted};touched.push(v);}"
            + "v.muted=true;v.volume=0;"
            + "try{v.playbackRate=8;}catch(e){"
            + "try{v.playbackRate=4;}catch(e2){}}}"
            + "}catch(e){}}"
            + "var timer=setInterval(tick,250);tick();"
            + "window.__navblokFastAds={timer:timer,restoreAll:restoreAll};"
            + "return 'on';}catch(e){return 'error';}})()";
    }

    /** Velocidad para todos los videos HTML5 de la página. */
    static String videoSpeedScript(double rate) {
        double safe = clampVideoSpeed(rate);
        String rateText = safe == 1.0 ? "1" : (safe == 1.5 ? "1.5" : "2");
        return "(function(){try{var v=document.querySelectorAll('video');"
                + "for(var i=0;i<v.length;i++){v[i].playbackRate=" + rateText + ";}"
                + "return ''+v.length;}catch(e){return '0';}})()";
    }

    // ---------- Traducir página ----------

    /**
     * URL del traductor web público de Google para la página actual, o
     * null si no es una página http/https. Límite honesto: la dirección
     * se manda a ese traductor; no traduce dentro de apps ni páginas con
     * sesión protegida.
     */
    static String translateUrl(String url) {
        if (NetPolicy.browserHost(url) == null) return null;
        try {
            return "https://translate.google.com/translate?sl=auto&tl=es&u="
                    + java.net.URLEncoder.encode(url.trim(), "UTF-8");
        } catch (Exception e) {
            return null;
        }
    }

    // ---------- Lector limpio ----------

    /**
     * Extrae título y texto principal de la página ya cargada. Solo lee
     * texto del DOM (sin cargar scripts externos) y lo recorta para no
     * colgar la app en páginas enormes.
     */
    static String readerExtractScript() {
        return "(function(){try{"
                + "var title=(document.title||'').trim();"
                + "var nodes=document.querySelectorAll("
                + "'article p,main p,h1,h2,p,li');"
                + "var parts=[];var seen={};var total=0;"
                + "for(var i=0;i<nodes.length&&total<20000;i++){"
                + "var t=(nodes[i].innerText||nodes[i].textContent||'')"
                + ".replace(/\\s+/g,' ').trim();"
                + "if(t.length<40||seen[t])continue;"
                + "seen[t]=1;parts.push(t);total+=t.length;}"
                + "return title+'\\n\\n'+parts.join('\\n\\n');"
                + "}catch(e){return '';}})()";
    }

    /**
     * evaluateJavascript devuelve el texto como cadena JSON entre
     * comillas (o "null"). Esto lo convierte a texto normal sin librerías.
     */
    static String decodeJsStringResult(String result) {
        if (result == null) return "";
        String s = result.trim();
        if (s.equals("null") || s.length() < 2
                || s.charAt(0) != '"' || s.charAt(s.length() - 1) != '"') {
            return "";
        }
        StringBuilder out = new StringBuilder();
        for (int i = 1; i < s.length() - 1; i++) {
            char c = s.charAt(i);
            if (c != '\\' || i + 1 >= s.length() - 1) {
                out.append(c);
                continue;
            }
            char next = s.charAt(++i);
            switch (next) {
                case 'n': out.append('\n'); break;
                case 'r': out.append('\r'); break;
                case 't': out.append('\t'); break;
                case 'b': out.append('\b'); break;
                case 'f': out.append('\f'); break;
                case 'u':
                    if (i + 4 < s.length()) {
                        try {
                            out.append((char) Integer.parseInt(
                                    s.substring(i + 1, i + 5), 16));
                            i += 4;
                        } catch (Exception e) {
                            out.append('u');
                        }
                    } else {
                        out.append('u');
                    }
                    break;
                default: out.append(next); break;
            }
        }
        return out.toString();
    }

    /** Escapa texto de la página antes de meterlo en el lector. */
    static String escapeHtml(String text) {
        if (text == null) return "";
        return text.replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;")
                .replace("'", "&#39;");
    }

    /**
     * Página del lector limpio en negro/dorado. El título es la primera
     * línea del texto extraído; el resto son párrafos. Todo escapado.
     */
    static String readerHtml(String extracted) {
        String raw = extracted == null ? "" : extracted.trim();
        String title = "Lector limpio";
        String body = raw;
        int split = raw.indexOf("\n\n");
        if (split > 0 && split < 300) {
            title = raw.substring(0, split).trim();
            body = raw.substring(split + 2).trim();
        }
        if (title.isEmpty()) title = "Lector limpio";
        StringBuilder paragraphs = new StringBuilder();
        if (body.isEmpty()) {
            paragraphs.append("<p>No se encontró texto para leer en esta "
                    + "página. Vuelve atrás e inténtalo en un artículo.</p>");
        } else {
            for (String p : body.split("\n\n")) {
                String clean = p.trim();
                if (!clean.isEmpty()) {
                    paragraphs.append("<p>").append(escapeHtml(clean))
                            .append("</p>");
                }
            }
        }
        return "<html><head><meta name='viewport' "
                + "content='width=device-width, initial-scale=1'></head>"
                + "<body style='background:#0B0B0B;color:#F5F0E1;"
                + "font-family:serif;line-height:1.65;font-size:19px;"
                + "padding:28px 22px 48px'>"
                + "<p style='color:#D4AF37;font-family:sans-serif;"
                + "font-size:13px;letter-spacing:2px'>LECTOR LIMPIO · NavBLOK</p>"
                + "<h1 style='color:#F2D57E;font-size:27px;line-height:1.3'>"
                + escapeHtml(title) + "</h1>"
                + paragraphs
                + "<p style='color:#8E8E8E;font-family:sans-serif;"
                + "font-size:14px'>Usa Atrás para volver a la página.</p>"
                + "</body></html>";
    }
}
