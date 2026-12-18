package project.shorturl.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;

@Service
public class AccountEmailSender {

    private final JavaMailSender mailSender;
    private final String from;
    private final String frontendUrl;

    public AccountEmailSender(
            JavaMailSender mailSender,
            @Value("${shorturl.mail.from}") String from,
            @Value("${shorturl.frontend-url}") String frontendUrl) {
        this.mailSender = mailSender;
        this.from = from;
        this.frontendUrl = frontendUrl.replaceAll("/+$", "");
    }

    public void sendVerification(String email, String token) {
        String link = frontendUrl + "/verify-email?token=" + token;
        send(email,
                "ยืนยันอีเมลสำหรับบัญชี ShortURL / Verify your ShortURL account",
                """
                        เรียนผู้ใช้ ShortURL

                        ขอบคุณที่สมัครใช้งาน ShortURL เพื่อเปิดใช้งานบัญชี กรุณายืนยันอีเมลภายใน 24 ชั่วโมงผ่านลิงก์ด้านล่าง

                        Dear ShortURL user,

                        Thank you for signing up for ShortURL. To activate your account, please verify your email within 24 hours using the link below.

                        ลิงก์ยืนยันอีเมล / Email verification link:
                        %s
                        """.formatted(link).strip());
    }

    public void sendEmailChangeVerification(String email, String token) {
        String link = frontendUrl + "/verify-email?token=" + token;
        send(email,
                "ยืนยันการเปลี่ยนอีเมล ShortURL / Confirm your ShortURL email change",
                """
                        เรียนผู้ใช้ ShortURL

                        เราได้รับคำขอเปลี่ยนที่อยู่อีเมลของบัญชี กรุณายืนยันภายใน 24 ชั่วโมงผ่านลิงก์ด้านล่าง อีเมลของคุณจะเปลี่ยนหลังจากยืนยันแล้วเท่านั้น

                        หากคุณไม่ได้เป็นผู้ส่งคำขอนี้ โปรดละเว้นอีเมลฉบับนี้ อีเมลปัจจุบันของคุณจะยังคงเดิม

                        Dear ShortURL user,

                        We received a request to change the email address on your account. Please confirm within 24 hours using the link below. Your email address will change only after confirmation.

                        If you did not request this change, please ignore this message. Your current email address will remain unchanged.

                        ลิงก์ยืนยันการเปลี่ยนอีเมล / Email change confirmation link:
                        %s
                        """.formatted(link).strip());
    }

    public void sendPasswordReset(String email, String token) {
        String link = frontendUrl + "/reset-password?token=" + token;
        send(email,
                "รีเซ็ตรหัสผ่าน ShortURL / Reset your ShortURL password",
                """
                        เรียนผู้ใช้ ShortURL

                        เราได้รับคำขอตั้งรหัสผ่านใหม่ กรุณาเปิดลิงก์ด้านล่างภายใน 30 นาทีเพื่อตั้งรหัสผ่านใหม่

                        หากคุณไม่ได้ส่งคำขอนี้ โปรดละเว้นอีเมลฉบับนี้ รหัสผ่านของคุณจะยังคงเดิม

                        Dear ShortURL user,

                        We received a request to reset your password. Please use the link below within 30 minutes to choose a new password.

                        If you did not request this change, please ignore this message. Your password will remain unchanged.

                        ลิงก์ตั้งรหัสผ่านใหม่ / Password reset link:
                        %s
                        """.formatted(link).strip());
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
