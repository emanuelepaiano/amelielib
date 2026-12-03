package com.emanuelepaiano.amelielib.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;

/**
 * NS1 (TNS1.2): body per il test di invio email — destinatario obbligatorio.
 */
public record NotificationTestRequest(
        @NotBlank @Email String to) {
}
