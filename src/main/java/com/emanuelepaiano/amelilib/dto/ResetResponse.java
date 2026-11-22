package com.emanuelepaiano.amelielib.dto;

/**
 * AM11 (TAM11.1): risposta di {@code POST /api/admin/reset} — conteggi
 * dei record di business eliminati prima del reset.
 */
public record ResetResponse(long loans, long books, long members, long users) {}
