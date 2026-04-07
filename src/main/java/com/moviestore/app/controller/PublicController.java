package com.moviestore.app.controller;

import com.moviestore.app.dto.BookingForm;
import com.moviestore.app.model.*;
import com.moviestore.app.repository.*;
import com.moviestore.app.service.BookingService;
import com.moviestore.app.service.FileStorageService;
import com.moviestore.app.service.InvitationService;
import com.moviestore.app.service.QrCodeService;
import com.moviestore.app.service.SeatPricingService;
import com.moviestore.app.service.UserService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeParseException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Collections;
import java.util.Comparator;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

@Controller
public class PublicController {
  private static final Logger log = LoggerFactory.getLogger(PublicController.class);
  private static final int MAX_SEATS_PER_BOOKING = 10;
  private final MovieRepository movieRepository;
  private final CinemaRepository cinemaRepository;
  private final ScreenRepository screenRepository;
  private final ShowtimeRepository showtimeRepository;
  private final ReservationRepository reservationRepository;
  private final BookingService bookingService;
  private final UserService userService;
  private final UserRepository userRepository;
  private final FileStorageService fileStorageService;
  private final InvitationService invitationService;
  private final QrCodeService qrCodeService;
  private final SeatPricingService seatPricingService;

  public PublicController(MovieRepository movieRepository,
                          CinemaRepository cinemaRepository,
                          ScreenRepository screenRepository,
                          ShowtimeRepository showtimeRepository,
                          ReservationRepository reservationRepository,
                          BookingService bookingService,
                          UserService userService,
                          UserRepository userRepository,
                          FileStorageService fileStorageService,
                          InvitationService invitationService,
                          QrCodeService qrCodeService,
                          SeatPricingService seatPricingService) {
    this.movieRepository = movieRepository;
    this.cinemaRepository = cinemaRepository;
    this.screenRepository = screenRepository;
    this.showtimeRepository = showtimeRepository;
    this.reservationRepository = reservationRepository;
    this.bookingService = bookingService;
    this.userService = userService;
    this.userRepository = userRepository;
    this.fileStorageService = fileStorageService;
    this.invitationService = invitationService;
    this.qrCodeService = qrCodeService;
    this.seatPricingService = seatPricingService;
  }

  @GetMapping({"/", "/home"})
  public String home(@RequestParam(required = false, name = "genre") List<String> genres,
                     @RequestParam(required = false) String city,
                     @RequestParam(required = false) String language,
                     @RequestParam(required = false) String format,
                     Model model) {
    LocalDate today = LocalDate.now();
    List<Movie> allMovies = movieRepository.findAll();
    String selectedCity = city == null ? "" : city.trim();
    List<String> selectedGenres = genres == null ? List.of() : genres.stream()
        .filter(value -> value != null && !value.isBlank())
        .map(String::trim)
        .toList();
    List<Movie> nowShowing = allMovies.stream()
        .filter(m -> !m.getReleaseDate().isAfter(today) && !m.getEndDate().isBefore(today))
        .filter(m -> matchesGenreFilter(m.getGenre(), selectedGenres))
        .filter(m -> matchesFilter(m.getLanguage(), language))
        .filter(m -> matchesFilter(m.getFormatType(), format))
        .filter(m -> matchesCityFilter(m, selectedCity))
        .collect(Collectors.toList());
    List<Movie> comingSoon = allMovies.stream()
        .filter(m -> m.getReleaseDate().isAfter(today))
        .filter(m -> matchesGenreFilter(m.getGenre(), selectedGenres))
        .filter(m -> matchesFilter(m.getLanguage(), language))
        .filter(m -> matchesFilter(m.getFormatType(), format))
        .filter(m -> matchesCityFilter(m, selectedCity))
        .collect(Collectors.toList());

    model.addAttribute("nowShowing", nowShowing);
    model.addAttribute("comingSoon", comingSoon);
    model.addAttribute("genreOptions", collectFilterOptions(allMovies, true));
    model.addAttribute("languageOptions", collectFilterOptions(allMovies, false));
    model.addAttribute("formatOptions", List.of("2D", "3D"));
    model.addAttribute("selectedCity", selectedCity);
    model.addAttribute("selectedGenres", selectedGenres);
    model.addAttribute("selectedLanguage", language);
    model.addAttribute("selectedFormat", format);
    return "public/home";
  }

