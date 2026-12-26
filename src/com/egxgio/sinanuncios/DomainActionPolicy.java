package com.egxgio.sinanuncios;

/**
 * Qué se puede hacer al tocar un dominio del Registro (v4.0):
 * bloquearlo o permitirlo al instante, con confirmación clara.
 * Clase pura para probarla en JVM.
 */
final class DomainActionPolicy {
    static final int OFFER_BLOCK = 0;    // hoy pasa: ofrecer Bloquear
    static final int OFFER_ALLOW = 1;    // hoy cae: ofrecer Permitir
    static final int PROTECTED = 2;      // raíz protegida: no se toca

    private DomainActionPolicy() {}

    /**
     * protectedDomain gana siempre (bancos, redes, núcleo de Draftea:
     * bloquearlos rompería apps que Edgar usa). Si hoy está bloqueado
     * se ofrece permitir; si hoy pasa, bloquear.
     */
    static int offer(boolean currentlyBlocked, boolean protectedDomain) {
        if (protectedDomain) return PROTECTED;
        return currentlyBlocked ? OFFER_ALLOW : OFFER_BLOCK;
    }

    static String stateLabel(boolean currentlyBlocked, boolean protectedDomain,
                             boolean userBlocked, boolean userAllowed) {
        if (protectedDomain) {
            return "Este sitio está protegido: NavBLOK nunca lo bloquea "
                    + "para no romper tus apps.";
        }
        if (userBlocked) return "Tú lo bloqueaste desde el Registro.";
        if (userAllowed) return "Tú lo permitiste desde el Registro.";
        return currentlyBlocked
                ? "Hoy está bloqueado por las listas de NavBLOK."
                : "Hoy está permitido: pasa sin bloqueo.";
    }
}
