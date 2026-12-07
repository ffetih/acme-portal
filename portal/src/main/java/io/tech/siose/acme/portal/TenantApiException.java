package io.tech.siose.acme.portal;

class TenantApiException extends RuntimeException {

    TenantApiException(String message, Throwable cause) {
        super(message, cause);
    }
}
