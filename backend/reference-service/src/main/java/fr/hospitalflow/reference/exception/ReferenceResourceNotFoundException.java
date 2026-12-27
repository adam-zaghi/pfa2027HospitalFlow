package fr.hospitalflow.reference.exception;

public class ReferenceResourceNotFoundException extends RuntimeException {

    public ReferenceResourceNotFoundException(String resourceType, String identifier) {
        super(resourceType + " not found: " + identifier);
    }
}
