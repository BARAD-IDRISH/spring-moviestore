package com.moviestore.app.controller;

import com.moviestore.app.model.*;
import com.moviestore.app.repository.*;
import com.moviestore.app.service.FileStorageService;
import com.moviestore.app.service.FinancialReportService;
import com.moviestore.app.service.InvitationService;
import com.moviestore.app.service.UserService;
import jakarta.servlet.http.HttpSession;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeParseException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.stream.Collectors;

@Controller
@RequestMapping("/admin")
public class AdminController {
  private static final String ADMIN_USER_OTP_SESSION_KEY = "adminUserOtpAction";
  private static final SecureRandom OTP_RANDOM = new SecureRandom();
  private static final Logger log = LoggerFactory.getLogger(AdminController.class);
  private final MovieRepository movieRepository;
  private final CinemaRepository cinemaRepository;
  private final ScreenRepository screenRepository;
  private final ShowtimeRepository showtimeRepository;
  private final ReservationRepository reservationRepository;
  private final UserRepository userRepository;
  private final UserService userService;
  private final FileStorageService fileStorageService;
  private final FinancialReportService financialReportService;
  private final InvitationService invitationService;

  public AdminController(MovieRepository movieRepository,
                         CinemaRepository cinemaRepository,
                         ScreenRepository screenRepository,
                         ShowtimeRepository showtimeRepository,
                         ReservationRepository reservationRepository,
                         UserRepository userRepository,
                         UserService userService,
                         FileStorageService fileStorageService,
                         FinancialReportService financialReportService,
                         InvitationService invitationService) {
    this.movieRepository = movieRepository;
    this.cinemaRepository = cinemaRepository;
    this.screenRepository = screenRepository;
    this.showtimeRepository = showtimeRepository;
    this.reservationRepository = reservationRepository;
    this.userRepository = userRepository;
    this.userService = userService;
    this.fileStorageService = fileStorageService;
    this.financialReportService = financialReportService;
    this.invitationService = invitationService;
  }

  @GetMapping("/dashboard")
  public String dashboard(Model model) {
    model.addAttribute("users", userRepository.count());
    model.addAttribute("movies", movieRepository.count());
    model.addAttribute("cinemas", cinemaRepository.count());
    model.addAttribute("screens", screenRepository.count());
    model.addAttribute("reservations", reservationRepository.count());
    return "admin/dashboard";
  }

  @GetMapping({"", "/", "/home"})
  public String adminRoot() {
    return "redirect:/admin/dashboard";
  }

  @GetMapping({"/movies", "/movie"})
  public String movies(Model model) {
    model.addAttribute("movies", movieRepository.findAll());
    return "admin/movies";
  }

  @PostMapping("/movies")
  public String createMovie(@RequestParam String title,
                            @RequestParam String language,
                            @RequestParam String genre,
                            @RequestParam(required = false) String formatType,
                            @RequestParam String director,
                            @RequestParam String cast,
                            @RequestParam String description,
                            @RequestParam Integer duration,
                            @RequestParam String releaseDate,
                            @RequestParam String endDate) {
    try {
      LocalDate release = LocalDate.parse(releaseDate);
      LocalDate end = LocalDate.parse(endDate);
      if (duration == null || duration < 1) {
        return "redirect:/admin/movies?error=invalidDuration";
      }
      if (end.isBefore(release)) {
        return "redirect:/admin/movies?error=" + URLEncoder.encode("End date cannot be before release date.", StandardCharsets.UTF_8);
      }

      Movie movie = new Movie();
      movie.setTitle(title);
      movie.setLanguage(language);
      movie.setGenre(genre);
      movie.setFormatType((formatType == null || formatType.isBlank()) ? "2D" : formatType);
      movie.setDirector(director);
      movie.setCast(cast);
      movie.setDescription(description);
      movie.setDuration(duration);
      movie.setReleaseDate(release);
      movie.setEndDate(end);
    movieRepository.saveAndFlush(movie);
    return "redirect:/admin/movies?success=movieCreated";
    } catch (DateTimeParseException ex) {
      return "redirect:/admin/movies?error=invalidDate";
    } catch (Exception ex) {
      log.error("Movie creation failed for title={}", title, ex);
      return "redirect:/admin/movies?error=" + URLEncoder.encode(resolveMovieCreateError(ex), StandardCharsets.UTF_8);
    }
  }

