package fr.hospitalflow.reference.exception;

public class ActiveDataSourceConflictException extends RuntimeException {

    public ActiveDataSourceConflictException(String serviceCode, String activeSourceCode) {
        super("Service " + serviceCode + " already has active source " + activeSourceCode);
    }
}
