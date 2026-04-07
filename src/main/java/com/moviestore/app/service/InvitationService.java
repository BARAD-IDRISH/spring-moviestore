package com.moviestore.app.service;

import com.moviestore.app.model.Reservation;
import com.moviestore.app.model.User;
import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailAuthenticationException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;

@Service
public class InvitationService {
  private final JavaMailSender mailSender;

  @Value("${app.mail-from:no-reply@moviestore.local}")
  private String mailFrom;

  @Value("${app.base-url:http://localhost:8080}")
  private String baseUrl;

  @Value("${spring.mail.username:${app.mail-from:no-reply@moviestore.local}}")
  private String smtpMailbox;

  public InvitationService(JavaMailSender mailSender) {
    this.mailSender = mailSender;
  }

  public void sendReservationInvitation(Reservation reservation, String hostName, String to) {
    if (to.isBlank()) return;
    try {
      MimeMessage msg = mailSender.createMimeMessage();
      MimeMessageHelper helper = new MimeMessageHelper(msg, true, "UTF-8");
      helper.setFrom(mailFrom);
      helper.setTo(to);
      helper.setSubject("Movie Invitation: " + reservation.getShowtime().getMovie().getTitle());

      String checkinUrl = baseUrl + "/checkin/" + reservation.getId();
      String qrUrl = baseUrl + reservation.getQrCodePath();
      String screenName = reservation.getShowtime().getScreen() == null ? "TBA" : reservation.getShowtime().getScreen().getName();
      String html = "<h2>You are invited to a movie!</h2>"
          + "<p><strong>Host:</strong> " + hostName + "</p>"
          + "<p><strong>Movie:</strong> " + reservation.getShowtime().getMovie().getTitle() + "</p>"
          + "<p><strong>Cinema:</strong> " + reservation.getShowtime().getCinema().getName() + "</p>"
          + "<p><strong>Screen:</strong> " + screenName + "</p>"
          + "<p><strong>Date:</strong> " + reservation.getShowDate() + "</p>"
          + "<p><strong>Time:</strong> " + reservation.getShowtime().getStartAt() + "</p>"
          + "<p><strong>Seats:</strong> " + reservation.getSeatLabels() + "</p>"
          + "<p><a href='" + checkinUrl + "'>Check-in link</a></p>"
          + "<p>Ticket QR:</p><img src='" + qrUrl + "' alt='QR code' style='max-width:220px;'/>";

      helper.setText(html, true);
      mailSender.send(msg);
    } catch (MailAuthenticationException e) {
      throw new IllegalStateException("Email is not configured. Set MAIL_USERNAME/MAIL_PASSWORD.");
    } catch (MessagingException e) {
      throw new RuntimeException("Failed to compose invitation email", e);
    }
  }

  public void sendPaymentConfirmationToUser(Reservation reservation, User user) {
    if (user == null || user.getEmail() == null || user.getEmail().isBlank()) {
      throw new IllegalArgumentException("No registered email found for this user.");
    }
    try {
      MimeMessage msg = mailSender.createMimeMessage();
      MimeMessageHelper helper = new MimeMessageHelper(msg, true, "UTF-8");
      helper.setFrom(mailFrom);
      helper.setTo(user.getEmail().trim());
      helper.setSubject("Payment Confirmed: " + reservation.getShowtime().getMovie().getTitle());

      String checkinUrl = baseUrl + "/checkin/" + reservation.getId();
      String qrUrl = baseUrl + reservation.getQrCodePath();
      String screenName = reservation.getShowtime().getScreen() == null ? "TBA" : reservation.getShowtime().getScreen().getName();
      String html = "<h2>Payment Successful</h2>"
          + "<p>Your booking is confirmed.</p>"
          + "<p><strong>Movie:</strong> " + reservation.getShowtime().getMovie().getTitle() + "</p>"
          + "<p><strong>Cinema:</strong> " + reservation.getShowtime().getCinema().getName() + "</p>"
          + "<p><strong>Screen:</strong> " + screenName + "</p>"
          + "<p><strong>Date:</strong> " + reservation.getShowDate() + "</p>"
          + "<p><strong>Time:</strong> " + reservation.getShowtime().getStartAt() + "</p>"
          + "<p><strong>Seats:</strong> " + reservation.getSeatLabels() + "</p>"
          + "<p><strong>Total:</strong> " + reservation.getTotal() + "</p>"
          + "<p><a href='" + checkinUrl + "'>Check-in link</a></p>"
          + "<p>Ticket QR:</p><img src='" + qrUrl + "' alt='QR code' style='max-width:220px;'/>";

      helper.setText(html, true);
      mailSender.send(msg);
    } catch (MailAuthenticationException e) {
      throw new IllegalStateException("Email is not configured. Set MAIL_USERNAME/MAIL_PASSWORD.");
    } catch (MessagingException e) {
      throw new RuntimeException("Failed to compose payment confirmation email", e);
    }
  }

