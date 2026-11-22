package com.emanuelepaiano.amelielib.model;

/**
 * AM2: ruolo di autorizzazione dell'utente.
 * - {@link #ADMIN}: Administrator — tutti gli endpoint, incluso {@code /api/admin/**}.
 * - {@link #OPERATOR}: Operator — CRUD libri/iscritti/prestiti + cambio password propria.
 */
public enum Role {
    ADMIN,
    OPERATOR
}
