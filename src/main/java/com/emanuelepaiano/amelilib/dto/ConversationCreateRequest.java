package com.emanuelepaiano.amelielib.dto;

import jakarta.validation.constraints.Size;

/**
 * AG6 (TAG6.2): body di {@code POST /api/assistant/conversations} —
 * titolo opzionale (se assente viene impostato dal primo messaggio).
 */
public record ConversationCreateRequest(
        @Size(max = 200) String title) {
}
