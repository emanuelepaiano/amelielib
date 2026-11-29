package com.emanuelepaiano.amelielib.controller;

import com.emanuelepaiano.amelielib.agent.AssistantService;
import com.emanuelepaiano.amelielib.dto.AssistantRequest;
import com.emanuelepaiano.amelielib.dto.AssistantResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * AG3 (TAG3.1): assistente AI in-app — disponibile a tutti i ruoli
 * autenticati (il guard dei ruoli si applica ai tool che il modello può
 * chiamare, non all'endpoint). Errori: 503 provider non configurato,
 * 502 errore del provider, 504 timeout (60 s).
 */
@RestController
@RequestMapping("/api/assistant")
@Tag(name = "Assistente", description = "Assistente AI in-app (AG3)")
public class AssistantController {

    private final AssistantService assistantService;

    public AssistantController(AssistantService assistantService) {
        this.assistantService = assistantService;
    }

    @PostMapping("/chat")
    @Operation(summary = "Chat con l'assistente AI",
            description = "body: message (obbligatorio) + conversationId (opzionale, per continuare una conversazione esistente). "
                    + "L'assistente usa i tool della libreria (libri/iscritti/prestiti/posizioni) via function calling "
                    + "(ciclo limitato: max 5 iterazioni, timeout 60 s). "
                    + "Risposta: reply (testo del modello), actions (tool eseguiti), conversationId. "
                    + "503 se nessun provider LLM è configurato (Impostazioni → Avanzate), 502 su errore del provider, 504 su timeout. "
                    + "Tutti i ruoli autenticati.")
    public AssistantResponse chat(@Valid @RequestBody AssistantRequest request) {
        return assistantService.chat(request);
    }
}
