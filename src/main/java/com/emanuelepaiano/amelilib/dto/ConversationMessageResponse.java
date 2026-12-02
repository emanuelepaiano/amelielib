package com.emanuelepaiano.amelielib.dto;

/**
 * AG6 (TAG6.2): messaggio di una conversazione dell'assistente
 * (role: user/assistant).
 */
public record ConversationMessageResponse(
        String role,
        String content) {
}
