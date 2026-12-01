package com.emanuelepaiano.amelielib.dto;

/**
 * NS2 (TNS2.2): rendered subject and body of the previewed email
 * (no mail is sent).
 */
public record PreviewResponse(String subject, String body) {
}