  public void sendFinancialReportToUser(User user, String subject, String html) {
    if (user == null || user.getEmail() == null || user.getEmail().isBlank()) {
      throw new IllegalArgumentException("No registered email found for this user.");
    }
    try {
      MimeMessage msg = mailSender.createMimeMessage();
      MimeMessageHelper helper = new MimeMessageHelper(msg, true, "UTF-8");
      helper.setFrom(mailFrom);
      helper.setTo(user.getEmail().trim());
      helper.setSubject(subject);
      helper.setText(html, true);
      mailSender.send(msg);
    } catch (MailAuthenticationException e) {
      throw new IllegalStateException("Email is not configured. Set MAIL_USERNAME/MAIL_PASSWORD.");
    } catch (MessagingException e) {
      throw new RuntimeException("Failed to compose financial report email", e);
    }
  }

  public void sendOtpEmail(String to, String purpose, String otp) {
    if (to == null || to.isBlank()) {
      throw new IllegalArgumentException("Email is required.");
    }
    try {
      MimeMessage msg = mailSender.createMimeMessage();
      MimeMessageHelper helper = new MimeMessageHelper(msg, true, "UTF-8");
      helper.setFrom(mailFrom);
      helper.setTo(to.trim());
      helper.setSubject("Your MovieStore OTP for " + purpose);

      String html = "<h2>Email Verification OTP</h2>"
          + "<p>Your OTP for <strong>" + purpose + "</strong> is:</p>"
          + "<p style='font-size:28px;font-weight:700;letter-spacing:6px;'>" + otp + "</p>"
          + "<p>This OTP will expire in 10 minutes.</p>"
          + "<p>If you did not request this, you can ignore this email.</p>";

      helper.setText(html, true);
      mailSender.send(msg);
    } catch (MailAuthenticationException e) {
      throw new IllegalStateException("Email is not configured. Set MAIL_USERNAME/MAIL_PASSWORD.");
    } catch (MessagingException e) {
      throw new RuntimeException("Failed to compose OTP email", e);
    }
  }

  public void sendAdminActionOtp(String actionSummary, String otp) {
    String mailbox = smtpMailbox == null || smtpMailbox.isBlank() ? mailFrom : smtpMailbox.trim();
    if (mailbox.isBlank()) {
      throw new IllegalArgumentException("SMTP email is not configured.");
    }
    try {
      MimeMessage msg = mailSender.createMimeMessage();
      MimeMessageHelper helper = new MimeMessageHelper(msg, true, "UTF-8");
      helper.setFrom(mailFrom);
      helper.setTo(mailbox);
      helper.setSubject("MovieStore Admin OTP Verification");

      String html = "<h2>Admin Action Verification OTP</h2>"
          + "<p>An admin action requires verification before it can continue.</p>"
          + "<p><strong>Action:</strong> " + actionSummary + "</p>"
          + "<p><strong>OTP:</strong></p>"
          + "<p style='font-size:28px;font-weight:700;letter-spacing:6px;'>" + otp + "</p>"
          + "<p>This OTP will expire in 10 minutes.</p>";

      helper.setText(html, true);
      mailSender.send(msg);
    } catch (MailAuthenticationException e) {
      throw new IllegalStateException("Email is not configured. Set MAIL_USERNAME/MAIL_PASSWORD.");
    } catch (MessagingException e) {
      throw new RuntimeException("Failed to compose admin verification OTP email", e);
    }
  }

  public String getSmtpMailbox() {
    return smtpMailbox == null || smtpMailbox.isBlank() ? mailFrom : smtpMailbox.trim();
  }
}
