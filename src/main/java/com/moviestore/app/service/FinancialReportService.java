package com.moviestore.app.service;

import com.moviestore.app.model.Cinema;
import com.moviestore.app.model.Reservation;
import com.moviestore.app.model.Role;
import com.moviestore.app.model.Showtime;
import com.moviestore.app.model.User;
import com.moviestore.app.repository.CinemaRepository;
import com.moviestore.app.repository.ReservationRepository;
import com.moviestore.app.repository.ShowtimeRepository;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.time.format.TextStyle;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

@Service
public class FinancialReportService {
  private static final DateTimeFormatter SHOWTIME_DATE = DateTimeFormatter.ofPattern("dd MMM uuuu");
  private final ReservationRepository reservationRepository;
  private final ShowtimeRepository showtimeRepository;
  private final CinemaRepository cinemaRepository;
  private final InvitationService invitationService;

  public FinancialReportService(ReservationRepository reservationRepository,
                                ShowtimeRepository showtimeRepository,
                                CinemaRepository cinemaRepository,
                                InvitationService invitationService) {
    this.reservationRepository = reservationRepository;
    this.showtimeRepository = showtimeRepository;
    this.cinemaRepository = cinemaRepository;
    this.invitationService = invitationService;
  }

  public void sendReport(User currentUser,
                         String reportType,
                         String reportDate,
                         String reportMonth,
                         Long movieId,
                         Long cinemaId,
                         Long showtimeId) {
    if (currentUser == null) {
      throw new IllegalArgumentException("You must be logged in to send a report.");
    }

    String normalizedType = reportType == null ? "" : reportType.trim().toLowerCase(Locale.ROOT);
    List<Reservation> reservations = getAccessiblePaidReservations(currentUser);
    String subject;
    String html;

    switch (normalizedType) {
      case "day" -> {
        LocalDate day = parseDate(reportDate, "Please select a valid day.");
        List<Reservation> filtered = reservations.stream()
            .filter(reservation -> day.equals(reservation.getShowDate()))
            .sorted(reportComparator())
            .toList();
        subject = "Financial Report - Day - " + day;
        html = buildGroupedReportHtml("Daily Financial Report", "Show date: " + day, filtered, true);
      }
      case "month" -> {
        YearMonth month = parseMonth(reportMonth);
        List<Reservation> filtered = reservations.stream()
            .filter(reservation -> YearMonth.from(reservation.getShowDate()).equals(month))
            .sorted(reportComparator())
            .toList();
        subject = "Financial Report - Month - " + month;
        html = buildGroupedReportHtml("Monthly Financial Report",
            "Month: " + month.getMonth().getDisplayName(TextStyle.FULL, Locale.ENGLISH) + " " + month.getYear(),
            filtered, true);
      }
      case "movie" -> {
        if (movieId == null) {
          throw new IllegalArgumentException("Please select a movie.");
        }
        List<Reservation> filtered = reservations.stream()
            .filter(reservation -> reservation.getShowtime() != null
                && reservation.getShowtime().getMovie() != null
                && movieId.equals(reservation.getShowtime().getMovie().getId()))
            .sorted(reportComparator())
            .toList();
        String movieTitle = filtered.stream()
            .map(reservation -> reservation.getShowtime().getMovie().getTitle())
            .filter(Objects::nonNull)
            .findFirst()
            .orElse("Selected Movie");
        subject = "Financial Report - Movie - " + movieTitle;
        html = buildGroupedReportHtml("Movie Financial Report", "Movie: " + movieTitle, filtered, true);
      }
      case "cinema" -> {
        Cinema cinema = cinemaRepository.findById(cinemaId == null ? -1L : cinemaId).orElse(null);
        if (cinema == null) {
          throw new IllegalArgumentException("Please select a valid cinema.");
        }
        if (!canManageCinema(currentUser, cinema)) {
          throw new IllegalArgumentException("You do not have permission to access that cinema report.");
        }
        List<Reservation> filtered = reservations.stream()
            .filter(reservation -> reservation.getShowtime() != null
                && reservation.getShowtime().getCinema() != null
                && cinema.getId().equals(reservation.getShowtime().getCinema().getId()))
            .sorted(reportComparator())
            .toList();
        subject = "Financial Report - Cinema - " + cinema.getName();
        html = buildGroupedReportHtml("Cinema Financial Report",
            "Cinema: " + cinema.getName() + " (" + cinema.getCity() + ")",
            filtered, true);
      }
      case "show" -> {
        Showtime showtime = showtimeRepository.findById(showtimeId == null ? -1L : showtimeId).orElse(null);
        if (showtime == null) {
          throw new IllegalArgumentException("Please select a valid show.");
        }
        if (!canManageCinema(currentUser, showtime.getCinema())) {
          throw new IllegalArgumentException("You do not have permission to access that show report.");
        }
        List<Reservation> filtered = reservations.stream()
            .filter(reservation -> reservation.getShowtime() != null
                && showtime.getId().equals(reservation.getShowtime().getId()))
            .sorted(Comparator.comparing(Reservation::getShowDate).thenComparing(Reservation::getId))
            .toList();
        subject = "Financial Report - Show - " + buildShowtimeLabel(showtime);
        html = buildShowtimeReportHtml(showtime, filtered);
      }
      default -> throw new IllegalArgumentException("Please select a valid report type.");
    }

    invitationService.sendFinancialReportToUser(currentUser, subject, html);
  }

