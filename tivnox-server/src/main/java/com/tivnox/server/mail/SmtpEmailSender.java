package com.tivnox.server.mail;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnExpression("!'${tivnox.mail.smtp-host:}'.isBlank()")
public class SmtpEmailSender implements EmailSender {

    private final JavaMailSenderImpl mail;
    private final String from;

    public SmtpEmailSender(
            @Value("${tivnox.mail.smtp-host}") String host,
            @Value("${tivnox.mail.smtp-port:587}") int port,
            @Value("${tivnox.mail.smtp-user:}") String user,
            @Value("${tivnox.mail.smtp-password:}") String password,
            @Value("${tivnox.mail.from:tivnox@localhost}") String from,
            @Value("${tivnox.mail.starttls:true}") boolean starttls) {
        this.mail = new JavaMailSenderImpl();
        this.mail.setHost(host);
        this.mail.setPort(port);
        if (user != null && !user.isBlank()) {
            this.mail.setUsername(user);
            this.mail.setPassword(password);
        }
        this.mail.getJavaMailProperties().put("mail.smtp.auth", Boolean.toString(user != null && !user.isBlank()));
        this.mail.getJavaMailProperties().put("mail.smtp.starttls.enable", Boolean.toString(starttls));
        this.from = from;
    }

    @Override
    public void send(String to, String subject, String body) {
        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(from);
        message.setTo(to);
        message.setSubject(subject);
        message.setText(body);
        mail.send(message);
    }
}
