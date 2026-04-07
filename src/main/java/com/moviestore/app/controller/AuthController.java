package com.moviestore.app.controller;

import com.moviestore.app.dto.RegisterForm;
import com.moviestore.app.service.InvitationService;
import com.moviestore.app.service.UserService;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.time.LocalDateTime;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Controller
public class AuthController {
  private static final Logger log = LoggerFactory.getLogger(AuthController.class);
  private static final String REGISTER_OTP_SESSION_KEY = "registerOtp";
  private static final String RESET_OTP_SESSION_KEY = "resetOtp";
  private static final SecureRandom OTP_RANDOM = new SecureRandom();
  private final UserService userService;
  private final InvitationService invitationService;

  public AuthController(UserService userService, InvitationService invitationService) {
    this.userService = userService;
    this.invitationService = invitationService;
  }

  @GetMapping("/login")
  public String loginPage() {
    return "public/login";
  }

  @GetMapping("/register")
  public String registerPage(Model model) {
    model.addAttribute("form", new RegisterForm());
    return "public/register";
  }

  @GetMapping("/reset-password")
  public String resetPasswordPage() {
    return "public/reset-password";
  }

  @PostMapping("/register")
  public String register(@Valid @ModelAttribute("form") RegisterForm form,
                         BindingResult bindingResult,
                         Model model,
                         HttpSession session) {
    if (bindingResult.hasErrors()) {
      return "public/register";
    }
    try {
      normalizeRegisterForm(form);
      userService.validateRegistration(form);
      String otp = generateOtp();
      session.setAttribute(REGISTER_OTP_SESSION_KEY, new PendingRegistration(form, otp, LocalDateTime.now().plusMinutes(10)));
      invitationService.sendOtpEmail(form.getEmail(), "registration", otp);
      return "redirect:/register/verify";
    } catch (IllegalArgumentException ex) {
      model.addAttribute("error", ex.getMessage());
      return "public/register";
    }
  }

  @GetMapping("/register/verify")
  public String verifyRegisterPage(HttpSession session, Model model) {
    PendingRegistration pending = getPendingRegistration(session);
    if (pending == null) {
      return "redirect:/register?error=sessionExpired";
    }
    model.addAttribute("email", pending.form().getEmail());
    return "public/register-verify";
  }

  @PostMapping("/register/verify")
  public String verifyRegister(@RequestParam String otp, HttpSession session, Model model) {
    PendingRegistration pending = getPendingRegistration(session);
    if (pending == null || isExpired(pending.expiresAt())) {
      session.removeAttribute(REGISTER_OTP_SESSION_KEY);
      return "redirect:/register?error=otpExpired";
    }
    if (!pending.otp().equals(otp == null ? "" : otp.trim())) {
      model.addAttribute("email", pending.form().getEmail());
      model.addAttribute("error", "Invalid OTP. Please try again.");
      return "public/register-verify";
    }
    try {
      userService.register(pending.form());
      session.removeAttribute(REGISTER_OTP_SESSION_KEY);
      return "redirect:/login?registered";
    } catch (IllegalArgumentException ex) {
      session.removeAttribute(REGISTER_OTP_SESSION_KEY);
      return "redirect:/register?error=" + URLEncoder.encode(ex.getMessage(), StandardCharsets.UTF_8);
    } catch (Exception ex) {
      log.error("Registration verification failed for email={}", pending.form().getEmail(), ex);
      session.removeAttribute(REGISTER_OTP_SESSION_KEY);
      return "redirect:/register?error=" + URLEncoder.encode(
          "Registration could not be completed right now. Please try again.",
          StandardCharsets.UTF_8);
    }
  }

  @PostMapping("/register/resend-otp")
  public String resendRegisterOtp(HttpSession session, Model model) {
    PendingRegistration pending = getPendingRegistration(session);
    if (pending == null) {
      return "redirect:/register?error=sessionExpired";
    }
    String otp = generateOtp();
    PendingRegistration refreshed = new PendingRegistration(pending.form(), otp, LocalDateTime.now().plusMinutes(10));
    session.setAttribute(REGISTER_OTP_SESSION_KEY, refreshed);
    invitationService.sendOtpEmail(refreshed.form().getEmail(), "registration", otp);
    model.addAttribute("email", refreshed.form().getEmail());
    model.addAttribute("success", "A new OTP has been sent to your email.");
    return "public/register-verify";
  }

