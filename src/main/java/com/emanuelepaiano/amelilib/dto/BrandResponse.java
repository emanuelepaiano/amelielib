package com.emanuelepaiano.amelielib.dto;

/**
 * AM13: identità dell'app restituita da {@code GET /api/brand}
 * (tutti i ruoli autenticati) e usata dalla sidebar dopo il login.
 * `name`/`tagline` sono sempre valorizzati (default `Amelielib` /
 * `la libreria di amelie` se non configurati in Impostazioni → Avanzate);
 * `logo` è la data URL PNG personalizzata o `null` (logo predefinito).
 */
public record BrandResponse(
        String name,
        String tagline,
        String logo) {
}