  @GetMapping({"/movies", "/movie"})
  public String movies(Model model) {
    model.addAttribute("movies", movieRepository.findAll());
    model.addAttribute("category", "all");
    return "public/movie-category";
  }

  @GetMapping({"/movies/{id}", "/movie/{id}", "/movies/details/{id}", "/movie/details/{id}"})
  public String movieDetails(@PathVariable Long id,
                             @RequestParam(required = false) String city,
                             Model model) {
    Movie movie = movieRepository.findById(id).orElse(null);
    if (movie == null) {
      return "redirect:/?movieNotFound=true";
    }
    model.addAttribute("movie", movie);
    model.addAttribute("selectedCity", city == null ? "" : city.trim());
    try {
      List<Showtime> safeShowtimes = showtimeRepository.findByMovieId(id)
          .stream()
          .filter(s -> s != null && s.getCinema() != null && s.getScreen() != null)
          .collect(Collectors.toList());
      model.addAttribute("showtimes", safeShowtimes);
    } catch (Exception ex) {
      model.addAttribute("showtimes", Collections.emptyList());
      model.addAttribute("warning", "Showtimes are temporarily unavailable for this movie.");
    }
    return "public/movie";
  }

  @GetMapping("/cinemas")
  public String cinemas(Model model) {
    model.addAttribute("cinemas", cinemaRepository.findAll());
    return "public/cinemas";
  }

  @GetMapping("/search")
  public String search(@RequestParam(required = false) String q, Model model) {
    String query = q == null ? "" : q.trim();
    model.addAttribute("searchQuery", query);

    if (query.isBlank()) {
      model.addAttribute("movies", List.of());
      model.addAttribute("searchError", "Enter a movie name to search.");
      return "public/search";
    }

    model.addAttribute("movies", movieRepository.findByTitleContainingIgnoreCaseOrderByTitleAsc(query));
    return "public/search";
  }

  @GetMapping({"/movies/category/{category}", "/movie/category/{category}"})
  public String movieCategory(@PathVariable String category, Model model) {
    LocalDate today = LocalDate.now();
    List<Movie> allMovies = movieRepository.findAll();
    List<Movie> filtered = switch (category.toLowerCase()) {
      case "nowshowing" -> allMovies.stream()
          .filter(m -> !m.getReleaseDate().isAfter(today) && !m.getEndDate().isBefore(today))
          .toList();
      case "comingsoon" -> allMovies.stream()
          .filter(m -> m.getReleaseDate().isAfter(today))
          .toList();
      default -> allMovies;
    };
    model.addAttribute("movies", filtered);
    model.addAttribute("category", category);
    return "public/movie-category";
  }

