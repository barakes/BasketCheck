package io.github.barakes.basketcheck;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;

/** The answers the API gives when it says no. Each has its HTTP status. */
public final class Errors {

    private Errors() {
    }

    /** Something wrong in the request (a search too short, too many branches...). */
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public static class BadRequest extends RuntimeException {
        public BadRequest(String message) {
            super(message);
        }
    }

    @ResponseStatus(HttpStatus.NOT_FOUND)
    public static class NotFound extends RuntimeException {
        public NotFound() {
            super("Not found");
        }
    }
}
