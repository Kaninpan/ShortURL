package project.shorturl.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;

@Service
public class AccountEmailSender {

    private final JavaMailSender mailSender;
    private final String from;
    private final String baseUrl;
    private final String frontendUrl;

    public AccountEmailSender(
            JavaMailSender mailSender,
            @Value("${shorturl.mail.from}") String from,
            @Value("${shorturl.base-url}") String baseUrl,
            @Value("${shorturl.frontend-url}") String frontendUrl) {
        this.mailSender = mailSender;
        this.from = from;
        this.baseUrl = baseUrl.replaceAll("/+$", "");
        this.frontendUrl = frontendUrl.replaceAll("/+$", "");
    }

    public void sendVerification(String email, String token) {
        String link = baseUrl + "/api/users/verify-email?token=" + token;
        send(email, "Verify your ShortURL email",
                "Verify your email within 24 hours using this link:\n" + link);
    }

    public void sendPasswordReset(String email, String token) {
        String link = frontendUrl + "/reset-password?token=" + token;
        send(email, "Reset your ShortURL password",
                "Reset your password within 30 minutes using this link:\n" + link
                        + "\nIf you do not have a frontend, submit this token to POST /api/auth/reset-password:\n"
                        + token);
    }

    private void send(String recipient, String subject, String body) {
        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(from);
        message.setTo(recipient);
        message.setSubject(subject);
        message.setText(body);
        mailSender.send(message);
    }
}