  @PostMapping("/movies/{id}/image")
  public String uploadMovieImage(@PathVariable Long id, @RequestParam("file") MultipartFile file) {
    Movie movie = movieRepository.findById(id).orElse(null);
    if (movie == null) {
      return "redirect:/admin/movies?error=movieNotFound";
    }
    String path = fileStorageService.store(file, "movies");
    movie.setImage(path);
    movieRepository.save(movie);
    return "redirect:/admin/movies";
  }

  @PostMapping("/movies/{id}/delete")
  public String deleteMovie(@PathVariable Long id) {
    Movie movie = movieRepository.findById(id).orElse(null);
    if (movie == null) {
      return "redirect:/admin/movies?error=movieNotFound";
    }
    if (showtimeRepository.existsByMovieId(id)) {
      return "redirect:/admin/movies?error=movieHasShowtimes";
    }
    try {
      movieRepository.delete(movie);
      movieRepository.flush();
      return "redirect:/admin/movies?success=movieDeleted";
    } catch (Exception ex) {
      log.error("Movie delete blocked for movieId={}", id, ex);
      return "redirect:/admin/movies?error=" + resolveMovieDeleteError(ex);
    }
  }

  @GetMapping({"/cinemas", "/cinema"})
  public String cinemas(Model model) {
    User current = userService.getCurrentUser();
    if (current == null) {
      return "redirect:/login";
    }
    if (current.getRole() == Role.SUPERADMIN) {
      model.addAttribute("cinemas", cinemaRepository.findAll());
    } else {
      model.addAttribute("cinemas", cinemaRepository.findByOwnerId(current.getId()));
    }
    return "admin/cinemas";
  }

  @PostMapping("/cinemas")
  public String createCinema(@RequestParam String name,
                             @RequestParam String city,
                             @RequestParam String address,
                             @RequestParam String pinCode) {
    User current = userService.getCurrentUser();
    if (current == null) {
      return "redirect:/login";
    }
    Cinema cinema = new Cinema();
    cinema.setName(name);
    cinema.setCity(city);
    cinema.setAddress(address);
    cinema.setPinCode(pinCode);
    cinema.setTicketPrice(0.0);
    cinema.setRowsCount(0);
    cinema.setColsCount(0);
    cinema.setOwner(current);
    cinemaRepository.save(cinema);
    Screen screen = new Screen();
    screen.setName("Screen 1");
    screen.setRowsCount(8);
    screen.setColsCount(10);
    screen.setCinema(cinema);
    screenRepository.save(screen);
    return "redirect:/admin/cinemas?success=cinemaCreated";
  }

  @GetMapping({"/screens", "/screen"})
  public String screens(Model model) {
    User current = userService.getCurrentUser();
    if (current == null) {
      return "redirect:/login";
    }
    if (current.getRole() == Role.SUPERADMIN) {
      model.addAttribute("screens", screenRepository.findAll());
      model.addAttribute("cinemas", cinemaRepository.findAll());
    } else {
      model.addAttribute("screens", screenRepository.findByCinemaOwnerId(current.getId()));
      model.addAttribute("cinemas", cinemaRepository.findByOwnerId(current.getId()));
    }
    return "admin/screens";
  }

  @PostMapping("/screens")
  public String createScreen(@RequestParam String name,
                             @RequestParam Integer rowsCount,
                             @RequestParam Integer colsCount,
                             @RequestParam(required = false) String premiumSeats,
                             @RequestParam(required = false) String goldSeats,
                             @RequestParam(required = false) String silverSeats,
                             @RequestParam Long cinemaId) {
    User current = userService.getCurrentUser();
    if (current == null) {
      return "redirect:/login";
    }
    Cinema cinema = cinemaRepository.findById(cinemaId).orElse(null);
    if (cinema == null) {
      return "redirect:/admin/screens?error=cinemaNotFound";
    }
    if (!canManageCinema(current, cinema)) {
      return "redirect:/admin/screens?error=cinemaForbidden";
    }
    Screen screen = new Screen();
    screen.setName(name);
    screen.setRowsCount(rowsCount);
    screen.setColsCount(colsCount);
    screen.setPremiumSeats(premiumSeats == null || premiumSeats.isBlank() ? null : premiumSeats.trim());
    screen.setGoldSeats(goldSeats == null || goldSeats.isBlank() ? null : goldSeats.trim());
    screen.setSilverSeats(silverSeats == null || silverSeats.isBlank() ? null : silverSeats.trim());
    screen.setCinema(cinema);
    screenRepository.save(screen);
    return "redirect:/admin/screens?success=screenCreated";
  }