  @GetMapping({"/book/{movieId}", "/booking/{movieId}", "/movie/booking/{movieId}"})
  public String bookingPage(@PathVariable Long movieId,
                            @RequestParam(required = false) Long cinemaId,
                            @RequestParam(required = false) Long screenId,
                            @RequestParam(required = false) String date,
                            @RequestParam(required = false) String timeSlot,
                            @RequestParam(required = false) String time,
                            @RequestParam(required = false, name = "seat") List<String> selectedSeats,
                            Model model) {
    Movie movie = movieRepository.findById(movieId).orElse(null);
    if (movie == null) {
      return "redirect:/?movieNotFound=true";
    }
    List<Showtime> showtimes = showtimeRepository.findByMovieId(movieId)
        .stream()
        .filter(s -> s != null && s.getCinema() != null && s.getScreen() != null)
        .collect(Collectors.toList());
    LocalDate selectedDate = parseDate(date);
    LocalTime selectedTime = parseTime(time);
    String normalizedTimeSlot = normalizeTimeSlot(timeSlot);
    List<Showtime> relevantShowtimes = filterShowtimes(showtimes, cinemaId, screenId, selectedDate, normalizedTimeSlot);
    Showtime activeShowtime = selectedTime == null ? null : relevantShowtimes.stream()
        .filter(showtime -> showtime.getStartAt().equals(selectedTime))
        .findFirst()
        .orElse(null);
    Screen activeScreen = activeShowtime != null
        ? activeShowtime.getScreen()
        : relevantShowtimes.stream()
            .filter(showtime -> cinemaId == null || showtime.getCinema().getId().equals(cinemaId))
            .filter(showtime -> screenId == null || showtime.getScreen().getId().equals(screenId))
            .map(Showtime::getScreen)
            .findFirst()
            .orElse(null);

    List<String> takenSeats = activeShowtime != null && selectedDate != null
        ? bookingService.getTakenSeats(activeShowtime.getId(), selectedDate)
        : List.of();

    model.addAttribute("movie", movie);
    List<String> distinctSelectedSeats = selectedSeats == null ? List.of() : selectedSeats.stream().distinct().toList();
    model.addAttribute("cinemas", new ArrayList<>(showtimes.stream()
        .collect(Collectors.toMap(showtime -> showtime.getCinema().getId(), Showtime::getCinema, (left, right) -> left, LinkedHashMap::new))
        .values()));
    model.addAttribute("screens", new ArrayList<>(showtimes.stream()
        .filter(showtime -> cinemaId == null || showtime.getCinema().getId().equals(cinemaId))
        .collect(Collectors.toMap(showtime -> showtime.getScreen().getId(), Showtime::getScreen, (left, right) -> left, LinkedHashMap::new))
        .values()));
    model.addAttribute("showtimes", showtimes);
    model.addAttribute("availableDates", collectAvailableDates(relevantShowtimes));
    model.addAttribute("availableTimes", relevantShowtimes.stream()
        .map(Showtime::getStartAt)
        .distinct()
        .sorted()
        .collect(Collectors.toList()));
    model.addAttribute("selectedCinemaId", cinemaId);
    model.addAttribute("selectedScreenId", screenId);
    model.addAttribute("selectedDate", selectedDate);
    model.addAttribute("selectedTimeSlot", normalizedTimeSlot);
    model.addAttribute("selectedTime", selectedTime);
    model.addAttribute("selectedSeats", distinctSelectedSeats);
    model.addAttribute("selectedSeatsSummary", distinctSelectedSeats.isEmpty() ? "none" : String.join(", ", distinctSelectedSeats));
    model.addAttribute("selectedSeatsTotal", activeShowtime == null ? 0.0 : seatPricingService.calculateTotal(activeShowtime, distinctSelectedSeats));
    model.addAttribute("takenSeats", takenSeats);
    model.addAttribute("seatSections", buildSeatSections(activeScreen, activeShowtime, takenSeats, selectedSeats));
    model.addAttribute("seatSelectionReady", activeShowtime != null && activeScreen != null && selectedDate != null);
    return "public/booking";
  }

