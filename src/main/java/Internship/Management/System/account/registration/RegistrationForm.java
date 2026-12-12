package Internship.Management.System.account.registration;

import Internship.Management.System.account.UserType;

/** Web binding DTO only. Business validation belongs to RegistrationControl. */
public class RegistrationForm {
    private UserType userType;
    private String firstName;
    private String lastName;
    private String email;
    private String password;
    private String phoneNumber;
    private String studentNumber;
    private String academicYear;
    private String specialization;
    private RegistrationContext.OrganizationMode organizationMode;
    private Long organizationId;
    public UserType getUserType() { return userType; }
    public void setUserType(UserType userType) { this.userType = userType; }
    public String getFirstName() { return firstName; }
    public void setFirstName(String firstName) { this.firstName = firstName; }
    public String getLastName() { return lastName; }
    public void setLastName(String lastName) { this.lastName = lastName; }
    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }
    public String getPassword() { return password; }
    public void setPassword(String password) { this.password = password; }
    public String getPhoneNumber() { return phoneNumber; }
    public void setPhoneNumber(String phoneNumber) { this.phoneNumber = phoneNumber; }
    public String getStudentNumber() { return studentNumber; }
    public void setStudentNumber(String studentNumber) { this.studentNumber = studentNumber; }
    public String getAcademicYear() { return academicYear; }
    public void setAcademicYear(String academicYear) { this.academicYear = academicYear; }
    public String getSpecialization() { return specialization; }
    public void setSpecialization(String specialization) { this.specialization = specialization; }
    public RegistrationContext.OrganizationMode getOrganizationMode() { return organizationMode; }
    public void setOrganizationMode(RegistrationContext.OrganizationMode organizationMode) { this.organizationMode = organizationMode; }
    public Long getOrganizationId() { return organizationId; }
    public void setOrganizationId(Long organizationId) { this.organizationId = organizationId; }
    RegistrationData toRegistrationData() {
        RegistrationContext context = organizationMode == null ? null : new RegistrationContext(organizationMode, organizationId);
        return new RegistrationData(userType, firstName, lastName, email, password, phoneNumber,
                studentNumber, academicYear, specialization, context);
    }
    @Override public String toString() { return "RegistrationForm[personal data and password redacted]"; }
}