  @PostMapping("/screens/{id}/delete")
  public String deleteScreen(@PathVariable Long id) {
    Screen screen = screenRepository.findById(id).orElse(null);
    if (screen == null) {
      return "redirect:/admin/screens?error=screenNotFound";
    }
    User current = userService.getCurrentUser();
    if (!canManageCinema(current, screen.getCinema())) {
      return "redirect:/admin/screens?error=cinemaForbidden";
    }
    try {
      screenRepository.deleteById(id);
      screenRepository.flush();
      return "redirect:/admin/screens?success=screenDeleted";
    } catch (Exception ex) {
      log.error("Screen delete failed for screenId={}", id, ex);
      return "redirect:/admin/screens?error=screenDeleteFailed";
    }
  }

  @PostMapping("/cinemas/{id}/image")
  public String uploadCinemaImage(@PathVariable Long id, @RequestParam("file") MultipartFile file) {
    Cinema cinema = cinemaRepository.findById(id).orElse(null);
    if (cinema == null) {
      return "redirect:/admin/cinemas?error=cinemaNotFound";
    }
    User current = userService.getCurrentUser();
    if (!canManageCinema(current, cinema)) {
      return "redirect:/admin/cinemas?error=forbidden";
    }
    String path = fileStorageService.store(file, "cinemas");
    cinema.setImage(path);
    cinemaRepository.save(cinema);
    return "redirect:/admin/cinemas";
  }

  @PostMapping("/cinemas/{id}/delete")
  @Transactional
  public String deleteCinema(@PathVariable Long id) {
    Cinema cinema = cinemaRepository.findById(id).orElse(null);
    if (cinema == null) {
      return "redirect:/admin/cinemas?error=cinemaNotFound";
    }
    User current = userService.getCurrentUser();
    if (!canManageCinema(current, cinema)) {
      return "redirect:/admin/cinemas?error=forbidden";
    }
    try {
      reservationRepository.deleteByShowtimeCinemaId(id);
      showtimeRepository.deleteByCinemaId(id);
      screenRepository.deleteByCinemaId(id);
      cinemaRepository.delete(cinema);
      cinemaRepository.flush();
      return "redirect:/admin/cinemas?success=cinemaDeleted";
    } catch (Exception ex) {
      log.error("Cinema delete failed for cinemaId={}", id, ex);
      return "redirect:/admin/cinemas?error=cinemaDeleteFailed";
    }
  }

  @GetMapping({"/showtimes", "/showtime"})
  public String showtimes(Model model) {
    User current = userService.getCurrentUser();
    if (current == null) {
      return "redirect:/login";
    }
    if (current.getRole() == Role.SUPERADMIN) {
      model.addAttribute("showtimes", showtimeRepository.findAll());
    } else {
      model.addAttribute("showtimes", showtimeRepository.findByCinemaOwnerId(current.getId()));
    }
    model.addAttribute("movies", movieRepository.findAll());
    if (current.getRole() == Role.SUPERADMIN) {
      model.addAttribute("cinemas", cinemaRepository.findAll());
      model.addAttribute("screens", screenRepository.findAll());
    } else {
      model.addAttribute("cinemas", cinemaRepository.findByOwnerId(current.getId()));
      model.addAttribute("screens", screenRepository.findByCinemaOwnerId(current.getId()));
    }
    return "admin/showtimes";
  }