  public List<Showtime> getAccessibleShowtimes(User currentUser) {
    if (currentUser == null) {
      return List.of();
    }
    if (currentUser.getRole() == Role.SUPERADMIN) {
      return showtimeRepository.findAll().stream().sorted(showtimeComparator()).toList();
    }
    return showtimeRepository.findByCinemaOwnerId(currentUser.getId()).stream().sorted(showtimeComparator()).toList();
  }

  public List<Cinema> getAccessibleCinemas(User currentUser) {
    if (currentUser == null) {
      return List.of();
    }
    if (currentUser.getRole() == Role.SUPERADMIN) {
      return cinemaRepository.findAll().stream()
          .sorted(Comparator.comparing(Cinema::getName, String.CASE_INSENSITIVE_ORDER))
          .toList();
    }
    return cinemaRepository.findByOwnerId(currentUser.getId()).stream()
        .sorted(Comparator.comparing(Cinema::getName, String.CASE_INSENSITIVE_ORDER))
        .toList();
  }

  private List<Reservation> getAccessiblePaidReservations(User currentUser) {
    List<Reservation> source = currentUser.getRole() == Role.SUPERADMIN
        ? reservationRepository.findAll()
        : reservationRepository.findByShowtimeCinemaOwnerId(currentUser.getId());
    return source.stream()
        .filter(Reservation::isPaid)
        .filter(reservation -> reservation.getShowtime() != null
            && reservation.getShowtime().getMovie() != null
            && reservation.getShowtime().getCinema() != null)
        .toList();
  }

  private String buildGroupedReportHtml(String title,
                                        String subtitle,
                                        List<Reservation> reservations,
                                        boolean includeGrouping) {
    double totalRevenue = reservations.stream().mapToDouble(Reservation::getTotal).sum();
    int totalBookings = reservations.size();
    int totalTickets = reservations.stream().mapToInt(this::countSeats).sum();

    StringBuilder html = new StringBuilder();
    html.append("<html><body style='font-family:Arial,sans-serif;color:#111;'>");
    html.append("<h2>").append(escapeHtml(title)).append("</h2>");
    html.append("<p>").append(escapeHtml(subtitle)).append("</p>");
    html.append("<div style='margin:16px 0;padding:16px;border:1px solid #ddd;border-radius:8px;'>");
    html.append("<p><strong>Total bookings:</strong> ").append(totalBookings).append("</p>");
    html.append("<p><strong>Total tickets sold:</strong> ").append(totalTickets).append("</p>");
    html.append("<p><strong>Total revenue:</strong> Rs ").append(formatAmount(totalRevenue)).append("</p>");
    html.append("</div>");

    if (reservations.isEmpty()) {
      html.append("<p>No paid reservations were found for this report.</p></body></html>");
      return html.toString();
    }

    if (includeGrouping) {
      Map<String, List<Reservation>> grouped = reservations.stream()
          .collect(Collectors.groupingBy(this::groupKey, LinkedHashMap::new, Collectors.toList()));
      grouped.forEach((group, items) -> {
        html.append("<h3 style='margin-top:24px;'>").append(escapeHtml(group)).append("</h3>");
        html.append("<table style='width:100%;border-collapse:collapse;margin-bottom:16px;'>");
        html.append("<thead><tr>")
            .append(headerCell("Reservation"))
            .append(headerCell("Show Date"))
            .append(headerCell("Time"))
            .append(headerCell("Seats"))
            .append(headerCell("Customer"))
            .append(headerCell("Revenue"))
            .append("</tr></thead><tbody>");
        for (Reservation reservation : items) {
          html.append("<tr>")
              .append(bodyCell(String.valueOf(reservation.getId())))
              .append(bodyCell(reservation.getShowDate() == null ? "-" : reservation.getShowDate().format(SHOWTIME_DATE)))
              .append(bodyCell(reservation.getShowtime().getStartAt() == null ? "-" : reservation.getShowtime().getStartAt().toString()))
              .append(bodyCell(escapeHtml(reservation.getSeatLabels())))
              .append(bodyCell(escapeHtml(resolveCustomerLabel(reservation))))
              .append(bodyCell("Rs " + formatAmount(reservation.getTotal())))
              .append("</tr>");
        }
        html.append("</tbody></table>");
        html.append("<p><strong>Group revenue:</strong> Rs ")
            .append(formatAmount(items.stream().mapToDouble(Reservation::getTotal).sum()))
            .append("</p>");
      });
    }

    html.append("</body></html>");
    return html.toString();
  }

