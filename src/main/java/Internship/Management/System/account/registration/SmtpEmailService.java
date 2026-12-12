package Internship.Management.System.account.registration;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;
@Service
public class SmtpEmailService implements EmailService {
    private final ObjectProvider<JavaMailSender> senders;
    private final String from;
    public SmtpEmailService(ObjectProvider<JavaMailSender> senders, @Value("${ims.mail.from:}") String from) {
        this.senders = senders; this.from = from;
    }
    @Override public DeliveryResult sendVerificationEmail(String email, String link) {
        JavaMailSender sender = senders.getIfAvailable();
        if (sender == null || from.isBlank()) return DeliveryResult.NOT_SENT;
        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(from); message.setTo(email); message.setSubject("Verify your IMS email");
        message.setText("Verify your email using this single-use link (expires in 24 hours):\n" + link);
        try { sender.send(message); return DeliveryResult.SENT; }
        catch (MailException failure) { return DeliveryResult.NOT_SENT; }
    }
}
