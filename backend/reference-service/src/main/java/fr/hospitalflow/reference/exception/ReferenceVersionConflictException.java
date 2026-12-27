package fr.hospitalflow.reference.exception;

public class ReferenceVersionConflictException extends RuntimeException {

    public ReferenceVersionConflictException(String resourceType, String identifier, Long expected, Long actual) {
        super(resourceType + " " + identifier + " has version " + actual + ", not " + expected);
    }
}
