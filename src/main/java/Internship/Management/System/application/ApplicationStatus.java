package Internship.Management.System.application;

public enum ApplicationStatus {
    PENDING, ACCEPTED, REJECTED, STUDENT_CONFIRMED, UNIVERSITY_REJECTED, APPROVED, CANCELLED, WITHDRAWN;

    public boolean isUnresolved() {
        return this == PENDING || this == ACCEPTED || this == STUDENT_CONFIRMED;
    }
}