  @PostMapping("/reset-password/send-otp")
  public String sendResetOtp(@RequestParam String email, Model model, HttpSession session) {
    String normalizedEmail = email == null ? "" : email.trim().toLowerCase();
    if (normalizedEmail.isBlank()) {
      model.addAttribute("error", "Please enter your registered email.");
      return "public/reset-password";
    }
    if (!userService.emailExists(normalizedEmail)) {
      model.addAttribute("error", "No account found with that email.");
      return "public/reset-password";
    }
    String otp = generateOtp();
    session.setAttribute(RESET_OTP_SESSION_KEY, new PendingReset(normalizedEmail, otp, LocalDateTime.now().plusMinutes(10)));
    invitationService.sendOtpEmail(normalizedEmail, "password reset", otp);
    return "redirect:/reset-password/verify";
  }

  @GetMapping("/reset-password/verify")
  public String verifyResetPage(HttpSession session, Model model) {
    PendingReset pending = getPendingReset(session);
    if (pending == null) {
      return "redirect:/reset-password?error=sessionExpired";
    }
    model.addAttribute("email", pending.email());
    return "public/reset-password-verify";
  }

  @PostMapping("/reset-password/verify")
  public String verifyReset(@RequestParam String otp,
                            @RequestParam String password,
                            @RequestParam String confirmPassword,
                            HttpSession session,
                            Model model) {
    PendingReset pending = getPendingReset(session);
    if (pending == null || isExpired(pending.expiresAt())) {
      session.removeAttribute(RESET_OTP_SESSION_KEY);
      return "redirect:/reset-password?error=otpExpired";
    }
    if (!pending.otp().equals(otp == null ? "" : otp.trim())) {
      model.addAttribute("email", pending.email());
      model.addAttribute("error", "Invalid OTP. Please try again.");
      return "public/reset-password-verify";
    }
    if (!password.equals(confirmPassword)) {
      model.addAttribute("email", pending.email());
      model.addAttribute("error", "Passwords do not match.");
      return "public/reset-password-verify";
    }
    try {
      userService.updatePasswordByEmail(pending.email(), password);
      session.removeAttribute(RESET_OTP_SESSION_KEY);
      return "redirect:/login?passwordReset";
    } catch (IllegalArgumentException ex) {
      model.addAttribute("email", pending.email());
      model.addAttribute("error", ex.getMessage());
      return "public/reset-password-verify";
    }
  }

  @PostMapping("/reset-password/resend-otp")
  public String resendResetOtp(HttpSession session, Model model) {
    PendingReset pending = getPendingReset(session);
    if (pending == null) {
      return "redirect:/reset-password?error=sessionExpired";
    }
    String otp = generateOtp();
    PendingReset refreshed = new PendingReset(pending.email(), otp, LocalDateTime.now().plusMinutes(10));
    session.setAttribute(RESET_OTP_SESSION_KEY, refreshed);
    invitationService.sendOtpEmail(refreshed.email(), "password reset", otp);
    model.addAttribute("email", refreshed.email());
    model.addAttribute("success", "A new OTP has been sent to your email.");
    return "public/reset-password-verify";
  }

  private void normalizeRegisterForm(RegisterForm form) {
    form.setUsername(form.getUsername() == null ? null : form.getUsername().trim().toLowerCase());
    form.setEmail(form.getEmail() == null ? null : form.getEmail().trim().toLowerCase());
    form.setName(form.getName() == null ? null : form.getName().trim());
    form.setPhone(form.getPhone() == null ? null : form.getPhone().trim());
  }

  private String generateOtp() {
    return String.format("%06d", OTP_RANDOM.nextInt(1_000_000));
  }

  private PendingRegistration getPendingRegistration(HttpSession session) {
    Object value = session.getAttribute(REGISTER_OTP_SESSION_KEY);
    return value instanceof PendingRegistration pending ? pending : null;
  }

  private PendingReset getPendingReset(HttpSession session) {
    Object value = session.getAttribute(RESET_OTP_SESSION_KEY);
    return value instanceof PendingReset pending ? pending : null;
  }

  private boolean isExpired(LocalDateTime expiresAt) {
    return expiresAt == null || LocalDateTime.now().isAfter(expiresAt);
  }

  private record PendingRegistration(RegisterForm form, String otp, LocalDateTime expiresAt) {}

  private record PendingReset(String email, String otp, LocalDateTime expiresAt) {}
}
