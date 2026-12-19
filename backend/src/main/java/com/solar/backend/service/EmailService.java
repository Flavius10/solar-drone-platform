package com.solar.backend.service;

import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.core.io.ByteArrayResource;
import jakarta.mail.internet.MimeMessage;
import org.springframework.stereotype.Service;

@Service
public class EmailService {

    private final JavaMailSender mailSender;

    public EmailService(JavaMailSender mailSender) {
        this.mailSender = mailSender;
    }

    public void sendPasswordResetEmail(String toEmail, String username, String resetLink) {
        SimpleMailMessage message = new SimpleMailMessage();
        message.setTo(toEmail);
        message.setSubject("Solar Drone Platform - Password Reset Request");
        message.setText("Hello " + username + ",\n\n"
                + "We received a request to reset your password.\n"
                + "Click the link below to set a new password (valid for 30 minutes):\n\n"
                + resetLink + "\n\n"
                + "If you did not request this, you can safely ignore this email.\n\n"
                + "- Solar Drone Platform");
        mailSender.send(message);
    }

    public void sendCriticalDefectAlert(String toEmail, String panelLabel, String defectType, double confidenceScore) {
        SimpleMailMessage message = new SimpleMailMessage();
        message.setTo(toEmail);
        message.setSubject("Solar Drone Platform - Critical Defect Detected");
        message.setText("A critical defect was detected during the latest inspection.\n\n"
                + "Panel: " + panelLabel + "\n"
                + "Defect type: " + defectType + "\n"
                + "Confidence: " + Math.round(confidenceScore * 100) + "%\n\n"
                + "Please open a repair ticket as soon as possible.\n\n"
                + "- Solar Drone Platform");
        mailSender.send(message);
    }

    public void sendQuoteRequest(String toEmail, String companyName, String farmName, String location,
                                 String panel, String defectType, String description, String currency, String link) {
        SimpleMailMessage message = new SimpleMailMessage();
        message.setTo(toEmail);
        message.setSubject("Cerere de oferta / Quote request - " + farmName);
        message.setText("Buna ziua " + companyName + ",\n\n"
                + "Dorim o oferta de pret pentru o reparatie la o fermă solară.\n"
                + "Ferma: " + farmName + (location != null ? " (" + location + ")" : "") + "\n"
                + "Panou: " + panel + "\n"
                + "Defect: " + defectType + "\n"
                + (description != null && !description.isBlank() ? "Detalii: " + description + "\n" : "")
                + "\nPuteti trimite oferta (in " + currency + ") completand formularul de la acest link:\n"
                + link + "\n\n"
                + "Hello " + companyName + ", we would like a price quote for a repair at a solar farm. "
                + "You can submit your quote (in " + currency + ") using the link above.\n\n"
                + "- Solar Drone Platform");
        mailSender.send(message);
    }

    public void sendMonthlyReport(String toEmail, String farmName, String summary, byte[] pdf) throws Exception {
        MimeMessage message = mailSender.createMimeMessage();
        MimeMessageHelper helper = new MimeMessageHelper(message, true, "UTF-8");
        helper.setTo(toEmail);
        helper.setSubject("Monthly report - " + farmName);
        helper.setText(summary);
        helper.addAttachment("monthly-report-" + farmName.replaceAll("[^a-zA-Z0-9]", "_") + ".pdf", new ByteArrayResource(pdf));
        mailSender.send(message);
    }
}
