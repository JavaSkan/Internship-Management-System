package Internship.Management.System.account.registration;
public interface EmailService {
    DeliveryResult sendVerificationEmail(String email, String link);
}