  @PostMapping("/showtimes")
  public String createShowtime(@RequestParam Long movieId,
                               @RequestParam Long cinemaId,
                               @RequestParam Long screenId,
                               @RequestParam LocalTime startAt,
                               @RequestParam LocalDate startDate,
                               @RequestParam LocalDate endDate,
                               @RequestParam Double ticketPrice,
                               @RequestParam(required = false) Double premiumTicketPrice,
                               @RequestParam(required = false) Double goldTicketPrice,
                               @RequestParam(required = false) Double silverTicketPrice) {
    if (ticketPrice == null || ticketPrice < 0
        || isNegativePrice(premiumTicketPrice)
        || isNegativePrice(goldTicketPrice)
        || isNegativePrice(silverTicketPrice)) {
      return "redirect:/admin/showtimes?error=invalidTicketPrice";
    }

    Showtime showtime = new Showtime();
    Movie movie = movieRepository.findById(movieId).orElse(null);
    Cinema cinema = cinemaRepository.findById(cinemaId).orElse(null);
    Screen screen = screenRepository.findById(screenId).orElse(null);
    if (movie == null) {
      return "redirect:/admin/showtimes?error=movieNotFound";
    }
    if (cinema == null) {
      return "redirect:/admin/showtimes?error=cinemaNotFound";
    }
    if (screen == null) {
      return "redirect:/admin/showtimes?error=screenNotFound";
    }
    showtime.setMovie(movie);
    User current = userService.getCurrentUser();
    if (!canManageCinema(current, cinema)) {
      return "redirect:/admin/showtimes?error=cinemaForbidden";
    }
    if (!screen.getCinema().getId().equals(cinema.getId())) {
      return "redirect:/admin/showtimes?error=screenMismatch";
    }
    showtime.setCinema(cinema);
    showtime.setScreen(screen);
    showtime.setStartAt(startAt);
    showtime.setStartDate(startDate);
    showtime.setEndDate(endDate);
    showtime.setTicketPrice(normalizeMoney(ticketPrice));
    showtime.setPremiumTicketPrice(normalizeMoney(premiumTicketPrice));
    showtime.setGoldTicketPrice(normalizeMoney(goldTicketPrice));
    showtime.setSilverTicketPrice(normalizeMoney(silverTicketPrice));
    showtimeRepository.save(showtime);
    return "redirect:/admin/showtimes?success=showtimeCreated";
  }

  @PostMapping("/showtimes/{id}/delete")
  public String deleteShowtime(@PathVariable Long id) {
    Showtime showtime = showtimeRepository.findById(id).orElse(null);
    if (showtime == null) {
      return "redirect:/admin/showtimes?error=showtimeNotFound";
    }
    User current = userService.getCurrentUser();
    if (!canManageCinema(current, showtime.getCinema())) {
      return "redirect:/admin/showtimes?error=cinemaForbidden";
    }
    showtimeRepository.deleteById(id);
    return "redirect:/admin/showtimes?success=showtimeDeleted";
  }

  @GetMapping({"/reservations", "/reservation"})
  public String reservations(Model model) {
    User current = userService.getCurrentUser();
    if (current == null) {
      return "redirect:/login";
    }
    if (current.getRole() == Role.SUPERADMIN) {
      model.addAttribute("reservations", reservationRepository.findAll());
    } else {
      model.addAttribute("reservations", reservationRepository.findByShowtimeCinemaOwnerId(current.getId()));
    }
    return "admin/reservations";
  }

  @PostMapping("/reservations/{id}/delete")
  public String deleteReservation(@PathVariable Long id) {
    Reservation reservation = reservationRepository.findWithDetailsById(id).orElse(null);
    if (reservation == null || reservation.getShowtime() == null) {
      return "redirect:/admin/reservations?error=reservationNotFound";
    }
    User current = userService.getCurrentUser();
    if (!canManageCinema(current, reservation.getShowtime().getCinema())) {
      return "redirect:/admin/reservations?error=cinemaForbidden";
    }
    reservationRepository.deleteById(id);
    return "redirect:/admin/reservations?success=reservationDeleted";
  }

  @GetMapping({"/users", "/user"})
  public String users(Model model) {
    User current = userService.getCurrentUser();
    if (current == null || current.getRole() != Role.SUPERADMIN) {
      return "redirect:/admin/dashboard?error=accessDenied";
    }
    model.addAttribute("users", userRepository.findAll());
    model.addAttribute("smtpMailbox", invitationService.getSmtpMailbox());
    return "admin/users";
  }

  @GetMapping({"/account", "/accounts"})
  public String account(Model model) {
    User current = userService.getCurrentUser();
    if (current == null) {
      return "redirect:/login";
    }
    model.addAttribute("user", current);
    return "admin/account";
  }

