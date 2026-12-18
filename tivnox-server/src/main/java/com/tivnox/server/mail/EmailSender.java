package com.tivnox.server.mail;

public interface EmailSender {

    void send(String to, String subject, String body);
}
