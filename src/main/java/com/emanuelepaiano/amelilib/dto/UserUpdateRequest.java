package com.emanuelepaiano.amelielib.dto;

import com.emanuelepaiano.amelielib.model.Role;

/**
 * AM2 (TAM2.4): aggiornamento di un utente — ogni campo è opzionale
 * (role, reset password, attivo/inattivo); almeno uno deve essere presente
 * (altrimenti 400).
 */
public record UserUpdateRequest(Role role, String password, Boolean active) {
}