  @GetMapping({"/reports", "/financial-reports"})
  public String reports(Model model) {
    User current = userService.getCurrentUser();
    if (current == null) {
      return "redirect:/login";
    }
    List<Showtime> accessibleShowtimes = financialReportService.getAccessibleShowtimes(current);
    model.addAttribute("reportRecipient", current.getEmail());
    model.addAttribute("cinemas", financialReportService.getAccessibleCinemas(current));
    model.addAttribute("showtimes", accessibleShowtimes);
    model.addAttribute("movies", accessibleShowtimes.stream()
        .map(Showtime::getMovie)
        .filter(java.util.Objects::nonNull)
        .collect(Collectors.toMap(Movie::getId, movie -> movie, (left, right) -> left, LinkedHashMap::new))
        .values());
    return "admin/reports";
  }

  @PostMapping("/reports/send")
  public String sendReport(@RequestParam String reportType,
                           @RequestParam(required = false) String reportDate,
                           @RequestParam(required = false) String reportMonth,
                           @RequestParam(required = false) Long movieId,
                           @RequestParam(required = false) Long cinemaId,
                           @RequestParam(required = false) Long showtimeId) {
    User current = userService.getCurrentUser();
    if (current == null) {
      return "redirect:/login";
    }
    try {
      financialReportService.sendReport(current, reportType, reportDate, reportMonth, movieId, cinemaId, showtimeId);
      return "redirect:/admin/reports?success=reportSent";
    } catch (DateTimeParseException ex) {
      return "redirect:/admin/reports?error=" + URLEncoder.encode("Please select a valid date or month.", StandardCharsets.UTF_8);
    } catch (IllegalArgumentException | IllegalStateException ex) {
      return "redirect:/admin/reports?error=" + URLEncoder.encode(ex.getMessage(), StandardCharsets.UTF_8);
    } catch (Exception ex) {
      log.error("Financial report email failed for userId={}, reportType={}", current.getId(), reportType, ex);
      return "redirect:/admin/reports?error=" + URLEncoder.encode("Unable to send the financial report right now.", StandardCharsets.UTF_8);
    }
  }

  @PostMapping("/users/{id}/role")
  public String updateUserRole(@PathVariable Long id, @RequestParam Role role, HttpSession session) {
    User current = userService.getCurrentUser();
    if (current == null || current.getRole() != Role.SUPERADMIN) {
      return "redirect:/admin/dashboard?error=accessDenied";
    }
    User user = userRepository.findById(id).orElse(null);
    if (user == null) {
      return "redirect:/admin/users?error=userNotFound";
    }
    if (role == null) {
      return "redirect:/admin/users?error=" + URLEncoder.encode("Please select a valid role.", StandardCharsets.UTF_8);
    }
    if (requiresOtpForRoleChange(user.getRole(), role)) {
      return startSensitiveUserActionVerification(current, user, role, "ROLE_CHANGE", session);
    }
    user.setRole(role);
    userRepository.save(user);
    return "redirect:/admin/users?success=userUpdated";
  }

  @PostMapping("/users/{id}/delete")
  public String deleteUser(@PathVariable Long id, HttpSession session) {
    User current = userService.getCurrentUser();
    if (current == null || current.getRole() != Role.SUPERADMIN) {
      return "redirect:/admin/dashboard?error=accessDenied";
    }
    User user = userRepository.findById(id).orElse(null);
    if (user == null) {
      return "redirect:/admin/users?error=userNotFound";
    }
    if (current.getId().equals(user.getId())) {
      return "redirect:/admin/users?error=" + URLEncoder.encode("You cannot delete your own account.", StandardCharsets.UTF_8);
    }
    return startSensitiveUserActionVerification(current, user, null, "DELETE", session);
  }

  @GetMapping("/users/verify-otp")
  public String verifyUserActionOtpPage(HttpSession session, Model model) {
    User current = userService.getCurrentUser();
    if (current == null || current.getRole() != Role.SUPERADMIN) {
      return "redirect:/admin/dashboard?error=accessDenied";
    }
    PendingAdminUserAction pending = getPendingAdminUserAction(session);
    if (pending == null) {
      return "redirect:/admin/users?error=" + URLEncoder.encode("No pending sensitive admin action found.", StandardCharsets.UTF_8);
    }
    if (isExpired(pending.expiresAt())) {
      session.removeAttribute(ADMIN_USER_OTP_SESSION_KEY);
      return "redirect:/admin/users?error=" + URLEncoder.encode("OTP expired. Please request the action again.", StandardCharsets.UTF_8);
    }
    model.addAttribute("smtpMailbox", invitationService.getSmtpMailbox());
    model.addAttribute("pendingActionSummary", pending.summary());
    return "admin/users-verify-otp";
  }

