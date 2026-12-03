package com.emanuelepaiano.amelielib.dto;

/**
 * NS2 (TNS2.1): email template (the {@code id} is immutable).
 */
public record TemplateResponse(String id, String subject, String body) {
}
