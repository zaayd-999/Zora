package com.zora.zora.service;

import com.zora.zora.config.EnvLoader;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.stereotype.Service;
import org.springframework.mail.javamail.MimeMessageHelper;
import jakarta.mail.internet.MimeMessage;

import java.util.Properties;

@Service
public class MailService {

    public void sendRegistrationCode(String recipient, String code) {
        EnvLoader env = EnvLoader.getInstance();
        JavaMailSenderImpl sender = createSender();

        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(requiredSetting(env, "MAIL_FROM"));
        message.setTo(recipient);
        message.setSubject("Zora email verification");
        message.setText("""
                Your Zora verification code is: %s

                This code expires in 10 minutes. If you did not request it, you can ignore this email.
                """.formatted(code));
        sender.send(message);
    }

    public void sendRecoveryCode(String recipient, String code) {
        try {
            JavaMailSenderImpl sender = createSender();
            MimeMessage message = sender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, true, "UTF-8");
            helper.setFrom(requiredSetting(EnvLoader.getInstance(), "MAIL_FROM"));
            helper.setTo(recipient);
            helper.setSubject("Zora - Password Recovery");
            String html = new String(
                    getClass().getClassLoader().getResourceAsStream("templates/emails/password-recovery.html").readAllBytes(),
                    java.nio.charset.StandardCharsets.UTF_8
            ).replace("{{CODE}}", code);
            helper.setText(html, true);
            sender.send(message);
        } catch (Exception exception) {
            throw new IllegalStateException("Failed to send password recovery email", exception);
        }
    }

    public void sendWelcomeMessage(String recipient, String username) {
        try {
            String html = new String(
                    getClass().getClassLoader()
                            .getResourceAsStream("templates/emails/welcome-message.html").readAllBytes(),
                    java.nio.charset.StandardCharsets.UTF_8
            ).replace("{{USERNAME}}", username);
            JavaMailSenderImpl sender = createSender();
            MimeMessage message = sender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, true, "UTF-8");
            helper.setFrom(requiredSetting(EnvLoader.getInstance(), "MAIL_FROM"));
            helper.setTo(recipient);
            helper.setSubject("Welcome to Zora");
            helper.setText(html, true);
            sender.send(message);
        } catch (Exception exception) {
            throw new IllegalStateException("Failed to send welcome email", exception);
        }
    }

    private static JavaMailSenderImpl createSender() {
        EnvLoader env = EnvLoader.getInstance();
        JavaMailSenderImpl sender = new JavaMailSenderImpl();
        sender.setHost(requiredSetting(env, "MAIL_HOST"));
        sender.setPort(parsePort(requiredSetting(env, "MAIL_PORT")));
        sender.setUsername(requiredSetting(env, "MAIL_USERNAME"));
        sender.setPassword(requiredSetting(env, "MAIL_PASSWORD"));
        sender.setDefaultEncoding("UTF-8");
        Properties mailProperties = sender.getJavaMailProperties();
        mailProperties.put("mail.transport.protocol", "smtp");
        mailProperties.put("mail.smtp.auth", "true");
        mailProperties.put("mail.smtp.starttls.enable", "true");
        mailProperties.put("mail.smtp.connectiontimeout", "5000");
        mailProperties.put("mail.smtp.timeout", "5000");
        mailProperties.put("mail.smtp.writetimeout", "5000");
        return sender;
    }

    private static String requiredSetting(EnvLoader env, String name) {
        String value = System.getenv(name);
        if (value == null || value.isBlank()) {
            try {
                value = env.get(name);
            } catch (IllegalArgumentException exception) {
                throw new IllegalStateException(
                        "Email delivery is not configured. Set " + name
                                + " as an environment variable or in backend .env.",
                        exception
                );
            }
        }
        if (value.isBlank()) {
            throw new IllegalStateException("Email delivery setting " + name + " cannot be blank.");
        }
        return value;
    }

    private static int parsePort(String value) {
        try {
            return Integer.parseInt(value);
        } catch (NumberFormatException exception) {
            throw new IllegalStateException("MAIL_PORT must be a valid port number.", exception);
        }
    }
}