  @PostMapping("/users/verify-otp")
  public String verifyUserActionOtp(@RequestParam String otp, HttpSession session, Model model) {
    User current = userService.getCurrentUser();
    if (current == null || current.getRole() != Role.SUPERADMIN) {
      return "redirect:/admin/dashboard?error=accessDenied";
    }
    PendingAdminUserAction pending = getPendingAdminUserAction(session);
    if (pending == null || isExpired(pending.expiresAt())) {
      session.removeAttribute(ADMIN_USER_OTP_SESSION_KEY);
      return "redirect:/admin/users?error=" + URLEncoder.encode("OTP expired. Please request the action again.", StandardCharsets.UTF_8);
    }
    if (!pending.otp().equals(otp == null ? "" : otp.trim())) {
      model.addAttribute("smtpMailbox", invitationService.getSmtpMailbox());
      model.addAttribute("pendingActionSummary", pending.summary());
      model.addAttribute("error", "Invalid OTP. Please try again.");
      return "admin/users-verify-otp";
    }

    try {
      if ("ROLE_CHANGE".equals(pending.actionType())) {
        User user = userRepository.findById(pending.userId()).orElse(null);
        if (user == null) {
          session.removeAttribute(ADMIN_USER_OTP_SESSION_KEY);
          return "redirect:/admin/users?error=userNotFound";
        }
        user.setRole(pending.targetRole());
        userRepository.save(user);
        session.removeAttribute(ADMIN_USER_OTP_SESSION_KEY);
        return "redirect:/admin/users?success=userUpdated";
      }

      if ("DELETE".equals(pending.actionType())) {
        User user = userRepository.findById(pending.userId()).orElse(null);
        if (user == null) {
          session.removeAttribute(ADMIN_USER_OTP_SESSION_KEY);
          return "redirect:/admin/users?error=userNotFound";
        }
        if (current.getId().equals(user.getId())) {
          session.removeAttribute(ADMIN_USER_OTP_SESSION_KEY);
          return "redirect:/admin/users?error=" + URLEncoder.encode("You cannot delete your own account.", StandardCharsets.UTF_8);
        }
        userRepository.delete(user);
        userRepository.flush();
        session.removeAttribute(ADMIN_USER_OTP_SESSION_KEY);
        return "redirect:/admin/users?success=userDeleted";
      }

      session.removeAttribute(ADMIN_USER_OTP_SESSION_KEY);
      return "redirect:/admin/users?error=" + URLEncoder.encode("Unsupported pending admin action.", StandardCharsets.UTF_8);
    } catch (Exception ex) {
      log.error("Sensitive admin user action failed for pendingAction={}", pending, ex);
      session.removeAttribute(ADMIN_USER_OTP_SESSION_KEY);
      return "redirect:/admin/users?error=" + URLEncoder.encode("User action could not be completed because it is still linked to cinemas, reservations, or other records.", StandardCharsets.UTF_8);
    }
  }

  @PostMapping("/users/resend-otp")
  public String resendUserActionOtp(HttpSession session, Model model) {
    User current = userService.getCurrentUser();
    if (current == null || current.getRole() != Role.SUPERADMIN) {
      return "redirect:/admin/dashboard?error=accessDenied";
    }
    PendingAdminUserAction pending = getPendingAdminUserAction(session);
    if (pending == null) {
      return "redirect:/admin/users?error=" + URLEncoder.encode("No pending sensitive admin action found.", StandardCharsets.UTF_8);
    }
    String otp = generateOtp();
    PendingAdminUserAction refreshed = new PendingAdminUserAction(
        pending.actionType(),
        pending.userId(),
        pending.targetRole(),
        otp,
        LocalDateTime.now().plusMinutes(10),
        pending.summary());
    session.setAttribute(ADMIN_USER_OTP_SESSION_KEY, refreshed);
    invitationService.sendAdminActionOtp(refreshed.summary(), otp);
    model.addAttribute("smtpMailbox", invitationService.getSmtpMailbox());
    model.addAttribute("pendingActionSummary", refreshed.summary());
    model.addAttribute("success", "A new OTP has been sent to the SMTP mailbox.");
    return "admin/users-verify-otp";
  }

