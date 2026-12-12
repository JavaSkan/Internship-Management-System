package Internship.Management.System.account.registration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.mail.MailSendException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import static org.mockito.Mockito.*;
import static org.junit.jupiter.api.Assertions.*;
class SmtpEmailServiceTest {
    @Test void missingSmtpIsReportedAsDeliveryFailure() {
        ObjectProvider<JavaMailSender> provider = mock(ObjectProvider.class);
        assertEquals(DeliveryResult.NOT_SENT,new SmtpEmailService(provider,"ims@example.test").sendVerificationEmail("a@example.test","https://ims.example/verify"));
    }
    @Test void successfulDeliveryAndTransportFailureAreDistinct() {
        ObjectProvider<JavaMailSender> provider = mock(ObjectProvider.class);
        JavaMailSender sender=mock(JavaMailSender.class);
        when(provider.getIfAvailable()).thenReturn(sender);
        var service=new SmtpEmailService(provider,"ims@example.test");
        assertEquals(DeliveryResult.SENT,service.sendVerificationEmail("a@example.test","https://ims.example/verify?token=secret"));
        verify(sender).send(argThat((SimpleMailMessage message)->message.getText().contains("token=secret") && message.getTo()[0].equals("a@example.test")));
        doThrow(new MailSendException("offline")).when(sender).send(any(SimpleMailMessage.class));
        assertEquals(DeliveryResult.NOT_SENT,service.sendVerificationEmail("a@example.test","https://ims.example/verify"));
    }
}
