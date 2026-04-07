package com.moviestore.app.service;

import com.moviestore.app.dto.BookingForm;
import com.moviestore.app.model.Reservation;
import com.moviestore.app.model.Showtime;
import com.moviestore.app.model.User;
import com.moviestore.app.repository.ReservationRepository;
import com.moviestore.app.repository.ShowtimeRepository;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

@Service
public class BookingService {
  private static final int MAX_SEATS_PER_BOOKING = 10;
  private final ReservationRepository reservationRepository;
  private final ShowtimeRepository showtimeRepository;
  private final QrCodeService qrCodeService;
  private final SeatPricingService seatPricingService;

  public BookingService(ReservationRepository reservationRepository,
                        ShowtimeRepository showtimeRepository,
                        QrCodeService qrCodeService,
                        SeatPricingService seatPricingService) {
    this.reservationRepository = reservationRepository;
    this.showtimeRepository = showtimeRepository;
    this.qrCodeService = qrCodeService;
    this.seatPricingService = seatPricingService;
  }

  public List<String> getTakenSeats(Long showtimeId, LocalDate showDate) {
    return reservationRepository.findByShowtimeIdAndShowDateAndPaidTrue(showtimeId, showDate)
        .stream()
        .flatMap(r -> Arrays.stream(r.getSeatLabels().split(",")))
        .map(String::trim)
        .filter(s -> !s.isBlank())
        .distinct()
        .collect(Collectors.toList());
  }

  public List<String> getTakenSeatsExcludingReservation(Long showtimeId, LocalDate showDate, Long reservationId) {
    return reservationRepository.findByShowtimeIdAndShowDateAndPaidTrueAndIdNot(showtimeId, showDate, reservationId)
        .stream()
        .flatMap(r -> Arrays.stream(r.getSeatLabels().split(",")))
        .map(String::trim)
        .filter(s -> !s.isBlank())
        .distinct()
        .collect(Collectors.toList());
  }

  public Reservation createReservation(BookingForm form, User user) {
    Showtime showtime = showtimeRepository
        .findFirstByMovieIdAndCinemaIdAndScreenIdAndStartAtAndStartDateLessThanEqualAndEndDateGreaterThanEqual(
            form.getMovieId(), form.getCinemaId(), form.getScreenId(), form.getTime(), form.getDate(), form.getDate())
        .orElseThrow(() -> new IllegalArgumentException("Showtime not found for selected date/time"));
    if (showtime.getTicketPrice() == null) {
      throw new IllegalStateException("Ticket price not set for selected showtime");
    }

    List<String> requestedSeats = Arrays.stream(form.getSeatLabels().split(","))
        .map(String::trim)
        .filter(s -> !s.isBlank())
        .distinct()
        .toList();

    if (requestedSeats.isEmpty()) {
      throw new IllegalArgumentException("Select at least one seat");
    }
    if (requestedSeats.size() > MAX_SEATS_PER_BOOKING) {
      throw new IllegalArgumentException("You can select up to 10 seats at a time");
    }

    List<String> taken = getTakenSeats(showtime.getId(), form.getDate());
    boolean conflict = requestedSeats.stream().anyMatch(taken::contains);
    if (conflict) {
      throw new IllegalStateException("One or more selected seats are already reserved");
    }

    Reservation reservation = new Reservation();
    reservation.setShowtime(showtime);
    reservation.setUser(user);
    reservation.setLegacyMovie(showtime.getMovie());
    reservation.setLegacyCinema(showtime.getCinema());
    reservation.setLegacyScreen(showtime.getScreen());
    reservation.setShowDate(form.getDate());
    reservation.setLegacyDate(form.getDate());
    reservation.setLegacyStartAt(showtime.getStartAt());
    double total = seatPricingService.calculateTotal(showtime, requestedSeats);
    reservation.setSeatLabels(String.join(", ", requestedSeats));
    reservation.setTicketPrice(total / requestedSeats.size());
    reservation.setTotal(total);
    reservation.setLegacyUsername(user.getUsername());
    reservation.setLegacyPhone(user.getPhone());

    Reservation saved = reservationRepository.save(reservation);
    String qrPath = qrCodeService.createReservationQr(saved);
    saved.setQrCodePath(qrPath);
    return reservationRepository.save(saved);
  }

  public void validatePaymentCanBeConfirmed(Reservation reservation) {
    List<String> requestedSeats = Arrays.stream(reservation.getSeatLabels().split(","))
        .map(String::trim)
        .filter(s -> !s.isBlank())
        .distinct()
        .toList();
    Set<String> paidSeats = getTakenSeatsExcludingReservation(
        reservation.getShowtime().getId(),
        reservation.getShowDate(),
        reservation.getId())
        .stream()
        .collect(Collectors.toSet());

    boolean conflict = requestedSeats.stream().anyMatch(paidSeats::contains);
    if (conflict) {
      throw new IllegalStateException("These seats were booked by another customer before payment was completed.");
    }
  }
}
