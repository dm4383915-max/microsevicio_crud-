package com.porcicola.api.exception;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import java.sql.SQLException;
import java.util.LinkedHashMap;
import java.util.Map;

/** Traduce las excepciones a respuestas JSON con el formato { error, codigo, mensaje }. */
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger logger = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(ApiException.class)
    public ResponseEntity<Map<String, Object>> handleApi(ApiException e) {
        logger.warn("Solicitud rechazada ({}): {}", e.getStatus().value(), e.getMessage());
        return build(e.getStatus(), e.getMessage());
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<Map<String, Object>> handleIntegrity(DataIntegrityViolationException e) {
        String state = sqlState(e);
        logger.warn("Violación de integridad en la BD (SQLState {}): {}", state, e.getMostSpecificCause().getMessage());

        if ("23503".equals(state)) {
            return build(HttpStatus.CONFLICT,
                    "Operación no permitida: el registro referenciado no existe o el registro "
                            + "está siendo usado por otros registros (llave foránea).");
        }
        if ("23505".equals(state)) {
            return build(HttpStatus.CONFLICT, "Ya existe un registro con ese valor único.");
        }
        if ("23502".equals(state)) {
            return build(HttpStatus.BAD_REQUEST, "Falta un campo obligatorio o se intentó dejarlo vacío.");
        }
        if ("23514".equals(state)) {
            return build(HttpStatus.BAD_REQUEST, "Algún valor no cumple las restricciones permitidas de la tabla.");
        }
        if (state != null && state.startsWith("22")) {
            return build(HttpStatus.BAD_REQUEST, "Algún valor tiene un formato inválido o es demasiado largo.");
        }
        return build(HttpStatus.INTERNAL_SERVER_ERROR, "Error de integridad de datos en la base de datos.");
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<Map<String, Object>> handleUnreadable(HttpMessageNotReadableException e) {
        logger.warn("Cuerpo de la petición ilegible: {}", e.getMessage());
        return build(HttpStatus.BAD_REQUEST, "El cuerpo de la petición debe ser un objeto JSON válido.");
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<Map<String, Object>> handleTypeMismatch(MethodArgumentTypeMismatchException e) {
        return build(HttpStatus.BAD_REQUEST, "El parámetro '" + e.getName() + "' tiene un valor inválido.");
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<Map<String, Object>> handleGeneric(Exception e) {
        logger.error("Error interno: {}", e.getMessage(), e);
        return build(HttpStatus.INTERNAL_SERVER_ERROR, "Error interno del servidor.");
    }

    private String sqlState(Throwable e) {
        Throwable t = e;
        while (t != null) {
            if (t instanceof SQLException sql && sql.getSQLState() != null) {
                return sql.getSQLState();
            }
            t = t.getCause();
        }
        return null;
    }

    private ResponseEntity<Map<String, Object>> build(HttpStatus status, String mensaje) {
        Map<String, Object> error = new LinkedHashMap<>();
        error.put("error", true);
        error.put("codigo", status.value());
        error.put("mensaje", mensaje);
        return ResponseEntity.status(status).body(error);
    }
}