  @PostMapping("/users/cancel-otp")
  public String cancelUserActionOtp(HttpSession session) {
    session.removeAttribute(ADMIN_USER_OTP_SESSION_KEY);
    return "redirect:/admin/users?success=" + URLEncoder.encode("Sensitive action cancelled.", StandardCharsets.UTF_8);
  }

  private boolean canManageCinema(User current, Cinema cinema) {
    if (current == null || cinema == null) {
      return false;
    }
    if (current.getRole() == Role.SUPERADMIN) {
      return true;
    }
    User owner = cinema.getOwner();
    return owner != null && owner.getId().equals(current.getId());
  }

  private boolean requiresOtpForRoleChange(Role currentRole, Role newRole) {
    return currentRole != newRole && (currentRole == Role.SUPERADMIN || newRole == Role.SUPERADMIN);
  }

  private String startSensitiveUserActionVerification(User actor,
                                                      User targetUser,
                                                      Role targetRole,
                                                      String actionType,
                                                      HttpSession session) {
    if (targetUser == null) {
      return "redirect:/admin/users?error=userNotFound";
    }
    String summary = switch (actionType) {
      case "ROLE_CHANGE" -> "Change role for " + targetUser.getUsername() + " from " + targetUser.getRole() + " to " + targetRole;
      case "DELETE" -> "Delete user " + targetUser.getUsername() + " (" + targetUser.getEmail() + ")";
      default -> "Sensitive admin user action";
    };
    String otp = generateOtp();
    session.setAttribute(ADMIN_USER_OTP_SESSION_KEY,
        new PendingAdminUserAction(actionType, targetUser.getId(), targetRole, otp, LocalDateTime.now().plusMinutes(10), summary));
    invitationService.sendAdminActionOtp(summary + " requested by " + actor.getUsername(), otp);
    return "redirect:/admin/users/verify-otp";
  }

  private String generateOtp() {
    return String.format("%06d", OTP_RANDOM.nextInt(1_000_000));
  }

  private PendingAdminUserAction getPendingAdminUserAction(HttpSession session) {
    Object value = session.getAttribute(ADMIN_USER_OTP_SESSION_KEY);
    return value instanceof PendingAdminUserAction pending ? pending : null;
  }

  private boolean isExpired(LocalDateTime expiresAt) {
    return expiresAt == null || LocalDateTime.now().isAfter(expiresAt);
  }

  private String resolveMovieCreateError(Exception ex) {
    Throwable root = ex;
    while (root.getCause() != null) {
      root = root.getCause();
    }

    String raw = root.getMessage();
    if (raw == null || raw.isBlank()) {
      return "Movie could not be created.";
    }
    if (raw.contains("format_type")) {
      return "Movie format column is missing in the database. Restart the app so schema update can run.";
    }
    if (raw.contains("Incorrect date value")) {
      return "Date value is invalid for the database.";
    }
    return raw.length() > 180 ? "Movie could not be created due to a database error." : raw;
  }

  private String resolveMovieDeleteError(Exception ex) {
    Throwable root = ex;
    while (root.getCause() != null) {
      root = root.getCause();
    }

    String raw = root.getMessage() == null ? "" : root.getMessage().toLowerCase();
    if (ex instanceof DataIntegrityViolationException
        || raw.contains("constraint")
        || raw.contains("foreign key")
        || raw.contains("could not execute statement")) {
      if (raw.contains("movie") || raw.contains("showtime")) {
        return "movieHasShowtimes";
      }
      return "movieDeleteFailed";
    }

    return "movieDeleteFailed";
  }

  private boolean isNegativePrice(Double value) {
    return value != null && value < 0;
  }

  private Double normalizeMoney(Double value) {
    if (value == null) {
      return null;
    }
    return Math.round(value * 100.0d) / 100.0d;
  }

  private record PendingAdminUserAction(String actionType,
                                        Long userId,
                                        Role targetRole,
                                        String otp,
                                        LocalDateTime expiresAt,
                                        String summary) {}
}