  @GetMapping("/book/seats")
  @ResponseBody
  public Map<String, Object> takenSeats(@RequestParam Long movieId,
                                        @RequestParam Long cinemaId,
                                        @RequestParam Long screenId,
                                        @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
                                        @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.TIME) LocalTime time) {
    Cinema cinema = cinemaRepository.findById(cinemaId).orElse(null);
    Screen screen = screenRepository.findById(screenId).orElse(null);
    if (cinema == null || screen == null || screen.getCinema() == null) {
      return Map.of(
          "takenSeats", List.of(),
          "rowsCount", 0,
          "colsCount", 0
      );
    }
    if (!screen.getCinema().getId().equals(cinema.getId())) {
      return Map.of(
          "takenSeats", List.of(),
          "rowsCount", 0,
          "colsCount", 0
      );
    }
    Showtime showtime = showtimeRepository
        .findFirstByMovieIdAndCinemaIdAndScreenIdAndStartAtAndStartDateLessThanEqualAndEndDateGreaterThanEqual(
            movieId, cinemaId, screenId, time, date, date)
        .orElse(null);
    List<String> taken = showtime == null ? List.of() : bookingService.getTakenSeats(showtime.getId(), date);
    return Map.of(
        "takenSeats", taken,
        "rowsCount", screen.getRowsCount(),
        "colsCount", screen.getColsCount()
    );
  }

  @PostMapping("/book")
  public String book(@RequestParam(required = false) Long movieId,
                     @RequestParam(required = false) String cinemaId,
                     @RequestParam(required = false) String screenId,
                     @RequestParam(required = false) String date,
                     @RequestParam(required = false) String time,
                     @RequestParam(required = false, name = "seat") List<String> seats,
                     RedirectAttributes redirectAttributes) {
    if (movieId == null) {
      return "redirect:/?movieNotFound=true";
    }
    String seatLabels = seats == null ? "" : seats.stream()
        .filter(seat -> seat != null && !seat.isBlank())
        .distinct()
        .collect(Collectors.joining(", "));
    if (cinemaId == null || screenId == null || date == null || time == null || seatLabels.isBlank()) {
      redirectAttributes.addAttribute("bookingError", "Please select cinema, screen, date, time, and at least one seat.");
      return "redirect:/book/" + movieId;
    }
    if (seats != null && seats.stream().filter(seat -> seat != null && !seat.isBlank()).distinct().count() > MAX_SEATS_PER_BOOKING) {
      redirectAttributes.addAttribute("bookingError", "You can select up to 10 seats at a time.");
      return "redirect:/book/" + movieId;
    }

    User currentUser = userService.getCurrentUser();
    if (currentUser == null) {
      return "redirect:/login";
    }

    try {
      Long cinemaIdValue;
      Long screenIdValue;
      try {
        cinemaIdValue = Long.parseLong(cinemaId);
        screenIdValue = Long.parseLong(screenId);
      } catch (NumberFormatException ex) {
        redirectAttributes.addAttribute("bookingError", "Invalid cinema or screen selection.");
        return "redirect:/book/" + movieId;
      }
      Screen screen = screenRepository.findById(screenIdValue).orElse(null);
      if (screen == null || screen.getCinema() == null || !screen.getCinema().getId().equals(cinemaIdValue)) {
        redirectAttributes.addAttribute("bookingError", "Selected screen does not match the selected cinema.");
        return "redirect:/book/" + movieId;
      }
      BookingForm form = new BookingForm();
      form.setMovieId(movieId);
      form.setCinemaId(cinemaIdValue);
      form.setScreenId(screenIdValue);
      form.setDate(LocalDate.parse(date));
      form.setTime(LocalTime.parse(time));
      form.setSeatLabels(seatLabels);
      return "redirect:/payment/checkout?movieId=" + movieId
          + "&cinemaId=" + cinemaIdValue
          + "&screenId=" + screenIdValue
          + "&date=" + URLEncoder.encode(date, StandardCharsets.UTF_8)
          + "&time=" + URLEncoder.encode(time, StandardCharsets.UTF_8)
          + "&seatLabels=" + URLEncoder.encode(seatLabels, StandardCharsets.UTF_8);
    } catch (DateTimeParseException ex) {
      redirectAttributes.addAttribute("bookingError", "Invalid date/time format.");
      return "redirect:/book/" + movieId;
    } catch (Exception ex) {
      log.error("Booking failed for movieId={}, cinemaId={}, screenId={}, date={}, time={}",
          movieId, cinemaId, screenId, date, time, ex);
      String message = resolveBookingErrorMessage(ex);
      redirectAttributes.addAttribute("bookingError", message);
      return "redirect:/book/" + movieId;
    }
  }

  @GetMapping({"/mydashboard", "/profile"})
  public String myDashboard(Model model) {
    User user = userService.getCurrentUser();
    if (user == null) return "redirect:/login";
    List<Reservation> unpaidReservations = reservationRepository.findByUserIdAndPaidFalse(user.getId());
    if (!unpaidReservations.isEmpty()) {
      reservationRepository.deleteAll(unpaidReservations);
    }
    List<Reservation> reservations = reservationRepository.findByUserIdAndPaidTrue(user.getId());
    boolean updated = false;
    for (Reservation reservation : reservations) {
      String newQrPath = qrCodeService.createReservationQr(reservation);
      if (!newQrPath.equals(reservation.getQrCodePath())) {
        reservation.setQrCodePath(newQrPath);
        updated = true;
      }
    }
    if (updated) {
      reservationRepository.saveAll(reservations);
    }
    model.addAttribute("user", user);
    model.addAttribute("reservations", reservations);
    return "public/mydashboard";
  }

  @GetMapping("/payment/checkout")
  public String paymentCheckout(@RequestParam Long movieId,
                                @RequestParam Long cinemaId,
                                @RequestParam Long screenId,
                                @RequestParam String date,
                                @RequestParam String time,
                                @RequestParam String seatLabels,
                                Model model) {
    User user = userService.getCurrentUser();
    if (user == null) return "redirect:/login";

    try {
      BookingForm form = new BookingForm();
      form.setMovieId(movieId);
      form.setCinemaId(cinemaId);
      form.setScreenId(screenId);
      form.setDate(LocalDate.parse(date));
      form.setTime(LocalTime.parse(time));
      form.setSeatLabels(seatLabels);

      Showtime showtime = showtimeRepository
          .findFirstByMovieIdAndCinemaIdAndScreenIdAndStartAtAndStartDateLessThanEqualAndEndDateGreaterThanEqual(
              movieId, cinemaId, screenId, form.getTime(), form.getDate(), form.getDate())
          .orElse(null);
      if (showtime == null) {
        return "redirect:/book/" + movieId + "?bookingError=showtimeNotFound";
      }

      List<String> seats = Arrays.stream(seatLabels.split(","))
          .map(String::trim)
          .filter(value -> !value.isBlank())
          .distinct()
          .toList();
      if (seats.isEmpty()) {
        return "redirect:/book/" + movieId + "?bookingError=noSeatsSelected";
      }

      double total = seatPricingService.calculateTotal(showtime, seats);
      model.addAttribute("paymentMode", "checkout");
      model.addAttribute("paymentConfirmAction", "/payment/checkout/confirm");
      model.addAttribute("paymentBadgeText", "Awaiting Payment");
      model.addAttribute("movieTitle", showtime.getMovie().getTitle());
      model.addAttribute("cinemaName", showtime.getCinema().getName());
      model.addAttribute("screenName", showtime.getScreen() == null ? "TBA" : showtime.getScreen().getName());
      model.addAttribute("showDate", form.getDate());
      model.addAttribute("showTime", showtime.getStartAt());
      model.addAttribute("seatLabels", String.join(", ", seats));
      model.addAttribute("totalAmount", total);
      model.addAttribute("movieId", movieId);
      model.addAttribute("cinemaId", cinemaId);
      model.addAttribute("screenId", screenId);
      model.addAttribute("timeValue", time);
      return "public/payment";
    } catch (DateTimeParseException ex) {
      return "redirect:/book/" + movieId + "?bookingError=invalidDateOrTime";
    }
  }

  @PostMapping("/profile/image")
  public String uploadProfileImage(@RequestParam("file") MultipartFile file) {
    User user = userService.getCurrentUser();
    if (user == null) return "redirect:/login";
    String path = fileStorageService.store(file, "users");
    user.setImageUrl(path);
    userRepository.save(user);
    return "redirect:/mydashboard?profileUpdated=true";
  }

  @PostMapping("/reservations/{id}/invite")
  public String invite(@PathVariable Long id) {
    User user = userService.getCurrentUser();
    if (user == null) return "redirect:/login";

    Reservation reservation = reservationRepository.findWithDetailsById(id).orElse(null);
    if (reservation == null || reservation.getUser() == null) {
      return "redirect:/mydashboard?inviteError=notFound";
    }
    if (!reservation.getUser().getId().equals(user.getId())) {
      return "redirect:/mydashboard?inviteError=unauthorized";
    }
    if (user.getEmail() == null || user.getEmail().isBlank()) {
      return "redirect:/mydashboard?inviteError=" + URLEncoder.encode("No registered email found for your account.", StandardCharsets.UTF_8);
    }

    try {
      invitationService.sendReservationInvitation(reservation, user.getName(), user.getEmail());
      return "redirect:/mydashboard?invite=success";
    } catch (Exception ex) {
      String message = ex.getMessage() == null ? "Unable to send invitations" : ex.getMessage();
      return "redirect:/mydashboard?inviteError=" + URLEncoder.encode(message, StandardCharsets.UTF_8);
    }
  }

  @PostMapping("/reservations/{id}/checkin")
  public String checkin(@PathVariable Long id) {
    Reservation reservation = reservationRepository.findWithDetailsById(id).orElse(null);
    if (reservation == null) {
      return "redirect:/mydashboard?checkinError=notFound";
    }
    reservation.setCheckin(true);
    reservationRepository.save(reservation);
    return "redirect:/mydashboard?checkin=" + id;
  }

  @GetMapping("/checkin/{id}")
  public String publicCheckin(@PathVariable Long id, Model model) {
    Reservation reservation = reservationRepository.findWithDetailsById(id).orElse(null);
    if (reservation == null) {
      return "redirect:/?checkinError=notFound";
    }
    reservation.setCheckin(true);
    reservationRepository.save(reservation);
    model.addAttribute("reservation", reservation);
    return "public/checkin";
  }

  @GetMapping("/payment/{id}")
  public String paymentPage(@PathVariable Long id, Model model) {
    User user = userService.getCurrentUser();
    if (user == null) return "redirect:/login";
    Reservation reservation = reservationRepository.findWithDetailsById(id).orElse(null);
    if (reservation == null || reservation.getUser() == null) {
      return "redirect:/mydashboard?paymentError=notFound";
    }
    if (!reservation.getUser().getId().equals(user.getId())) {
      return "redirect:/mydashboard?paymentError=unauthorized";
    }
    model.addAttribute("paymentMode", "reservation");
    model.addAttribute("paymentConfirmAction", "/payment/" + reservation.getId() + "/confirm");
    model.addAttribute("paymentBadgeText", reservation.isPaid() ? "Paid" : "Awaiting Payment");
    model.addAttribute("movieTitle", reservation.getShowtime().getMovie().getTitle());
    model.addAttribute("cinemaName", reservation.getShowtime().getCinema().getName());
    model.addAttribute("screenName", reservation.getShowtime().getScreen() == null ? "TBA" : reservation.getShowtime().getScreen().getName());
    model.addAttribute("showDate", reservation.getShowDate());
    model.addAttribute("showTime", reservation.getShowtime().getStartAt());
    model.addAttribute("seatLabels", reservation.getSeatLabels());
    model.addAttribute("totalAmount", reservation.getTotal());
    model.addAttribute("reservation", reservation);
    return "public/payment";
  }

  @PostMapping("/payment/checkout/confirm")
  public String confirmCheckoutPayment(@RequestParam Long movieId,
                                       @RequestParam Long cinemaId,
                                       @RequestParam Long screenId,
                                       @RequestParam String date,
                                       @RequestParam String time,
                                       @RequestParam String seatLabels) {
    User user = userService.getCurrentUser();
    if (user == null) return "redirect:/login";

    try {
      BookingForm form = new BookingForm();
      form.setMovieId(movieId);
      form.setCinemaId(cinemaId);
      form.setScreenId(screenId);
      form.setDate(LocalDate.parse(date));
      form.setTime(LocalTime.parse(time));
      form.setSeatLabels(seatLabels);

      Reservation reservation = bookingService.createReservation(form, user);
      reservation.setPaid(true);
      reservationRepository.save(reservation);
      try {
        invitationService.sendPaymentConfirmationToUser(reservation, user);
      } catch (Exception ex) {
        log.warn("Payment email failed for reservationId={}, userId={}", reservation.getId(), user.getId(), ex);
      }
      return "redirect:/mydashboard?payment=success";
    } catch (DateTimeParseException ex) {
      return "redirect:/book/" + movieId + "?bookingError=invalidDateOrTime";
    } catch (Exception ex) {
      String message = resolveBookingErrorMessage(ex);
      return "redirect:/payment/checkout?movieId=" + movieId
          + "&cinemaId=" + cinemaId
          + "&screenId=" + screenId
          + "&date=" + URLEncoder.encode(date, StandardCharsets.UTF_8)
          + "&time=" + URLEncoder.encode(time, StandardCharsets.UTF_8)
          + "&seatLabels=" + URLEncoder.encode(seatLabels, StandardCharsets.UTF_8)
          + "&paymentError=" + URLEncoder.encode(message, StandardCharsets.UTF_8);
    }
  }

  @PostMapping("/payment/{id}/confirm")
  public String confirmPayment(@PathVariable Long id) {
    User user = userService.getCurrentUser();
    if (user == null) return "redirect:/login";
    Reservation reservation = reservationRepository.findWithDetailsById(id).orElse(null);
    if (reservation == null || reservation.getUser() == null) {
      return "redirect:/mydashboard?paymentError=notFound";
    }
    if (!reservation.getUser().getId().equals(user.getId())) {
      return "redirect:/mydashboard?paymentError=unauthorized";
    }
    if (!reservation.isPaid()) {
      try {
        bookingService.validatePaymentCanBeConfirmed(reservation);
      } catch (IllegalStateException ex) {
        return "redirect:/payment/" + reservation.getId() + "?paymentError="
            + URLEncoder.encode(ex.getMessage(), StandardCharsets.UTF_8);
      }
      reservation.setPaid(true);
      reservationRepository.save(reservation);
      try {
        invitationService.sendPaymentConfirmationToUser(reservation, user);
      } catch (Exception ex) {
        log.warn("Payment email failed for reservationId={}, userId={}", reservation.getId(), user.getId(), ex);
      }
    }
    return "redirect:/mydashboard?payment=success";
  }

  @GetMapping("/dashboard")
  public String dashboardAlias() {
    return "redirect:/mydashboard";
  }

  private String resolveBookingErrorMessage(Exception ex) {
    if (ex instanceof IllegalArgumentException || ex instanceof IllegalStateException) {
      return ex.getMessage() == null ? "Unable to complete reservation." : ex.getMessage();
    }

    Throwable root = ex;
    while (root.getCause() != null) {
      root = root.getCause();
    }

    String raw = (root.getMessage() == null ? "" : root.getMessage()).toLowerCase();
    if (ex instanceof DataIntegrityViolationException
        || raw.contains("constraint")
        || raw.contains("could not execute statement")) {
      if (raw.contains("field 'date' doesn't have a default value")) {
        return "Booking is temporarily unavailable because the database schema is not up to date. Please contact admin.";
      }
      return "Unable to complete reservation right now due to a data issue. Please try again or contact admin.";
    }

    return "Something went wrong while booking. Please try again.";
  }

  private LocalDate parseDate(String value) {
    if (value == null || value.isBlank()) {
      return null;
    }
    try {
      return LocalDate.parse(value);
    } catch (DateTimeParseException ex) {
      return null;
    }
  }

  private LocalTime parseTime(String value) {
    if (value == null || value.isBlank()) {
      return null;
    }
    try {
      return LocalTime.parse(value);
    } catch (DateTimeParseException ex) {
      return null;
    }
  }

  private List<Showtime> filterShowtimes(List<Showtime> showtimes,
                                         Long cinemaId,
                                         Long screenId,
                                         LocalDate date,
                                         String timeSlot) {
    return showtimes.stream()
        .filter(showtime -> cinemaId == null || showtime.getCinema().getId().equals(cinemaId))
        .filter(showtime -> screenId == null || showtime.getScreen().getId().equals(screenId))
        .filter(showtime -> date == null || (!showtime.getStartDate().isAfter(date) && !showtime.getEndDate().isBefore(date)))
        .filter(showtime -> matchesTimeSlot(showtime.getStartAt(), timeSlot))
        .collect(Collectors.toList());
  }

  private boolean matchesTimeSlot(LocalTime startAt, String timeSlot) {
    if (timeSlot == null || timeSlot.isBlank() || startAt == null) {
      return true;
    }
    int hour = startAt.getHour();
    return switch (timeSlot) {
      case "morning" -> hour >= 6 && hour < 12;
      case "afternoon" -> hour >= 12 && hour < 17;
      case "evening" -> hour >= 17 && hour < 21;
      case "night" -> hour >= 21 || hour < 6;
      default -> true;
    };
  }

  private String normalizeTimeSlot(String timeSlot) {
    if (timeSlot == null || timeSlot.isBlank()) {
      return null;
    }
    return switch (timeSlot.trim().toLowerCase()) {
      case "morning", "afternoon", "evening", "night" -> timeSlot.trim().toLowerCase();
      default -> null;
    };
  }

  private List<LocalDate> collectAvailableDates(List<Showtime> showtimes) {
    Set<LocalDate> dates = new LinkedHashSet<>();
    LocalDate today = LocalDate.now();

    for (Showtime showtime : showtimes) {
      LocalDate current = showtime.getStartDate().isBefore(today) ? today : showtime.getStartDate();
      while (!current.isAfter(showtime.getEndDate())) {
        dates.add(current);
        current = current.plusDays(1);
      }
    }

    return dates.stream().sorted().collect(Collectors.toList());
  }

  private List<SeatTierSectionView> buildSeatSections(Screen screen, Showtime showtime, List<String> takenSeats, List<String> selectedSeats) {
    if (screen == null || screen.getRowsCount() == null || screen.getColsCount() == null) {
      return List.of();
    }

    Set<String> taken = new LinkedHashSet<>(takenSeats == null ? List.of() : takenSeats);
    Set<String> selected = new LinkedHashSet<>(selectedSeats == null ? List.of() : selectedSeats);
    List<SeatRowView> rows = new ArrayList<>();

    for (int rowIndex = 0; rowIndex < screen.getRowsCount(); rowIndex++) {
      String rowLabel = String.valueOf((char) ('A' + rowIndex));
      List<SeatCellView> seats = IntStream.rangeClosed(1, screen.getColsCount())
          .mapToObj(col -> {
            String seatLabel = rowLabel + col;
            boolean aisleAfter = screen.getColsCount() > 6 && col == (screen.getColsCount() / 2);
            SeatPricingService.SeatTier seatTier = seatPricingService.resolveSeatTier(screen, seatLabel);
            double seatPrice = seatPricingService.resolveSeatPrice(showtime, seatTier);
            return new SeatCellView(seatLabel, taken.contains(seatLabel), selected.contains(seatLabel), aisleAfter, seatTier.getLabel(), seatPrice);
          })
          .collect(Collectors.toList());
      String rowTier = seats.stream()
          .map(SeatCellView::tier)
          .filter(tier -> !"Standard".equalsIgnoreCase(tier))
          .findFirst()
          .orElse("Standard");
      rows.add(new SeatRowView(rowLabel, rowTier, seats));
    }

    Map<String, List<SeatRowView>> rowsByTier = rows.stream()
        .collect(Collectors.groupingBy(SeatRowView::tier, LinkedHashMap::new, Collectors.toList()));

    return rowsByTier.entrySet().stream()
        .sorted(Comparator.comparingInt(entry -> tierOrder(entry.getKey())))
        .map(entry -> new SeatTierSectionView(
            displayTierLabel(entry.getKey()),
            seatPricingService.resolveSeatPrice(showtime, parseTier(entry.getKey())),
            entry.getValue().stream()
                .sorted(Comparator.comparing(SeatRowView::label).reversed())
                .toList()))
        .toList();
  }

  private int tierOrder(String tier) {
    return switch (tier.toLowerCase()) {
      case "premium" -> 0;
      case "gold" -> 1;
      case "silver" -> 2;
      default -> 3;
    };
  }

  private String displayTierLabel(String tier) {
    return "Standard".equalsIgnoreCase(tier) ? "Normal" : tier;
  }

  private SeatPricingService.SeatTier parseTier(String tier) {
    return switch (tier.toLowerCase()) {
      case "premium" -> SeatPricingService.SeatTier.PREMIUM;
      case "gold" -> SeatPricingService.SeatTier.GOLD;
      case "silver" -> SeatPricingService.SeatTier.SILVER;
      default -> SeatPricingService.SeatTier.STANDARD;
    };
  }

  public record SeatTierSectionView(String label, double price, List<SeatRowView> rows) {}

  public record SeatRowView(String label, String tier, List<SeatCellView> seats) {}

  public record SeatCellView(String label, boolean taken, boolean selected, boolean aisleAfter, String tier, double price) {}

  private boolean matchesFilter(String value, String filter) {
    return filter == null || filter.isBlank() || (value != null && value.equalsIgnoreCase(filter));
  }

  private boolean matchesCityFilter(Movie movie, String city) {
    if (city == null || city.isBlank()) {
      return true;
    }
    if (movie == null || movie.getId() == null) {
      return false;
    }
    String normalizedCity = city.trim().toLowerCase();
    return showtimeRepository.findByMovieId(movie.getId()).stream()
        .map(Showtime::getCinema)
        .filter(cinema -> cinema != null && cinema.getCity() != null)
        .anyMatch(cinema -> cinema.getCity().trim().toLowerCase().contains(normalizedCity));
  }

  private boolean matchesGenreFilter(String value, List<String> filters) {
    if (filters == null || filters.isEmpty()) {
      return true;
    }
    if (value == null || value.isBlank()) {
      return false;
    }
    Set<String> movieGenres = Arrays.stream(value.split("[,/|]"))
        .map(String::trim)
        .filter(part -> !part.isBlank())
        .map(String::toLowerCase)
        .collect(Collectors.toSet());
    return filters.stream().map(String::toLowerCase).anyMatch(movieGenres::contains);
  }

  private List<String> collectFilterOptions(List<Movie> movies, boolean genre) {
    return movies.stream()
        .map(movie -> genre ? movie.getGenre() : movie.getLanguage())
        .filter(value -> value != null && !value.isBlank())
        .flatMap(value -> Arrays.stream(value.split("[,/|]")))
        .map(String::trim)
        .filter(value -> !value.isBlank())
        .map(this::toDisplayLabel)
        .distinct()
        .sorted()
        .collect(Collectors.toList());
  }

  private String toDisplayLabel(String value) {
    if (value.isBlank()) {
      return value;
    }
    return Arrays.stream(value.split("\\s+"))
        .filter(part -> !part.isBlank())
        .map(part -> part.substring(0, 1).toUpperCase() + part.substring(1).toLowerCase())
        .collect(Collectors.joining(" "));
  }
}
