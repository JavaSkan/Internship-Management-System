package Internship.Management.System.account.registration;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailException;
import org.springframework.mail.MailAuthenticationException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;
@Service
public class SmtpEmailService implements EmailService {
    private final ObjectProvider<JavaMailSender> senders;
    private final String from;
    public SmtpEmailService(ObjectProvider<JavaMailSender> senders, @Value("${ims.mail.from:${spring.mail.username:}}") String from) {
        this.senders = senders; this.from = from;
    }
    @Override public DeliveryResult sendVerificationEmail(String email, String link) {
        JavaMailSender sender = senders.getIfAvailable();
        if (sender == null) throw new DeliveryFailure("SMTP is unavailable. Set SPRING_MAIL_HOST and SPRING_MAIL_PORT.");
        if (from.isBlank()) throw new DeliveryFailure("The sender is missing. Set SPRING_MAIL_USERNAME, SPRING_MAIL_PASSWORD and, if different, IMS_MAIL_FROM.");
        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(from); message.setTo(email); message.setSubject("Verify your IMS email");
        message.setText("Verify your email using this single-use link (expires in 24 hours):\n" + link);
        try { sender.send(message); return DeliveryResult.SENT; }
        catch (MailAuthenticationException failure) {
            throw new DeliveryFailure("Gmail rejected SMTP authentication. Check SPRING_MAIL_USERNAME and the Google App Password in SPRING_MAIL_PASSWORD.");
        } catch (MailException failure) {
            for (Throwable cause = failure; cause != null; cause = cause.getCause()) {
                if (cause instanceof java.net.SocketTimeoutException || cause instanceof java.net.ConnectException) {
                    throw new DeliveryFailure("The SMTP connection timed out or was refused. Check access to smtp.gmail.com:587.");
                }
                if (cause instanceof javax.net.ssl.SSLException) {
                    throw new DeliveryFailure("SMTP STARTTLS failed. Check Gmail port 587 and the Java trust store.");
                }
                if (cause instanceof java.net.UnknownHostException) {
                    throw new DeliveryFailure("The SMTP host could not be resolved. Check SPRING_MAIL_HOST and DNS.");
                }
            }
            throw new DeliveryFailure("Gmail did not accept the verification email. Check the SMTP sender and mail service.");
        }
    }

    static final class DeliveryFailure extends MailException {
        DeliveryFailure(String message) {
            super(message);
        }
    }
}
