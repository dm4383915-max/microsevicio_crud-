package com.porcicola.api.exception;

import org.springframework.http.HttpStatus;

/** Error de negocio/validación que se traduce a una respuesta HTTP con el formato estándar de error. */
public class ApiException extends RuntimeException {

    private final HttpStatus status;

    public ApiException(HttpStatus status, String mensaje) {
        super(mensaje);
        this.status = status;
    }

    public HttpStatus getStatus() {
        return status;
    }

    public static ApiException badRequest(String mensaje) {
        return new ApiException(HttpStatus.BAD_REQUEST, mensaje);
    }

    public static ApiException notFound(String mensaje) {
        return new ApiException(HttpStatus.NOT_FOUND, mensaje);
    }
}