  private String buildShowtimeReportHtml(Showtime showtime, List<Reservation> reservations) {
    double totalRevenue = reservations.stream().mapToDouble(Reservation::getTotal).sum();
    int totalBookings = reservations.size();
    int totalTickets = reservations.stream().mapToInt(this::countSeats).sum();

    StringBuilder html = new StringBuilder();
    html.append("<html><body style='font-family:Arial,sans-serif;color:#111;'>");
    html.append("<h2>Show Financial Report</h2>");
    html.append("<p><strong>Show:</strong> ").append(escapeHtml(buildShowtimeLabel(showtime))).append("</p>");
    html.append("<p><strong>Booking window:</strong> ")
        .append(showtime.getStartDate() == null ? "-" : showtime.getStartDate().format(SHOWTIME_DATE))
        .append(" to ")
        .append(showtime.getEndDate() == null ? "-" : showtime.getEndDate().format(SHOWTIME_DATE))
        .append("</p>");
    html.append("<div style='margin:16px 0;padding:16px;border:1px solid #ddd;border-radius:8px;'>");
    html.append("<p><strong>Total bookings:</strong> ").append(totalBookings).append("</p>");
    html.append("<p><strong>Total tickets sold:</strong> ").append(totalTickets).append("</p>");
    html.append("<p><strong>Total revenue:</strong> Rs ").append(formatAmount(totalRevenue)).append("</p>");
    html.append("</div>");

    if (reservations.isEmpty()) {
      html.append("<p>No paid reservations were found for this show.</p></body></html>");
      return html.toString();
    }

    html.append("<table style='width:100%;border-collapse:collapse;'>");
    html.append("<thead><tr>")
        .append(headerCell("Reservation"))
        .append(headerCell("Show Date"))
        .append(headerCell("Customer Name"))
        .append(headerCell("Username"))
        .append(headerCell("Email"))
        .append(headerCell("Phone"))
        .append(headerCell("Seats"))
        .append(headerCell("Revenue"))
        .append("</tr></thead><tbody>");

    for (Reservation reservation : reservations) {
      User customer = reservation.getUser();
      html.append("<tr>")
          .append(bodyCell(String.valueOf(reservation.getId())))
          .append(bodyCell(reservation.getShowDate() == null ? "-" : reservation.getShowDate().format(SHOWTIME_DATE)))
          .append(bodyCell(customer == null ? "-" : escapeHtml(customer.getName())))
          .append(bodyCell(customer == null ? "-" : escapeHtml(customer.getUsername())))
          .append(bodyCell(customer == null ? "-" : escapeHtml(customer.getEmail())))
          .append(bodyCell(customer == null ? "-" : escapeHtml(customer.getPhone())))
          .append(bodyCell(escapeHtml(reservation.getSeatLabels())))
          .append(bodyCell("Rs " + formatAmount(reservation.getTotal())))
          .append("</tr>");
    }
    html.append("</tbody></table></body></html>");
    return html.toString();
  }

