package com.emanuelepaiano.amelielib.exception;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.time.LocalDateTime;
import java.util.stream.Collectors;

/**
 * Gestione centralizzata degli errori (B-12): un unico punto che trasforma
 * le eccezioni di dominio in risposte JSON `{timestamp, status, error, message}`.
 * I controller non fanno più try/catch.
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(ResourceNotFoundException.class)
    public ResponseEntity<ErrorResponse> handleNotFound(ResourceNotFoundException ex) {
        return buildResponse(HttpStatus.NOT_FOUND, ex.getMessage());
    }

    @ExceptionHandler(BusinessException.class)
    public ResponseEntity<ErrorResponse> handleBusiness(BusinessException ex) {
        return buildResponse(HttpStatus.BAD_REQUEST, ex.getMessage());
    }

    // FE9: accesso non autorizzato → 401 (il filtro scrive direttamente il 401,
    // questo handler copre il lancio delle eccezioni a livello service/controller)
    @ExceptionHandler(UnauthorizedException.class)
    public ResponseEntity<ErrorResponse> handleUnauthorized(UnauthorizedException ex) {
        return buildResponse(HttpStatus.UNAUTHORIZED, ex.getMessage());
    }

    // AM2: ruolo insufficiente per la risorsa (es. Operator su /api/admin/**) → 403
    @ExceptionHandler(ForbiddenException.class)
    public ResponseEntity<ErrorResponse> handleForbidden(ForbiddenException ex) {
        return buildResponse(HttpStatus.FORBIDDEN, ex.getMessage());
    }

    // T1.5: body di richiesta non valido (Bean Validation) → 400 con body JSON
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ErrorResponse> handleValidation(MethodArgumentNotValidException ex) {
        String details = ex.getBindingResult().getFieldErrors().stream()
                .map(fe -> fe.getField() + " (" + fe.getDefaultMessage() + ")")
                .collect(Collectors.joining(", "));
        return buildResponse(HttpStatus.BAD_REQUEST, "Dati di richiesta non validi: " + details);
    }

    // AM5 (TAM5.1): corpo di richiesta non JSON/non deserializzabile (es. import backup
    // con body malformato) -> 400, non 500
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ErrorResponse> handleUnreadable(HttpMessageNotReadableException ex) {
        return buildResponse(HttpStatus.BAD_REQUEST, "Corpo di richiesta non valido (JSON malformato)");
    }

    // AM10 (TAM10.1): import multipart senza la parte `file` -> 400, non 500
    @ExceptionHandler(MissingServletRequestPartException.class)
    public ResponseEntity<ErrorResponse> handleMissingPart(MissingServletRequestPartException ex) {
        return buildResponse(HttpStatus.BAD_REQUEST, "File '" + ex.getRequestPartName() + "' mancante nella richiesta");
    }

    // T2.6: valore non convertibile per un parametro di query (es. status=FOO) -> 400
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ErrorResponse> handleTypeMismatch(MethodArgumentTypeMismatchException ex) {
        return buildResponse(HttpStatus.BAD_REQUEST,
                "Parametro " + ex.getName() + " non valido: " + ex.getValue());
    }

    // M5: percorso sconosciuto (es. endpoint rimosso) -> 404, non 500
    @ExceptionHandler(NoResourceFoundException.class)
    public ResponseEntity<ErrorResponse> handleNoResource(NoResourceFoundException ex) {
        return buildResponse(HttpStatus.NOT_FOUND, "Risorsa non trovata");
    }

    // AG3 (TAG3.1): nessun provider LLM configurato -> 503
    @ExceptionHandler(AssistantNotConfiguredException.class)
    public ResponseEntity<ErrorResponse> handleAssistantNotConfigured(AssistantNotConfiguredException ex) {
        return buildResponse(HttpStatus.SERVICE_UNAVAILABLE, ex.getMessage());
    }

    // AG3 (TAG3.1): errore del provider LLM (HTTP non 2xx, risposta non valida) -> 502
    @ExceptionHandler(LlmProviderException.class)
    public ResponseEntity<ErrorResponse> handleLlmProvider(LlmProviderException ex) {
        return buildResponse(HttpStatus.BAD_GATEWAY, ex.getMessage());
    }

    // AG3 (TAG3.1): timeout della chiamata al provider LLM (limite 60 s) -> 504
    @ExceptionHandler(AssistantTimeoutException.class)
    public ResponseEntity<ErrorResponse> handleAssistantTimeout(AssistantTimeoutException ex) {
        return buildResponse(HttpStatus.GATEWAY_TIMEOUT, ex.getMessage());
    }

    // NS1 (TNS1.2): servizio email non configurato (manca host o from) -> 503
    @ExceptionHandler(MailNotConfiguredException.class)
    public ResponseEntity<ErrorResponse> handleMailNotConfigured(MailNotConfiguredException ex) {
        return buildResponse(HttpStatus.SERVICE_UNAVAILABLE, ex.getMessage());
    }

    // NS1 (TNS1.2): errore di trasporto SMTP -> 502
    @ExceptionHandler(MailSendException.class)
    public ResponseEntity<ErrorResponse> handleMailSend(MailSendException ex) {
        return buildResponse(HttpStatus.BAD_GATEWAY, ex.getMessage());
    }

    // Ultima difesa: qualsiasi altro errore non previsto risponde 500 con body JSON
    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErrorResponse> handleUnexpected(Exception ex) {
        return buildResponse(HttpStatus.INTERNAL_SERVER_ERROR, "Errore interno imprevisto.");
    }

    private ResponseEntity<ErrorResponse> buildResponse(HttpStatus status, String message) {
        return ResponseEntity.status(status)
                .body(new ErrorResponse(LocalDateTime.now(), status.value(), status.getReasonPhrase(), message));
    }

    private record ErrorResponse(LocalDateTime timestamp, int status, String error, String message) {}
}