  private String groupKey(Reservation reservation) {
    Showtime showtime = reservation.getShowtime();
    String movie = showtime.getMovie() == null ? "Unknown movie" : showtime.getMovie().getTitle();
    String cinema = showtime.getCinema() == null ? "Unknown cinema" : showtime.getCinema().getName();
    String screen = showtime.getScreen() == null ? "TBA" : showtime.getScreen().getName();
    String time = showtime.getStartAt() == null ? "-" : showtime.getStartAt().toString();
    return movie + " | " + cinema + " | " + screen + " | " + time;
  }

  private String resolveCustomerLabel(Reservation reservation) {
    User user = reservation.getUser();
    if (user == null) {
      return "Unknown";
    }
    String email = user.getEmail() == null ? "" : " (" + user.getEmail() + ")";
    return (user.getName() == null ? user.getUsername() : user.getName()) + email;
  }

  private int countSeats(Reservation reservation) {
    if (reservation.getSeatLabels() == null || reservation.getSeatLabels().isBlank()) {
      return 0;
    }
    return (int) java.util.Arrays.stream(reservation.getSeatLabels().split(","))
        .map(String::trim)
        .filter(value -> !value.isBlank())
        .count();
  }

  private String buildShowtimeLabel(Showtime showtime) {
    String movie = showtime.getMovie() == null ? "Unknown movie" : showtime.getMovie().getTitle();
    String cinema = showtime.getCinema() == null ? "Unknown cinema" : showtime.getCinema().getName();
    String screen = showtime.getScreen() == null ? "TBA" : showtime.getScreen().getName();
    String time = showtime.getStartAt() == null ? "-" : showtime.getStartAt().toString();
    return movie + " - " + cinema + " - " + screen + " - " + time;
  }

  private Comparator<Reservation> reportComparator() {
    return Comparator.comparing(Reservation::getShowDate, Comparator.nullsLast(LocalDate::compareTo))
        .thenComparing(reservation -> reservation.getShowtime().getStartAt(), Comparator.nullsLast(java.time.LocalTime::compareTo))
        .thenComparing(reservation -> reservation.getShowtime().getMovie().getTitle(), Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER))
        .thenComparing(Reservation::getId);
  }

  private Comparator<Showtime> showtimeComparator() {
    return Comparator.comparing((Showtime showtime) -> showtime.getMovie() == null ? "" : showtime.getMovie().getTitle(), String.CASE_INSENSITIVE_ORDER)
        .thenComparing(showtime -> showtime.getCinema() == null ? "" : showtime.getCinema().getName(), String.CASE_INSENSITIVE_ORDER)
        .thenComparing(Showtime::getStartDate, Comparator.nullsLast(LocalDate::compareTo))
        .thenComparing(Showtime::getStartAt, Comparator.nullsLast(java.time.LocalTime::compareTo));
  }

  private LocalDate parseDate(String value, String message) {
    if (value == null || value.isBlank()) {
      throw new IllegalArgumentException(message);
    }
    return LocalDate.parse(value);
  }

  private YearMonth parseMonth(String value) {
    if (value == null || value.isBlank()) {
      throw new IllegalArgumentException("Please select a valid month.");
    }
    return YearMonth.parse(value);
  }

  private boolean canManageCinema(User currentUser, Cinema cinema) {
    if (currentUser == null || cinema == null) {
      return false;
    }
    if (currentUser.getRole() == Role.SUPERADMIN) {
      return true;
    }
    return cinema.getOwner() != null && currentUser.getId().equals(cinema.getOwner().getId());
  }

  private String headerCell(String text) {
    return "<th style='text-align:left;border:1px solid #ddd;padding:8px;background:#f6f6f6;'>" + escapeHtml(text) + "</th>";
  }

  private String bodyCell(String text) {
    return "<td style='border:1px solid #ddd;padding:8px;'>" + (text == null ? "-" : text) + "</td>";
  }

  private String formatAmount(double amount) {
    return String.format(Locale.ENGLISH, "%.2f", amount);
  }

  private String escapeHtml(String value) {
    if (value == null) {
      return "-";
    }
    return value
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&#39;");
  }
}
